package ru.pocketlawyer.rag;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.rag.Query;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class CivilCodeUpdatesTest {
    @TempDir Path directory;
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private LawLibrary code;
    private LawUpdates updates;
    private CodeBook book;

    @BeforeEach void setup() throws Exception {
        code = new LawLibrary(json);
        book = code.view().books().get(Statute.GK);
        updates = new LawUpdates(code, Optional.empty(), json, directory.toString(), false);
    }

    @Test void allPartsAndCompoundNumbersAreSearchable() {
        var search = new LawRetriever(code, Optional.empty());
        for (String article : List.of("123.7-1","782","1112","1225","1541")) {
            var docs = search.retrieve(new Query("Применяется статья " + article + " ГК РФ"));
            assertEquals("gk-" + article + "-1", docs.get(0).getId());
        }
        assertNull(code.find("gk-1478-1"));
        var exact = search.retrieve(new Query("Согласно п. 5 ст. 1229 ГК РФ"));
        assertEquals("5", code.find(exact.get(0).getId()).point());
        assertEquals("1229", code.find(exact.get(0).getId()).article());
        assertTrue(code.all().stream().noneMatch(s -> s.text().toLowerCase(Locale.ROOT).contains("утратил силу")));
        assertEquals(4, updates.status().laws().get(Statute.GK).headingsByPart().size());
        assertEquals(updates.status().articles(),code.all().stream().filter(s -> !s.article().isEmpty()).map(s -> s.law() + s.article()).distinct().count());
    }

    @Test void rejectsRollbackMissingArticlesAndAbnormalTruncation() throws Exception {
        var before = code.view();
        assertFalse(updates.install(book,book.retrievedOn()));
        var cache = directory.resolve("gk.json");
        var saved = Files.readAllBytes(cache);
        var list = new ArrayList<>(book.articles());
        var first = list.get(0);
        list.set(0,new CodeBook.Article(1,"1",first.title(),"1. Обрыв"));
        for (var candidate : List.of(
                new CodeBook(Statute.GK,book.retrievedOn(),book.asOf().minusDays(1),book.articles(),""),
                new CodeBook(Statute.GK,book.retrievedOn(),book.asOf(),list,""),
                new CodeBook(Statute.GK,book.retrievedOn(),book.asOf(),book.articles().subList(1,book.articles().size()),""))) {
            assertThrows(IllegalArgumentException.class, () -> updates.install(candidate,book.retrievedOn()));
            assertSame(before,code.view());
            assertArrayEquals(saved,Files.readAllBytes(cache));
        }
    }

    @Test void updatesWithoutRestartAndRestoresPersistedBook() throws Exception {
        var before = code.view();
        var search = new LawRetriever(code, Optional.empty());
        var query = new Query("Квазитестовая формулировка");
        search.retrieve(query);
        var list = new ArrayList<>(book.articles());
        var first = list.get(0);
        list.set(0,new CodeBook.Article(1,"1","Квазитестовая норма","Квазитестовая формулировка\n"+first.text()));
        var changed = new CodeBook(Statute.GK,book.retrievedOn(),book.asOf(),list,"");
        assertTrue(updates.install(changed,book.retrievedOn()));
        assertNotEquals(before.revision(),code.view().revision());
        assertEquals("gk-1-1",search.retrieve(query).get(0).getId());
        assertFalse(before.sources().get("gk-1-1").text().contains("Квазитестовая"));
        var restored = new LawLibrary(json);
        new LawUpdates(restored, Optional.empty(), json, directory.toString(), false);
        assertEquals(code.view().revision(),restored.view().revision());
        Files.writeString(directory.resolve("gk.json"),"{");
        var fallback = new LawLibrary(json);
        new LawUpdates(fallback, Optional.empty(),json,directory.toString(),false);
        assertEquals(before.revision(),fallback.view().revision());
    }

    @Test void isolatesUpdatesAndPersistsDifferentEditions() throws Exception {
        var before = code.view();
        var labor = before.books().get(Statute.TK);
        var date = labor.retrievedOn().plusDays(1);
        var newer = new CodeBook(Statute.TK,date,date,labor.articles(),"");
        assertTrue(updates.install(newer,date));
        assertEquals(before.revision(),code.view().revision());
        assertEquals(date,code.find("tk-70-1").retrievedOn());
        assertEquals(before.sources().get("gk-70-1"),code.find("gk-70-1"));
        assertTrue(Files.exists(directory.resolve("tk.json")));
        assertThrows(IllegalArgumentException.class, () -> updates.install(labor,date));
        assertEquals(date,updates.status().laws().get(Statute.TK).asOf());
        assertEquals(book.asOf(),updates.status().laws().get(Statute.GK).asOf());
    }

    @Test void parsesWholeBookAndRejectsMismatchedSource() throws Exception {
        var xml = new StringBuilder("<FictionBook><book-title>Гражданский кодекс РФ</book-title>")
                .append("<document-info><id>10164072</id><date value=\"").append(book.asOf())
                .append("\"/></document-info>");
        var parts = List.of("первая","вторая","третья","четвертая");
        int part=0;
        for (var a : book.articles()) {
            if (part != a.part()) {
                part=a.part();
                xml.append("<title>Часть ").append(parts.get(part-1)).append("</title>");
            }
            xml.append("<section><title><p>Статья ").append(a.number()).append(". <![CDATA[")
                    .append(a.title()).append("]]></p></title>");
            a.text().lines().forEach(line -> xml.append("<p><![CDATA[").append(line).append("]]></p>"));
            xml.append("</section>");
        }
        var content = xml.append("</FictionBook>").toString();
        assertEquals(book,CodeBook.parse(Statute.GK,content.getBytes(StandardCharsets.UTF_8),book.retrievedOn()));
        var wrong = content.replaceFirst("10164072","111").getBytes(StandardCharsets.UTF_8);
        assertThrows(IllegalArgumentException.class,() -> CodeBook.parse(Statute.GK,wrong,book.retrievedOn()));
    }
}
