package ru.pocketlawyer.rag;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.rag.Query;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockMultipartFile;
import ru.pocketlawyer.service.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CivilCodeTest {
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private LawLibrary code;
    private LawRetriever retriever;
    private static final String QUOTE = "Заказчик вправе отказаться от договора без оплаты оказанных услуг.";
    private static final String CONTRACT = "Договор оказания услуг\n4.2. " + QUOTE;

    @BeforeEach void setUp() throws Exception {
        code = new LawLibrary(json);
        retriever = new LawRetriever(code, Optional.empty());
    }

    private List<String> retrieve(String text) {
        return retriever.retrieve(new Query(text)).stream().map(d -> d.getId()).toList();
    }

    @Test void searchesWithoutNetworkAndExcludesRepealedProvisions() {
        assertTrue(code.all().stream().map(LawLibrary.Source::article).distinct().count() >= 1719);
        assertFalse(code.all().stream().anyMatch(s -> s.text().contains("Утратил силу")));
        assertTrue(retrieve(CONTRACT).containsAll(List.of("gk-782-1","gk-781-1")));
        assertTrue(retrieve("Квартира передаётся по договору найма. Выселение возможно без суда.").contains("gk-687-1"));
        assertTrue(retrieve("Договор подряда. Заказчик может отказаться в любой момент.").contains("gk-717-1"));
        assertTrue(retrieve("Применяется статья 381.1 ГК РФ.").contains("gk-381.1-1"));
        var labor = retrieve("Трудовой договор. Испытательный срок три месяца.");
        assertTrue(labor.contains("tk-70-1"));
        assertTrue(labor.stream().allMatch(id -> id.startsWith("tk-")));
        assertTrue(retrieve("Потребитель вправе отказаться от договора оказания услуг.").contains("zpp-32-1"));
        assertTrue(retrieve("Наниматель оплачивает коммунальные услуги.").contains("zhk-153-1"));
    }

    @Test void keepsNumbersAndLabelsSeparate() {
        for (String id : List.of("gk", "zhk", "tk", "zpp")) {
            String name = switch (id) {
                case "tk" -> "ТК РФ";
                case "zhk" -> "ЖК РФ";
                case "zpp" -> "Закона РФ «О защите прав потребителей»";
                default -> "ГК РФ";
            };
            var first = retrieve("Применяется статья 16 " + name).get(0);
            assertEquals(id + "-16-1", first);
            assertTrue(code.find(first).label().contains(name));
        }
        assertEquals("zpp-16-1",retrieve("ст. 16 ЗоЗПП").get(0));
        assertEquals("zpp-18-1",retrieve("ст. 18 Закона РФ № 2300-1").get(0));
        assertEquals("ч. 2 ст. 153 ЖК РФ",code.find(retrieve("ч. 2 ст. 153 ЖК РФ").get(0)).label());
        assertTrue(code.find("zpp-intro-1").text().contains("потребитель -"));
        assertNull(code.find("tk-351.2-1"));
        assertNull(code.find("zhk-201-1"));
        assertTrue(code.all().stream().noneMatch(s -> s.text().contains("Не применяется с 1 июля 2019") ||
                s.text().contains("Части 12 - 15 утратили силу") || s.text().contains("Наименование главы 35 исключено")));
        assertNull(code.find("zpp-26-1"));
    }

    @Test void acceptsOnlyRetrievedIdsAndVerbatimContractQuotes() throws Exception {
        var ctx = LegalContext.search(CONTRACT, retriever, code);
        var ids = json.readTree("[\"gk-782-1\", \"gk-782-1\", \"gk-11111-1\", \"gk-688-1\"]");
        assertEquals(List.of(code.find("gk-782-1")), ctx.resolve(ids,QUOTE));
        assertTrue(ctx.resolve(ids,"Придуманная цитата").isEmpty());
        assertTrue(LegalContext.EMPTY.resolve(ids,QUOTE).isEmpty());
        assertTrue(ctx.resolve(json.readTree("{}"),QUOTE).isEmpty());
    }

    @Test void degradesWhenVectorStoreIsDown() {
        var unavailable = mock(LawIndex.class);
        when(unavailable.keywords(anyString(),anyString(),anyString())).thenThrow(new IllegalStateException());
        retriever = new LawRetriever(code, Optional.of(unavailable));
        assertTrue(retrieve(CONTRACT).contains("gk-782-1"));
    }

    @Test void enrichesReviewedPromptAndReturnsCanonicalArticleInWebAndPdf() throws Exception {
        var client = mock(GigaChatClient.class);
        var service = new LegalAnalysisService(client, new AnalysisResponseParser(json), retriever, code, new ClassPathResource("prompts/contract-analysis-prompt.txt"));
        var file = new MockMultipartFile("file","contract.txt","text/plain",CONTRACT.getBytes(StandardCharsets.UTF_8));
        var masker = mock(LocalRedactor.class);
        when(masker.redact(CONTRACT)).thenReturn(new LocalRedactor.Result(CONTRACT, java.util.Map.of()));
        var reviews = new DocumentReviews(new DocumentValidator(), new DocumentTextExtractor(), masker);
        var draft = reviews.prepare(file, null);
        var approved = reviews.confirm(new DocumentReviews.Confirmation(draft.id(),true,List.of()), null);
        when(client.analyzeContract(eq(approved),contains("[gk-782-1]"))).thenReturn("""
            {"weaknesses":[{"quote":"%s","lawIds":["gk-782-1","gk-9999-1"],"legalBasis":[{"url":"https://invalid.example"}]}]}
            """.formatted(QUOTE));
        var answer = service.analyze(approved);
        assertEquals(List.of(code.find("gk-782-1"), code.find("gk-781-1")), answer.findings().get(0).legalBasis());
        var restored = json.readValue(json.writeValueAsBytes(answer),answer.getClass());
        var pdf = new ReportPdfService(code).create(restored);
        try (var doc = Loader.loadPDF(pdf)) {
            assertTrue(doc.getPage(0).getAnnotations().stream().anyMatch(PDAnnotationLink.class::isInstance));
        }
    }
}
