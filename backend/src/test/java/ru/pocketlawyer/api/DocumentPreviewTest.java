package ru.pocketlawyer.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import ru.pocketlawyer.service.DocumentTextExtractor;
import ru.pocketlawyer.service.GigaChatException;
import ru.pocketlawyer.service.LegalAnalysisService;
import ru.pocketlawyer.service.ReportPdfService;

import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DocumentPreviewTest {
    @Test
    void namesProviderWithoutExposingTechnicalDetails() {
        var controller = new DocumentController(mock(LegalAnalysisService.class),
                mock(ReportPdfService.class), new DocumentTextExtractor());
        var error = controller.handle(new GigaChatException("GigaChat: upstream error"));
        assertTrue(error.message().contains("GigaChat"));
        assertFalse(error.message().contains("upstream error"));
    }

    @Test
    void includesExtractedTextOnlyOnRequestAndKeepsReportFields() throws Exception {
        var buffer = new ByteArrayOutputStream();
        try (var doc = new XWPFDocument()) {
            doc.createParagraph().createRun().setText("Срок аренды");
            doc.write(buffer);
        }
        var file = new MockMultipartFile("file", "test.docx", null, buffer.toByteArray());
        var service = mock(LegalAnalysisService.class);
        var response = new AnalysisResponse("test.docx", file.getSize(), "Итог", List.of(), "LOW", List.of(), "");
        when(service.analyze(file)).thenReturn(response);
        var controller = new DocumentController(service, mock(ReportPdfService.class), new DocumentTextExtractor());
        var mapper = new ObjectMapper();
        assertEquals(mapper.valueToTree(response), mapper.valueToTree(controller.analyze(file, false)));
        var json = mapper.valueToTree(controller.analyze(file, true));
        assertEquals("Срок аренды", json.path("previewText").asText());
        assertEquals("Итог", json.path("summary").asText());
    }
}
