package ru.pocketlawyer.api;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import ru.pocketlawyer.service.*;

import java.io.ByteArrayOutputStream;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DocumentPreviewTest {
    private final LegalAnalysisService service = mock(LegalAnalysisService.class);
    private final LocalRedactor redactor = mock(LocalRedactor.class);
    private final DocumentReviews reviews = new DocumentReviews(new DocumentValidator(), new DocumentTextExtractor(), redactor);
    private final DocumentController controller = new DocumentController(service,mock(ReportPdfService.class),reviews,new com.fasterxml.jackson.databind.ObjectMapper());

    @Test void sendsProgressAndOnlyOneCompleteReport() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        when(redactor.redact(anyString())).thenReturn(new LocalRedactor.Result("Договор", Map.of()));
        var draft = controller.prepare(new MockMultipartFile("file","test.txt",null,"test".getBytes()));
        when(service.analyze(any(),any())).thenAnswer(call -> {
            var progress = call.<java.util.function.BiConsumer<Integer,Integer>>getArgument(1);
            progress.accept(0,2);
            progress.accept(1,2);
            progress.accept(2,2);
            return new AnalysisResponse("Договор.txt",14,"Итог",List.of(),"LOW",List.of(),"Оговорка");
        });
        var result = mvc.perform(post("/api/documents/analyze?progress=true").contentType("application/json")
                .content(json.writeValueAsBytes(new DocumentReviews.Confirmation(draft.id(),true,List.of()))))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertEquals("application/x-ndjson", result.getContentType());
        var lines = result.getContentAsString(java.nio.charset.StandardCharsets.UTF_8).lines().toList();
        assertEquals(4,lines.size());
        for (int i=0;i<3;i++) assertEquals(i,json.readTree(lines.get(i)).get("completed").asInt());
        assertEquals("Итог",json.readTree(lines.get(3)).at("/result/summary").asText());
        assertEquals("Договор",json.readTree(lines.get(3)).at("/result/previewText").asText());
    }

    @Test void reportsFailureWithoutExposingProviderOrTechnicalDetails() {
        var error = controller.handle(new GigaChatException("sensitive details"));
        assertEquals("Не удалось проверить договор. Попробуйте ещё раз позже.", error.message());
        assertFalse(error.message().contains("sensitive"));
    }

    @Test void cannotPostOriginalToAnalysisEndpoint() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();
        mvc.perform(multipart("/api/documents/analyze").file("file",new byte[]{1}))
                .andExpect(status().isUnsupportedMediaType());
        verifyNoInteractions(service,redactor);
    }

    @Test void confirmationReplaysSequentialOffsetsAndReturnsOnlyReviewedCopy() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();
        var text = "😀 Код А.1\nА.1 А01 [ФИО_1]";
        when(redactor.redact(anyString())).thenReturn(new LocalRedactor.Result(text, Map.of("ФИО",1)));
        var draft = controller.prepare(new MockMultipartFile("file","Иванов.txt",null,
                "Код Иванов".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        var expected = "😀 Код [СКРЫТО]\n[СКРЫТО] [СКРЫТО] [ФИО_1]";
        var second = expected.lastIndexOf("[СКРЫТО]");
        when(service.analyze(any())).thenReturn(
                new AnalysisResponse("Договор.txt", 100, "Итог", List.of(), "LOW", List.of(), "Оговорка"));
        String confirmation = """
                {"id":"%s","confirmed":true,"masks":[{"start":7,"end":10,"all":true},
                {"start":%d,"end":%d,"all":false}]}
                """.formatted(draft.id(),second,second+3);
        mvc.perform(post("/api/documents/analyze").contentType("application/json").content(confirmation))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.previewText").value(expected))
                .andExpect(jsonPath("$.fileName").value("Договор.txt"))
                .andExpect(jsonPath("$.summary").value("Итог"));
        verify(service).analyze(argThat(doc -> doc.text().equals(expected)));
    }

    @Test void docxIsNeverForwardedAndOnlyApprovedTextBecomesPreview() throws Exception {
        var buffer = new ByteArrayOutputStream();
        try (var doc = new XWPFDocument()) {
            doc.createParagraph().createRun().setText("Иванов заключил договор. Код Луна, Луна.");
            doc.write(buffer);
        }
        var file = new MockMultipartFile("file","Иванов.docx",null,buffer.toByteArray());
        var text = "[ФИО_1] заключил договор. Код Луна, Луна.";
        when(redactor.redact("Иванов заключил договор. Код Луна, Луна."))
                .thenReturn(new LocalRedactor.Result(text, Map.of("ФИО",1)));
        var draft = controller.prepare(file);
        assertEquals(text,draft.text());
        var mask = new DocumentReviews.Mask(text.indexOf("Луна"),text.indexOf("Луна")+4,true);
        var unchecked = new DocumentReviews.Confirmation(draft.id(),false,List.of(mask));
        assertThrows(DocumentValidationException.class, () -> controller.analyze(unchecked));
        verifyNoInteractions(service);
        var approved = new DocumentReviews.Confirmation(draft.id(),true,List.of(mask));
        var result = controller.analyze(approved);
        assertEquals("[ФИО_1] заключил договор. Код [СКРЫТО], [СКРЫТО].", result.previewText());
        assertThrows(DocumentValidationException.class, () -> controller.analyze(approved));
        verify(service).analyze(argThat(doc -> doc.text().equals(result.previewText())));
    }
}
