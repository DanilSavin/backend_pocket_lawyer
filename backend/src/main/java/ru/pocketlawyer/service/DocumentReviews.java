package ru.pocketlawyer.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.*;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class DocumentReviews {
    private static final int MAX_CHARS = 300_000;
    private static final String MASK = "[СКРЫТО]";
    private static final Pattern MARKER = Pattern.compile("\\[[А-ЯЁ_0-9]{2,40}]");
    private static final Pattern CONTENT = Pattern.compile("\\p{L}{2,}");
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
    }

    // null chat identifies a browser draft. Its random capability is sent only in the request body.
    public Draft prepare(MultipartFile file, Long chat) {
        validator.validate(file.getOriginalFilename(), file.getSize());
        String text;
        try {
            text = extractor.extract(file).replace("\r\n","\n").replace('\r','\n');
        } catch (Exception ignored) {
            throw invalid("Не удалось прочитать договор. Для скана нужен документ с текстовым слоем. ИИ ничего не отправлено.");
        }
        validate(text);
        var masked = redactor.redact(text);
        validate(masked.text());
        return store(chat, masked.text(), masked.counts(), clock.instant().plusSeconds(900));
    }

    private static void validate(String text) {
        if (text.length() > MAX_CHARS)
            throw invalid("Текст превышает 300 000 знаков. Разделите документ на части.");
        if (text.indexOf('\0') >= 0 || text.indexOf('\uFFFD') >= 0 ||
                !CONTENT.matcher(MARKER.matcher(text).replaceAll(" ")).find())
            throw invalid("Нет читаемого текста для анализа. Проверьте формат и кодировку документа.");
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
            lines[n-1] = MASK;
        }
        String text = String.join("\n", lines);
        validate(text);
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
        String text = entry.draft.text;
        if (request.masks == null || request.masks.size() > 100) throw invalid("Проверьте список скрытых фрагментов.");
        // Apply only deletions to the reviewed draft. Never accept replacement text or a new file.
        for (Mask mask : request.masks) {
            if (mask == null || mask.start < 0 || mask.end <= mask.start || mask.end > text.length()
                    || Character.isLowSurrogate(text.charAt(mask.start))
                    || Character.isHighSurrogate(text.charAt(mask.end - 1)))
                throw invalid("Неверные границы выделения. Подготовьте текст заново.");
            String selected = text.substring(mask.start, mask.end);
            if (selected.isBlank()) throw invalid("Выделите фрагмент с данными.");
            text = mask.all ? text.replace(selected, MASK)
                    : text.substring(0, mask.start) + MASK + text.substring(mask.end);
            if (text.length() > MAX_CHARS) throw invalid("Слишком много замен. Выделите более длинный фрагмент.");
        }
        validate(text);
        return new Approved(text);
    }

    private static DocumentValidationException invalid(String message) { return new DocumentValidationException(message); }
    private static DocumentValidationException expired() {
        return invalid("Черновик недоступен или срок проверки истёк. Загрузите договор заново.");
    }
}
