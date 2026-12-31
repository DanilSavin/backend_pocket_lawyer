package ru.pocketlawyer.service;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ru.pocketlawyer.config.GigaChatProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

/** REST client for GigaChat. The auth key is read exclusively from an environment variable. */
@Component
public class GigaChatClient {
    private static final Logger log = LoggerFactory.getLogger(GigaChatClient.class);
    private static final URI TOKEN_URI = URI.create("https://ngw.devices.sberbank.ru:9443/api/v2/oauth");
    private static final URI API_URI = URI.create("https://api.giga.chat/v1/");
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
    private final ObjectMapper json;
    private final GigaChatProperties properties;
    private volatile AccessToken cachedToken;

    public GigaChatClient(ObjectMapper json, GigaChatProperties properties) {
        this.json = json;
        this.properties = properties;
    }

    public String analyzeContract(DocumentReviews.Approved approved, String prompt) {
        long startedAt = System.nanoTime();
        String answer = completion(approved.text(), prompt, token());
        log.info("Анализ завершён за {} ms", elapsedMs(startedAt));
        return answer;
    }

    private String token() {
        AccessToken current = cachedToken;
        if (current != null && current.valid()) return current.value();
        synchronized (this) {
            if (cachedToken != null && cachedToken.valid()) return cachedToken.value();
            if (properties.authKey() == null || properties.authKey().isBlank()) {
                throw new GigaChatException("GigaChat не настроен. Укажите переменную окружения GIGACHAT_AUTH_KEY.");
            }
            log.debug("Запрашиваю новый OAuth-токен GigaChat, scope={}", properties.scope());
            HttpRequest request = HttpRequest.newBuilder(TOKEN_URI)
                    .timeout(Duration.ofSeconds(30))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .header("Accept", "application/json")
                    .header("RqUID", UUID.randomUUID().toString())
                    .header("Authorization", "Basic " + properties.authKey())
                    .POST(HttpRequest.BodyPublishers.ofString("scope=" + properties.scope()))
                    .build();
            JsonNode body = sendJson(request, "получить токен доступа");
            String accessToken = body.path("access_token").asText();
            if (accessToken.isBlank()) throw new GigaChatException("GigaChat не вернул токен доступа.");
            cachedToken = new AccessToken(accessToken, System.currentTimeMillis() + Duration.ofMinutes(25).toMillis());
            log.debug("OAuth-токен GigaChat успешно получен и закеширован.");
            return accessToken;
        }
    }

    private String completion(String text, String prompt, String token) {
        try {
            String payload = json.writeValueAsString(java.util.Map.of(
                    "model", properties.model(), "temperature", 0.1,
                    "messages", List.of(java.util.Map.of("role", "system", "content", prompt),
                            java.util.Map.of("role", "user", "content", text))));
            HttpRequest request = HttpRequest.newBuilder(API_URI.resolve("chat/completions"))
                    .timeout(Duration.ofMinutes(2))
                    .header("Authorization", "Bearer " + token)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();
            log.debug("Запрашиваю анализ договора у модели {}.", properties.model());
            return sendJson(request, "получить юридический анализ").path("choices").path(0).path("message").path("content").asText();
        } catch (IOException e) {
            throw new GigaChatException("Не удалось подготовить запрос к GigaChat.", e);
        }
    }

    private JsonNode sendJson(HttpRequest request, String action) {
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() / 100 != 2) {
                log.warn("Ошибка GigaChat HTTP {} при действии {}", response.statusCode(), action);
                throw new GigaChatException("Не удалось " + action + ". HTTP " + response.statusCode());
            }
            return json.readTree(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GigaChatException("Запрос к GigaChat был прерван.", e);
        } catch (IOException e) {
            log.warn("Ошибка соединения при действии {}: {}", action, e.getClass().getSimpleName());
            throw new GigaChatException("Не удалось " + action + ".");
        }
    }

    private long elapsedMs(long startedAt) { return Duration.ofNanos(System.nanoTime() - startedAt).toMillis(); }
    private record AccessToken(String value, long refreshAt) { boolean valid() { return System.currentTimeMillis() < refreshAt; } }
}
