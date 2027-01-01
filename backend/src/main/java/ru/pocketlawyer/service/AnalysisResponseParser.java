package ru.pocketlawyer.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import ru.pocketlawyer.api.AnalysisResponse;
import ru.pocketlawyer.rag.LegalContext;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Component
public class AnalysisResponseParser {
    private static final Logger log = LoggerFactory.getLogger(AnalysisResponseParser.class);
    private final ObjectMapper json;
    public AnalysisResponseParser(ObjectMapper json) { this.json = json; }
    public AnalysisResponse parse(String text, String modelAnswer) {
        return parse(text, modelAnswer, LegalContext.EMPTY);
    }

    public AnalysisResponse parse(String text, String modelAnswer, LegalContext context) {
        return parse(text, modelAnswer, context, false);
    }

    AnalysisResponse parse(String text, String modelAnswer, LegalContext context, boolean requireComplete) {
        try {
            JsonNode answer = json.readTree(extractJson(modelAnswer));
            if (requireComplete && (!answer.path("summary").isTextual() || answer.path("summary").asText().isBlank()
                    || !List.of("LOW", "MEDIUM", "HIGH").contains(answer.path("riskLevel").asText())
                    || !answer.path("weaknesses").isArray() || !answer.path("strengths").isArray())) {
                throw new GigaChatException("GigaChat вернул неполный результат.");
            }
            List<String> strengths = new ArrayList<>();
            answer.path("strengths").forEach(item -> strengths.add(item.asText()));
            List<AnalysisResponse.Finding> findings = new ArrayList<>();
            answer.path("weaknesses").forEach(item -> findings.add(new AnalysisResponse.Finding(
                    item.path("title").asText("Условие требует проверки"),
                    severity(item.path("severity").asText()),
                    item.path("description").asText(),
                    item.path("recommendation").asText(),
                    item.path("clause").asText(),
                    item.path("quote").asText(),
                    item.path("explanation").asText(),
                    item.path("suggestedRevision").asText(),
                    context.resolve(item.path("lawIds"), item.path("quote").asText()))));
            String overallRiskLevel = overallRiskLevel(answer.path("riskLevel").asText());
            log.info("Структурированный ответ GigaChat обработан: strengths={}, weaknesses={}, riskLevel={}",
                    strengths.size(), findings.size(), overallRiskLevel);
            return new AnalysisResponse("Договор.txt", text.getBytes(StandardCharsets.UTF_8).length,
                    answer.path("summary").asText("Не удалось составить резюме договора."), strengths, overallRiskLevel, findings,
                    (context.sources().isEmpty() ? "Нормы для сверки не подобраны. " :
                            "Подобраны нормы для сверки. Применимость норм и редакций требует проверки. ")
                            + "Автоматическая проверка не заменяет консультацию юриста.");
        } catch (IOException e) {
            throw new GigaChatException("GigaChat вернул ответ в неожиданном формате. Повторите запрос.", e);
        }
    }

    private String extractJson(String value) {
        int first = value.indexOf('{');
        int last = value.lastIndexOf('}');
        if (first < 0 || last <= first) throw new GigaChatException("GigaChat не вернул структурированное заключение. Повторите запрос.");
        return value.substring(first, last + 1);
    }
    private String severity(String value) { return switch (value) { case "HIGH", "MEDIUM", "LOW" -> value; default -> "MEDIUM"; }; }

    private String overallRiskLevel(String value) {
        return switch (value) {
            case "HIGH", "MEDIUM", "LOW" -> value;
            default -> "MEDIUM";
        };
    }

}
