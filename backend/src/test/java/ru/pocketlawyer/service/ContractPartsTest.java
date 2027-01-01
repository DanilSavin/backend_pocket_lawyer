package ru.pocketlawyer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockMultipartFile;
import ru.pocketlawyer.rag.LawLibrary;
import ru.pocketlawyer.rag.LawRetriever;

import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ContractPartsTest {
    private final GigaChatClient client = mock(GigaChatClient.class);
    private final LawRetriever retriever = mock(LawRetriever.class);
    private final LegalAnalysisService service = new LegalAnalysisService(client,
            new AnalysisResponseParser(new ObjectMapper()), retriever, mock(LawLibrary.class),
            new ClassPathResource("prompts/contract-analysis-prompt.txt"));

    private DocumentReviews.Approved approved(String text) {
        var redactor = mock(LocalRedactor.class);
        when(redactor.redact(text.trim())).thenReturn(new LocalRedactor.Result(text.trim(), Map.of()));
        var reviews = new DocumentReviews(new DocumentValidator(), new DocumentTextExtractor(), redactor);
        var file = new MockMultipartFile("file","contract.txt","text/plain",text.getBytes(StandardCharsets.UTF_8));
        var draft = reviews.prepare(file, null);
        return reviews.confirm(new DocumentReviews.Confirmation(draft.id(),true,List.of()), null);
    }

    private static String part(String summary) {
        return """
                {"summary":"%s","riskLevel":"MEDIUM","strengths":["Срок"],"weaknesses":[
                {"title":"%s","severity":"HIGH","clause":"1","quote":"Условие договора"}]}
                """.formatted(summary,summary);
    }

    @Test void completeMillionCharacterDocumentAndNoDroppedFindings() {
        var text = new StringBuilder("я".repeat(1_000_000));
        text.replace(0,5,"Старт");
        String quote = "Условие договора";
        text.replace(10,10+quote.length(),quote);
        text.replace(39_999,40_001,"😀");
        text.replace(500_000,500_004,"Срок");
        text.replace(999_995,1_000_000,"Конец");
        var approved = approved(text.toString());
        var chunks = new ArrayList<String>();
        var progress = new ArrayList<Integer>();
        when(client.analyzeContract(any(),anyString())).thenAnswer(call -> {
            String sent = call.<DocumentReviews.Approved>getArgument(0).text();
            assertTrue(StandardCharsets.UTF_8.newEncoder().canEncode(sent));
            assertTrue(sent.getBytes(StandardCharsets.UTF_8).length <= 80_000);
            chunks.add(sent);
            return part(sent.contains("Конец") ? "Последний риск" : "Риск " + chunks.size());
        });
        when(client.summarizeParts(contains("Последний риск"))).thenReturn("""
                {"summary":"Общий итог","riskLevel":"HIGH","weaknesses":[],"strengths":[]}
                """);
        var report = service.analyze(approved, (n,total) -> progress.add(n));
        assertEquals(0,progress.get(0));
        assertEquals(chunks.size(),progress.get(progress.size()-1));
        assertTrue(chunks.size()>10);
        var joined = new StringBuilder(chunks.get(0));
        for (String chunk : chunks.subList(1,chunks.size())) {
            int overlap = 1200;
            if (Character.isLowSurrogate(joined.charAt(joined.length()-overlap))) overlap++;
            assertEquals(joined.substring(joined.length()-overlap),chunk.substring(0,overlap));
            joined.append(chunk.substring(overlap));
        }
        assertEquals(text.toString(),joined.toString());
        assertEquals("Общий итог",report.summary());
        assertEquals("HIGH",report.riskLevel());
        assertEquals(chunks.size(),report.findings().size());
        assertEquals("Последний риск",report.findings().get(chunks.size()-1).title());
        assertEquals(List.of("Срок"),report.strengths());
        assertEquals(text.toString().getBytes(StandardCharsets.UTF_8).length,report.fileSizeBytes());
        assertEquals(chunks.size(),mockingDetails(retriever).getInvocations().size());
    }

    @Test void stopsOnIncompleteSecondResponse() {
        var approved = approved("Условие договора.\n".repeat(6000));
        when(client.analyzeContract(any(), anyString())).thenReturn(part("Начало"),"{}");
        assertThrows(GigaChatException.class, () -> service.analyze(approved));
        verify(client,times(3)).analyzeContract(any(),anyString());
        verify(client,never()).summarizeParts(anyString());
    }

    @Test void retriesOnlyAnInvalidPartAndKeepsThePreviousReport() {
        var approved = approved("Условие договора.\n".repeat(3000));
        when(client.analyzeContract(any(),anyString())).thenReturn(part("Первый"),"{}",part("Второй"));
        when(client.summarizeParts(anyString())).thenReturn(part("Резюме"));
        var result = service.analyze(approved);
        assertEquals(2,result.findings().size());
        var sent = org.mockito.ArgumentCaptor.forClass(DocumentReviews.Approved.class);
        verify(client,times(3)).analyzeContract(sent.capture(),anyString());
        assertNotSame(sent.getAllValues().get(0),sent.getAllValues().get(1));
        assertSame(sent.getAllValues().get(1),sent.getAllValues().get(2));
    }

    @Test void keepsAllParagraphsAndMergesDuplicateFindings() {
        var text = "Условие договора.\n".repeat(3000);
        var approved = approved(text);
        var pieces = ContractParts.split(approved);
        assertEquals(2,pieces.size());
        assertTrue(pieces.get(0).text().endsWith("\n"));
        assertEquals(approved.text(), pieces.get(0).text()+pieces.get(1).text().substring(1200));
        when(client.analyzeContract(any(), anyString())).thenReturn(part("Риск"));
        when(client.summarizeParts(anyString())).thenReturn(part("Резюме"));
        assertEquals(1,service.analyze(approved).findings().size());
    }
}
