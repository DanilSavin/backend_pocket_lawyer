package ru.pocketlawyer.telegram;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import ru.pocketlawyer.service.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Component
@ConditionalOnProperty(name = "telegram.enabled", havingValue = "true")
public class TelegramMessageHandler {
    private static final Logger log = LoggerFactory.getLogger(TelegramMessageHandler.class);
    private final TelegramClient telegram;
    private final LegalAnalysisService analysis;
    private final ReportPdfService reports;
    private final DocumentReviews reviews;

    public TelegramMessageHandler(TelegramClient telegram, LegalAnalysisService analysis,
                                  ReportPdfService reports, DocumentReviews reviews) {
        this.telegram = telegram;
        this.analysis = analysis;
        this.reports = reports;
        this.reviews = reviews;
    }

    public void handle(JsonNode update) {
        JsonNode message = update.path("message");
        if (!"private".equals(message.path("chat").path("type").asText())) return;
        long chat = message.path("chat").path("id").asLong();
        JsonNode document = message.path("document");
        String command = message.path("text").asText("").trim();
        try {
            if (!document.isMissingNode()) {
                reviews.cancelTelegram(chat);
                if (document.path("file_size").asLong() > TelegramClient.MAX_DOWNLOAD_BYTES) {
                    telegram.message(chat, "Через Telegram доступны файлы до 20 МБ. Документ до 40 МБ можно загрузить через сайт.");
                    return;
                }
                telegram.message(chat, "Скрываю данные на сервере приложения. До подтверждения текст не попадёт во внешний ИИ.");
                byte[] data = telegram.download(document.path("file_id").asText());
                var file = new TelegramDocument(document.path("file_name").asText(), data);
                preview(chat, reviews.prepare(file, chat));
            } else if (command.equals("/cancel")) {
                reviews.cancelTelegram(chat);
                telegram.message(chat, "Черновик удалён из памяти сервиса. Файлы в чате Telegram останутся.");
            } else if (command.startsWith("/hide ")) {
                Set<Integer> numbers = new HashSet<>();
                for (String part : command.substring(6).trim().split("[,\\s]+")) {
                    if (!part.matches("[1-9][0-9]{0,5}")) throw new DocumentValidationException("Пример команды для строк 2 и 5 — /hide 2 5");
                    numbers.add(Integer.parseInt(part));
                }
                preview(chat, reviews.hideLines(chat, numbers));
            } else if (command.startsWith("/confirm_")) {
                var draft = reviews.telegram(chat);
                if (!command.equals(confirmCommand(draft))) {
                    telegram.message(chat, "Этот код устарел. Проверьте последнюю копию.");
                    return;
                }
                var approved = reviews.confirm(new DocumentReviews.Confirmation(draft.id(), true, List.of()), chat);
                var result = analysis.analyze(approved);
                String risk = switch (result.riskLevel()) {
                    case "HIGH" -> "Высокий риск";
                    case "LOW" -> "Низкий риск";
                    default -> "Требует внимания";
                };
                telegram.message(chat, "Общая оценка: " + risk + "\n\n" + abbreviate(result.summary(), 2800)
                        + "\n\n" + result.disclaimer());
                try { telegram.document(chat, reports.create(result)); }
                catch (RuntimeException e) {
                    telegram.message(chat, "Заключение готово, но PDF не удалось отправить.");
                }
            } else {
                telegram.message(chat, "Пришлите PDF, DOCX или TXT до 20 МБ в личный чат. Telegram получит оригинал. "
                        + "Я подготовлю копию для проверки и ручного скрытия строк. Только после подтверждения "
                        + "передам её внешнему ИИ. Для отмены отправьте /cancel. ИИ может ошибаться.");
            }
        } catch (DocumentValidationException e) {
            telegram.message(chat, e.getMessage());
        } catch (RuntimeException e) {
            log.warn("Ошибка обработки документа Telegram: {}", e.getClass().getSimpleName());
            telegram.message(chat, e instanceof GigaChatException ? GigaChatException.USER_MESSAGE
                    : "Не удалось завершить обработку. Попробуйте отправить файл позже.");
        }
    }

    private static String confirmCommand(DocumentReviews.Draft draft) {
        return "/confirm_" + draft.id().toString().replace("-", "").substring(0,16);
    }

    private void preview(long chat, DocumentReviews.Draft draft) {
        StringBuilder numbered = new StringBuilder();
        int n = 0;
        for (String line : draft.text().split("\n",-1)) numbered.append(++n).append(" | ").append(line).append('\n');
        telegram.preview(chat, numbered.toString().getBytes(StandardCharsets.UTF_8));
        telegram.message(chat, "Откройте копию и проверьте каждую строку. Программа может пропустить личные данные. "
                + "Чтобы скрыть строки, укажите их номера, например /hide 2 5. Номера слева от | в ИИ не передаются. "
                + "Черновик доступен 15 минут с момента подготовки. Отмена — /cancel.\n\n"
                + "Если личных данных не осталось, отправьте эту команду для передачи текста внешнему ИИ:\n"
                + confirmCommand(draft));
    }

    static String abbreviate(String value, int length) {
        if (value == null) return "Резюме не сформировано.";
        int end = Math.min(value.length(), length);
        if (end > 0 && Character.isHighSurrogate(value.charAt(end - 1))) end--;
        return value.substring(0, end) + (end < value.length() ? "…" : "");
    }
}
