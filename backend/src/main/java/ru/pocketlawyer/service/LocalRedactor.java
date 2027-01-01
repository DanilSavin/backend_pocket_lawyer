package ru.pocketlawyer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Map;

@Component
public class LocalRedactor {
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final URI endpoint;
    private final ObjectMapper json;

    public LocalRedactor(@Value("${privacy.url}") String url, ObjectMapper json) {
        this.endpoint = URI.create(url).resolve("/redact");
        this.json = json;
    }

    public record Result(String text, Map<String, Integer> counts) {
        @Override public String toString() { return "Redaction result"; }
    }

    public Result redact(String text) {
        try {
            var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(245))
                    .header("Content-Type","text/plain; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofString(text)).build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() == 200) {
                Result result = json.readValue(response.body(), Result.class);
                if (result.text() != null && result.counts() != null) return result;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.io.IOException | RuntimeException ignored) {
            // HTTP and JSON errors can contain the text being redacted.
        }
        throw new DocumentValidationException("Не удалось скрыть данные. Проверка договора не началась. Попробуйте позже.");
    }
}
