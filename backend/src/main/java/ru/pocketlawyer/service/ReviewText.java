package ru.pocketlawyer.service;

import java.util.List;
import java.util.regex.Pattern;
import ru.pocketlawyer.service.DocumentReviews.Mask;
import static ru.pocketlawyer.service.DocumentReviews.MAX_REVIEW_CHARS;

final class ReviewText {
    private ReviewText() {}
    static final String MASK = "[СКРЫТО]";
    private static final Pattern MARKER = Pattern.compile("\\[[А-ЯЁ_0-9]{2,40}]");
    private static final Pattern CONTENT = Pattern.compile("\\p{L}{2,}");

    static void validate(String text) {
        if (text.length() > MAX_REVIEW_CHARS)
            throw new DocumentValidationException("После скрытия данных текст слишком длинный. Разделите документ на части.");
        if (text.indexOf('\0') >= 0 || text.indexOf('\uFFFD') >= 0 ||
                !CONTENT.matcher(MARKER.matcher(text).replaceAll(" ")).find())
            throw new DocumentValidationException("Нет читаемого текста для анализа. Проверьте формат и кодировку документа.");
    }

    static String apply(String text, List<Mask> masks) {
        if (masks == null || masks.size() > 100) throw new DocumentValidationException("Проверьте список скрытых фрагментов.");
        // Apply only deletions to the reviewed draft. Never accept replacement text or a new file.
        for (Mask mask : masks) {
            if (mask == null || mask.start() < 0 || mask.end() <= mask.start() || mask.end() > text.length()
                    || Character.isLowSurrogate(text.charAt(mask.start()))
                    || Character.isHighSurrogate(text.charAt(mask.end() - 1)))
                throw new DocumentValidationException("Неверные границы выделения. Подготовьте текст заново.");
            String selected = text.substring(mask.start(), mask.end());
            if (selected.isBlank()) throw new DocumentValidationException("Выделите фрагмент с данными.");
            text = mask.all() ? text.replace(selected, MASK)
                    : text.substring(0, mask.start()) + MASK + text.substring(mask.end());
            if (text.length() > MAX_REVIEW_CHARS) throw new DocumentValidationException("Слишком много замен. Выделите более длинный фрагмент.");
        }
        validate(text);
        return text;
    }
}
