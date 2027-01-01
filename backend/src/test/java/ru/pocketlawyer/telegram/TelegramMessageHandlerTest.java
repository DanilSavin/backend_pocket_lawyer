package ru.pocketlawyer.telegram;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import ru.pocketlawyer.api.AnalysisResponse;
import ru.pocketlawyer.service.*;
import java.util.List;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class TelegramMessageHandlerTest {
    private final TelegramClient client = mock(TelegramClient.class);
    private final LegalAnalysisService analysis = mock(LegalAnalysisService.class);
    private final ReportPdfService pdf = mock(ReportPdfService.class);
    private final LocalRedactor redactor = mock(LocalRedactor.class);
    private final DocumentReviews reviews = new DocumentReviews(new DocumentValidator(), new DocumentTextExtractor(), redactor);
    private final TelegramMessageHandler handler = new TelegramMessageHandler(client, analysis, pdf, reviews);

    private String confirmCommand() {
        return "/confirm_" + reviews.telegram(123L).id().toString().replace("-", "").substring(0,16);
    }

    private void command(String cmd) throws Exception {
        handler.handle(json.readTree("""
            {"message":{"chat":{"id":123,"type":"private"},"text":"%s"}}
            """.formatted(cmd)));
    }

    private byte[] content() {
        when(redactor.redact(anyString())).thenReturn(new LocalRedactor.Result("Договор [ФИО_1]\nСекрет",java.util.Map.of()));
        return "Договор Иванов\nСекрет".getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
    private final ObjectMapper json = new ObjectMapper();

    @Test void sendsSummaryAndPdfToTheOriginatingChat() throws Exception {
        var result = new AnalysisResponse("contract.txt", 4, "Резюме", List.of(), "LOW", List.of(), "Оговорка");
        doReturn(content()).when(client).download("document-id");
        when(analysis.analyze(any())).thenReturn(result);
        when(pdf.create(result)).thenReturn(new byte[]{5, 6});
        handler.handle(json.readTree("""
            {"message":{"chat":{"id":123,"type":"private"},"document":{
              "file_name":"contract.txt","file_size":4,"file_id":"document-id"}}}
            """));
        verify(client).preview(eq(123L),any());
        verifyNoInteractions(analysis, pdf);
        String old = confirmCommand();
        command("/hide 2");
        command(old);
        verifyNoInteractions(analysis, pdf);
        String current = confirmCommand();
        command(current);
        command(current);
        verify(client).message(eq(123L), contains("Низкий риск"));
        verify(client).document(eq(123L), eq(new byte[]{5, 6}));
        verify(analysis).analyze(argThat(doc -> doc.text().equals("Договор [ФИО_1]\n[СКРЫТО]")));
    }

    @Test void rejectsOversizedDocumentsBeforeDownload() throws Exception {
        handler.handle(json.readTree("""
            {"message":{"chat":{"id":123,"type":"private"},"document":{
              "file_name":"contract.pdf","file_size":20971521,"file_id":"document-id"}}}
            """));
        verify(client).message(eq(123L), contains("20 МБ"));
        verify(client, never()).download(anyString());
        verifyNoInteractions(analysis, pdf);
    }

    @Test void ignoresGroups() throws Exception {
        handler.handle(json.readTree("{\"message\":{\"chat\":{\"id\":-123,\"type\":\"group\"}}}"));
        verifyNoInteractions(client, analysis, pdf);
    }

    @Test void reportsAnalysisFailureWithoutInternalDetails() throws Exception {
        doReturn(content()).when(client).download("id");
        when(analysis.analyze(any())).thenThrow(new GigaChatException("internal details"));
        handler.handle(json.readTree("""
            {"message":{"chat":{"id":123,"type":"private"},"document":{
              "file_name":"contract.txt","file_size":4,"file_id":"id"}}}
            """));
        command(confirmCommand());
        verify(client).message(123L, GigaChatException.USER_MESSAGE);
        verifyNoInteractions(pdf);
    }

    @Test void hidesTelegramDownloadErrorsFromUsers() throws Exception {
        when(client.download("id")).thenThrow(new TelegramApiException("internal credentials"));
        handler.handle(json.readTree("""
            {"message":{"chat":{"id":123,"type":"private"},"document":{
              "file_name":"contract.txt","file_size":4,"file_id":"id"}}}
            """));
        verify(client).message(eq(123L), startsWith("Не удалось завершить обработку"));
        verifyNoInteractions(analysis, pdf);
    }

    @Test void truncationDoesNotSplitSurrogatePairs() {
        assertEquals("a…", TelegramMessageHandler.abbreviate("a😀b", 2));
    }
}
