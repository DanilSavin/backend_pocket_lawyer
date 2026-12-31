package ru.pocketlawyer.rag;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.document.Document;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

@Component
public final class CivilCode {
    record Snapshot(LocalDate retrievedOn, List<Article> articles) {}
    record Article(int part, String number, String title, String edition, String url, String text) {}

    public record Source(String id, String article, String point, String title, String edition,
                         String url, String text, LocalDate retrievedOn) {
        public String label() {
            return (point.isEmpty() ? "" : "п. " + point + " ") + "ст. " + article + " ГК РФ";
        }
        Document document() {
            return new Document(id, title + "\n" + text, Map.of("article", article, "point", point));
        }
    }

    private static final Pattern POINT = Pattern.compile("^(\\d+(?:\\.\\d+)?)\\.\\s+");
    private final Map<String, Source> sources = new LinkedHashMap<>();
    private final LocalDate retrievedOn;

    public CivilCode(ObjectMapper mapper) throws IOException {
        Snapshot snapshot;
        try (var input = new ClassPathResource("law/gk.json").getInputStream()) {
            snapshot = mapper.readValue(input, Snapshot.class);
        }
        retrievedOn = Objects.requireNonNull(snapshot.retrievedOn());
        for (Article article : snapshot.articles()) {
            if (!article.number().matches("[0-9.]+") || article.text().isBlank() ||
                    !article.url().startsWith("https://legalacts.ru/kodeks/GK-RF-chast-" + article.part() + "/") ||
                    !article.url().endsWith("/statja-" + article.number() + "/"))
                throw new IllegalStateException("Некорректная статья " + article.number());
            String point = "";
            StringBuilder buffer = new StringBuilder();
            int segment = 0;
            for (String line : article.text().lines().toList()) {
                if (line.matches("(?iu)^(?:[0-9.]+ )?утратил[аи]? силу.*")) continue;
                var matcher = POINT.matcher(line);
                boolean numbered = matcher.find();
                if (!buffer.isEmpty() && (numbered || buffer.length() + line.length() > 1600)) {
                    add(article, point, ++segment, buffer.toString());
                    buffer.setLength(0);
                }
                if (numbered) point = matcher.group(1);
                if (!buffer.isEmpty()) buffer.append('\n');
                buffer.append(line);
            }
            add(article, point, ++segment, buffer.toString());
        }
        if (sources.isEmpty()) throw new IllegalStateException("Пустая база ГК РФ");
    }

    private void add(Article article, String point, int segment, String text) {
        String id = "gk-" + article.number() + "-" + segment;
        Source source = new Source(id, article.number(), point, article.title(), article.edition(),
                article.url(), text, retrievedOn);
        if (sources.putIfAbsent(id, source) != null) throw new IllegalStateException("Повтор " + id);
    }

    public Source find(String id) { return sources.get(id); }
    public Collection<Source> all() { return Collections.unmodifiableCollection(sources.values()); }
    public LocalDate retrievedOn() { return retrievedOn; }
}
