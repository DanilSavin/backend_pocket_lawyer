package ru.pocketlawyer.rag;

import org.w3c.dom.Element;
import org.w3c.dom.Node;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;

/** Only statute headings and paragraphs enter the search index. */
public record CodeBook(Statute law, LocalDate retrievedOn, LocalDate asOf, List<Article> articles, String preamble) {
    public static final ZoneId MOSCOW = ZoneId.of("Europe/Moscow");
    static final DateTimeFormatter RUSSIAN = DateTimeFormatter.ofPattern("dd.MM.uuuu");
    private static final List<String> PARTS = List.of("Часть первая", "Часть вторая", "Часть третья", "Часть четвертая", "Часть пятая", "Часть шестая");
    private static final Pattern ARTICLE = Pattern.compile("^Статья (\\d+(?:[.-]\\d+)*)\\. (.+)$");
    private static final Pattern SPACE = Pattern.compile("[\\p{Z}\\s]+");
    public CodeBook {
        // Copies of the Civil Code from before the multi-law migration have no law field.
        if (law == null) law = Statute.GK;
        if (preamble == null) preamble = "";
        articles = List.copyOf(articles);
    }

    public record Article(int part, String number, String title, String text) {
        boolean excluded() { return title.startsWith("Утратила силу") || title.startsWith("Не применяется с "); }
    }

    private static String text(Node node) {
        return SPACE.matcher(node.getTextContent()).replaceAll(" ").strip();
    }

    public static CodeBook parse(Statute law, byte[] bytes, LocalDate today) throws Exception {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        factory.setXIncludeAware(false);
        var doc = factory.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
        var info = (Element) doc.getElementsByTagName("document-info").item(0);
        if (!law.documentId.equals(text(info.getElementsByTagName("id").item(0))) ||
                !law.title.equals(text(doc.getElementsByTagName("book-title").item(0))))
            throw new IllegalArgumentException("Неверное издание");
        LocalDate edition = LocalDate.parse(((Element) info.getElementsByTagName("date").item(0)).getAttribute("value"));
        var result = new ArrayList<Article>();
        var titles = doc.getElementsByTagName("title");
        int part = law.parts.size() == 1 ? 1 : 0;
        var preamble = new StringJoiner("\n");
        if (law == Statute.ZPP) {
            var paragraphs = doc.getElementsByTagName("p");
            for (int i = 0; i < paragraphs.getLength(); i++) {
                String line = text(paragraphs.item(i));
                if (line.startsWith("Глава I.")) break;
                if (line.startsWith("Настоящий Закон регулирует") || preamble.length() > 0 && !line.isBlank())
                    preamble.add(line);
            }
        }
        for (int i=0; i<titles.getLength(); i++) {
            var title = titles.item(i);
            String heading = text(title);
            if (PARTS.contains(heading)) {
                if (++part != PARTS.indexOf(heading)+1) throw new IllegalArgumentException("Нарушен порядок частей");
                continue;
            }
            if (!heading.startsWith("Статья ")) continue;
            var matcher = ARTICLE.matcher(heading);
            if (!matcher.matches()) throw new IllegalArgumentException("Не распознан номер статьи");
            StringJoiner body = new StringJoiner("\n");
            for (var child=title.getNextSibling(); child!=null; child=child.getNextSibling()) {
                if (!(child instanceof Element element)) continue;
                if ("empty-line".equals(element.getTagName())) continue;
                if (!"p".equals(element.getTagName())) throw new IllegalArgumentException("Изменилась структура статьи");
                String line = text(element);
                if (line.equals("Президент Российской Федерации")) break;
                if (!line.isEmpty()) body.add(line);
            }
            result.add(new Article(part, matcher.group(1), matcher.group(2), body.toString()));
        }
        var book = new CodeBook(law, today, edition, result, preamble.toString());
        book.validate(null, today);
        return book;
    }

    void validate(CodeBook previous, LocalDate today) {
        if (asOf.isAfter(today) || asOf.isAfter(retrievedOn) || retrievedOn.isAfter(today) ||
                previous != null && (previous.law() != law || asOf.isBefore(previous.asOf())))
            throw new IllegalArgumentException("Недопустимая дата издания");
        if (law == Statute.ZPP && (preamble.length() < 2500 || !preamble.contains("потребитель -") ||
                previous != null && preamble.length()*2 < previous.preamble().length()))
            throw new IllegalArgumentException("Неполная преамбула");
        var byNumber = new HashMap<String, Article>();
        int[] counts = new int[law.parts.size()];
        int length = 0;
        for (Article a : articles) {
            int p = a.part()-1;
            if (p<0 || p>=counts.length || !a.number().matches("\\d+(?:[.-]\\d+)*") ||
                    byNumber.put(a.number(), a) != null || a.title().isBlank() ||
                    a.text().isBlank() != a.excluded() || a.text().contains("\uFFFD"))
                throw new IllegalArgumentException("Неверные данные статьи " + a.number());
            int major = Integer.parseInt(a.number().split("[.-]")[0]);
            var range = law.parts.get(p);
            if (major<range.first() || major>range.last()) throw new IllegalArgumentException("Неверная часть " + a.number());
            counts[p]++;
            length += a.text().length();
        }
        for (int i=0; i<counts.length; i++) {
            var range = law.parts.get(i);
            if (counts[i]<range.minimum() || !byNumber.containsKey(Integer.toString(range.first())) ||
                    i == counts.length-1 && !byNumber.containsKey(law == Statute.GK ? "1541" : Integer.toString(range.last())))
                throw new IllegalArgumentException("Неполная часть " + (i+1));
        }
        if (length<law.minimumLength) throw new IllegalArgumentException("Слишком короткий текст закона");
        if (previous != null) {
            int changes = 0;
            for (var old : previous.articles()) {
                var current = byNumber.get(old.number());
                if (current == null || (!current.excluded() && current.text().length()*2 < old.text().length()))
                    throw new IllegalArgumentException("Проверьте сокращение статьи " + old.number());
                if (!current.equals(old)) changes++;
            }
            if (changes + articles.size()-previous.articles().size()>Math.min(150,previous.articles().size()/3))
                throw new IllegalArgumentException("Требуется проверка массовых изменений");
        }
    }
}
