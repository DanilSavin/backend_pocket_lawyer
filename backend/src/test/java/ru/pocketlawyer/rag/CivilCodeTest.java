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
    private CivilCode code;
    private CivilCodeRetriever retriever;
    private static final String QUOTE = "Заказчик вправе отказаться от договора без оплаты оказанных услуг.";
    private static final String CONTRACT = "Договор оказания услуг\n4.2. " + QUOTE;

    @BeforeEach void setUp() throws Exception {
        code = new CivilCode(json);
        retriever = new CivilCodeRetriever(code, Optional.empty());
    }

    private List<String> retrieve(String text) {
        return retriever.retrieve(new Query(text)).stream().map(d -> d.getId()).toList();
    }

    @Test void searchesWithoutNetworkAndExcludesRepealedProvisions() {
        assertTrue(code.all().stream().map(CivilCode.Source::article).distinct().count() >= 139);
        assertFalse(code.all().stream().anyMatch(s -> s.text().contains("Утратил силу")));
        assertTrue(retrieve(CONTRACT).containsAll(List.of("gk-782-1","gk-781-1")));
        assertTrue(retrieve("Квартира передаётся по договору найма. Выселение возможно без суда.").contains("gk-687-1"));
        assertTrue(retrieve("Договор подряда. Заказчик может отказаться в любой момент.").contains("gk-717-1"));
        assertTrue(retrieve("Применяется статья 381.1 ГК РФ.").contains("gk-381.1-1"));
        assertTrue(retrieve("Трудовой договор. Испытательный срок три месяца.").isEmpty());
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
        when(unavailable.keywords(anyString())).thenThrow(new IllegalStateException());
        retriever = new CivilCodeRetriever(code, Optional.of(unavailable));
        assertTrue(retrieve(CONTRACT).contains("gk-782-1"));
    }

    @Test void enrichesAttachmentPromptAndReturnsCanonicalArticleInWebAndPdf() throws Exception {
        var client = mock(GigaChatClient.class);
        var service = new LegalAnalysisService(client, new AnalysisResponseParser(json), new DocumentValidator(),
                new DocumentTextExtractor(), retriever, code, new ClassPathResource("prompts/contract-analysis-prompt.txt"));
        var file = new MockMultipartFile("file","contract.txt","text/plain",CONTRACT.getBytes(StandardCharsets.UTF_8));
        when(client.analyzeContract(eq(file),contains("[gk-782-1]"))).thenReturn("""
            {"weaknesses":[{"quote":"%s","lawIds":["gk-782-1","gk-9999-1"],"legalBasis":[{"url":"https://invalid.example"}]}]}
            """.formatted(QUOTE));
        var answer = service.analyze(file);
        assertEquals(List.of(code.find("gk-782-1")), answer.findings().get(0).legalBasis());
        var restored = json.readValue(json.writeValueAsBytes(answer),answer.getClass());
        var pdf = new ReportPdfService(code).create(restored);
        try (var doc = Loader.loadPDF(pdf)) {
            assertTrue(doc.getPage(0).getAnnotations().stream().anyMatch(PDAnnotationLink.class::isInstance));
        }
    }
}
