package ru.pocketlawyer.rag;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.document.Document;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.LocalDate;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.regex.Pattern;

@Component
public final class LawLibrary {
    record View(Map<Statute, CodeBook> books, Map<String, Source> sources,
                Map<String, List<Source>> byArticle, String revision) {
        List<Source> article(Statute law, String number) {
            return byArticle.getOrDefault(law.key + "-" + number, List.of());
        }
    }

    public record Source(String id, Statute law, String article, String point, String title, String edition,
                         String url, String text, LocalDate retrievedOn) {
        public Source {
            if (law == null) law = Statute.GK;
        }
        @JsonProperty(value = "citation", access = JsonProperty.Access.READ_ONLY)
        public String label() {
            if (article.isEmpty()) return "Преамбула " + law.nameRu;
            String unit = law == Statute.ZHK ? "ч. " : "п. ";
            return (point.isEmpty() ? "" : unit + point + " ") + "ст. " + article + " " + law.nameRu;
        }
        Document document() {
            return new Document(id, title + "\n" + text,
                    Map.of("law", law.name(), "article", article, "point", point));
        }
    }

    private static final Pattern POINT = Pattern.compile("^(\\d+(?:[.-]\\d+)*)\\.\\s+");
    private static final Pattern REPEALED = Pattern.compile(
            "(?iuU)^(?:(?:[\\d.-]+[.)]|(?:абзац|часть|части)(?: [\\p{L}\\d]+(?: - \\d+)?)?) )?" +
            "(?:утратил[аио]? силу\\b|не применя[ею]тся с \\d|наименование главы \\d+ исключено с \\d).*");
    private volatile View current;

    public LawLibrary(ObjectMapper mapper) throws IOException {
        var books = new EnumMap<Statute,CodeBook>(Statute.class);
        for (var law : Statute.values()) {
            try (var input = new ClassPathResource("law/" + law.key + ".json").getInputStream()) {
                var book = mapper.readValue(input, CodeBook.class);
                if (book.law() != law) throw new IOException("Неверное издание " + law);
                book.validate(null, book.retrievedOn());
                books.put(law,book);
            }
        }
        current = build(books);
    }

    View replacing(CodeBook book) {
        var books = new EnumMap<>(current.books());
        books.put(book.law(),book);
        return build(books);
    }

    private static View build(Map<Statute,CodeBook> books) {
        var sources = new LinkedHashMap<String, Source>();
        for (var book : books.values()) {
            if (!book.preamble().isEmpty())
                split(sources, book, new CodeBook.Article(1, "", "Основные понятия", book.preamble()));
            for (var article : book.articles())
                if (!article.excluded()) split(sources, book, article);
        }
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            var groups = new HashMap<String, List<Source>>();
            for (Source s : sources.values()) {
                digest.update((s.id() + "\0" + s.title() + "\0" + s.text() + "\0").getBytes(StandardCharsets.UTF_8));
                groups.computeIfAbsent(s.law().key + "-" + s.article(), key -> new ArrayList<>()).add(s);
            }
            groups.replaceAll((key, list) -> List.copyOf(list));
            return new View(Map.copyOf(books), Collections.unmodifiableMap(sources), Map.copyOf(groups),
                    HexFormat.of().formatHex(digest.digest()));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void split(Map<String, Source> sources, CodeBook book, CodeBook.Article article) {
        String point = "";
        StringBuilder buffer = new StringBuilder();
        int segment = 0;
        for (String line : article.text().lines().toList()) {
            if (REPEALED.matcher(line).matches()) continue;
            var matcher = POINT.matcher(line);
            boolean numbered = matcher.find();
            if (!buffer.isEmpty() && (numbered || buffer.length() + line.length() > 1600)) {
                add(sources, book, article, point, ++segment, buffer.toString());
                buffer.setLength(0);
            }
            if (numbered) point = matcher.group(1);
            if (!buffer.isEmpty()) buffer.append('\n');
            buffer.append(line);
        }
        if (!buffer.isEmpty()) add(sources, book, article, point, ++segment, buffer.toString());
        if (segment == 0) throw new IllegalArgumentException("Пустая статья " + article.number());
    }

    private static void add(Map<String, Source> sources, CodeBook book, CodeBook.Article article,
                            String point, int segment, String text) {
        var law = book.law();
        String id = law.key + "-" + (article.number().isEmpty() ? "intro" : article.number()) + "-" + segment;
        Source source = new Source(id, law, article.number(), point, article.title(),
                "ГАРАНТ от " + CodeBook.RUSSIAN.format(book.asOf()), law.articleUrl(article.number()),
                text, book.retrievedOn());
        if (sources.putIfAbsent(id, source) != null) throw new IllegalStateException("Повтор " + id);
    }

    View view() { return current; }
    void publish(View next) { current = next; }
    public Source find(String id) { return current.sources().get(id); }
    public Collection<Source> all() { return current.sources().values(); }
}
