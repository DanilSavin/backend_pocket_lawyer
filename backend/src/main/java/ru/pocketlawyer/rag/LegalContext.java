package ru.pocketlawyer.rag;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import java.util.regex.Pattern;

public record LegalContext(String contract, List<CivilCode.Source> sources) {
    public static final LegalContext EMPTY = new LegalContext("", List.of());
    private static final Pattern SPACES = Pattern.compile("[\\s\\p{Z}]+");

    public String augment(String prompt) {
        if (sources.isEmpty()) return prompt + "\nНормы ГК РФ не подобраны. Не указывай статьи и не делай вывод о законности.";
        var out = new StringBuilder(prompt).append("""

                Ниже справочные фрагменты ГК РФ. Это выборка, применимость редакции к дате договора не подтверждена.
                Используй только нормы, непосредственно относящиеся к условию и виду договора. Учитывай статус сторон.
                Если данных о статусе, дате или виде договора недостаточно, укажи неопределенность.
                Отличай коммерческий риск от нарушения закона. Приводи точные цитаты из договора.
                Для каждого замечания верни в поле lawIds до трех ID подходящих фрагментов из списка ниже.
                Если подходящего основания нет или редакция неприменима, верни пустой массив.
                Не вставляй номера статей, ссылки, ID или цитаты из закона в другие поля. Их добавит сервер.
                """);
        for (var s : sources) out.append("\n[").append(s.id()).append("] ").append(s.label())
                .append(" ").append(s.title()).append(" ").append(s.edition()).append('\n').append(s.text()).append('\n');
        return out.toString();
    }

    public List<CivilCode.Source> resolve(JsonNode ids, String quote) {
        if (sources.isEmpty() || !ids.isArray()) return List.of();
        String excerpt = SPACES.matcher(quote).replaceAll(" ").strip();
        if (excerpt.length()<12 || !contract.contains(excerpt)) return List.of();
        Set<String> requested = new LinkedHashSet<>();
        for (JsonNode id : ids) if (id.isTextual()) requested.add(id.asText());
        return sources.stream().filter(s -> requested.contains(s.id())).limit(3).toList();
    }

    public static LegalContext search(String text, CivilCodeRetriever retriever, CivilCode code) {
        if (text.isBlank()) return EMPTY;
        var docs = retriever.retrieve(new org.springframework.ai.rag.Query(text));
        return new LegalContext(SPACES.matcher(text).replaceAll(" "), docs.stream().map(d -> code.find(d.getId())).toList());
    }
}
