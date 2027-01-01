package ru.pocketlawyer.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.*;
import java.util.*;


@Service
public class DocumentReviews {
    static final int MAX_CHARS = 1_000_000;
    // Allow room for automatic placeholders and manual replacements.
    static final int MAX_REVIEW_CHARS = 1_250_000;
    static final String TOO_LONG = "В договоре больше 1 000 000 знаков. Разделите его на несколько файлов.";
    private static final Duration LIFETIME = Duration.ofMinutes(15);
    private final DocumentValidator validator;
    private final DocumentTextExtractor extractor;
    private final LocalRedactor redactor;
    private final Clock clock;
    private final Map<UUID, Entry> pending = new HashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public DocumentReviews(DocumentValidator validator, DocumentTextExtractor extractor, LocalRedactor redactor) {
        this(validator, extractor, redactor, Clock.systemUTC());
    }

    DocumentReviews(DocumentValidator validator, DocumentTextExtractor extractor, LocalRedactor redactor, Clock clock) {
        this.validator = validator;
        this.extractor = extractor;
        this.redactor = redactor;
        this.clock = clock;
    }

    public record Draft(UUID id, String text, Map<String,Integer> counts, Instant expiresAt) {
        @Override public String toString() { return "Review draft"; }
    }
    private record Entry(Long chat, Draft draft) {}
    public record Mask(int start, int end, boolean all) {}
    public record Confirmation(UUID id, boolean confirmed, List<Mask> masks) {}
    public static final class Approved {
        private final String text;
        private Approved(String text) { this.text = text; }
        public String text() { return text; }
        Approved slice(int start, int end) {
            return start == 0 && end == text.length() ? this : new Approved(text.substring(start, end));
        }
    }

    // null chat identifies a browser draft. Its random capability is sent only in the request body.
    public Draft prepare(MultipartFile file, Long chat) {
        validator.validate(file.getOriginalFilename(), file.getSize());
        String text;
        try {
            text = extractor.extract(file).replace("\r\n","\n").replace('\r','\n');
        } catch (DocumentValidationException e) {
            throw e;
        } catch (Exception ignored) {
            throw invalid("Не удалось прочитать договор. Для скана нужен документ с текстовым слоем. Проверка не началась.");
        }
        if (text.length() > MAX_CHARS) throw invalid(TOO_LONG);
        ReviewText.validate(text);
        var masked = redactor.redact(text);
        ReviewText.validate(masked.text());
        return store(chat, masked.text(), masked.counts(), clock.instant().plus(LIFETIME));
    }

    private synchronized Draft store(Long chat, String text, Map<String,Integer> counts, Instant expires) {
        expire();
        if (chat != null) cancelTelegram(chat);
        if (pending.size() >= 64 || pending.values().stream().mapToInt(e -> e.draft.text.length()).sum()+text.length() > 5_000_000)
            throw invalid("Сейчас обрабатывается много документов. Повторите попытку позже.");
        var draft = new Draft(UUID.randomUUID(), text, counts, expires);
        pending.put(draft.id(), new Entry(chat, draft));
        return draft;
    }

    @Scheduled(fixedDelay = 15000)
    public synchronized void expire() {
        var now = clock.instant();
        pending.values().removeIf(entry -> !now.isBefore(entry.draft.expiresAt));
    }

    public synchronized void discard(UUID id) {
        var entry = pending.get(id);
        if (entry != null && entry.chat == null) pending.remove(id);
    }

    public synchronized void cancelTelegram(long chat) {
        pending.values().removeIf(entry -> Objects.equals(entry.chat, chat));
    }

    public synchronized Draft telegram(long chat) {
        expire();
        return pending.values().stream().filter(entry -> Objects.equals(entry.chat, chat))
                .map(Entry::draft).findFirst().orElseThrow(DocumentReviews::expired);
    }

    public synchronized Draft hideLines(long chat, Set<Integer> numbers) {
        Draft draft = telegram(chat);
        var lines = draft.text.split("\n",-1);
        for (int n : numbers) {
            if (n < 1 || n > lines.length) throw invalid("Укажите номера строк из файла предпросмотра.");
            lines[n-1] = ReviewText.MASK;
        }
        String text = String.join("\n", lines);
        ReviewText.validate(text);
        return store(chat, text, draft.counts, draft.expiresAt);
    }

    public Approved confirm(Confirmation request, Long chat) {
        if (request == null || !request.confirmed) throw invalid("Сначала проверьте текст и подтвердите отправку.");
        Entry entry;
        synchronized (this) {
            expire();
            entry = pending.get(request.id);
            if (entry == null || !Objects.equals(chat, entry.chat)) throw expired();
            pending.remove(request.id);
        }

        return new Approved(ReviewText.apply(entry.draft.text, request.masks));
    }

    private static DocumentValidationException invalid(String message) { return new DocumentValidationException(message); }
    private static DocumentValidationException expired() {
        return invalid("Черновик недоступен или срок проверки истёк. Загрузите договор заново.");
    }
}
