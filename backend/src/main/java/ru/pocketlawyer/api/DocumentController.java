package ru.pocketlawyer.api;

import ru.pocketlawyer.service.LegalAnalysisService;
import ru.pocketlawyer.service.DocumentTextExtractor;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import ru.pocketlawyer.service.GigaChatException;
import ru.pocketlawyer.service.ReportPdfService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import ru.pocketlawyer.service.DocumentValidationException;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {
    private static final Logger log = LoggerFactory.getLogger(DocumentController.class);
    private final LegalAnalysisService analysisService;
    private final ReportPdfService reportPdfService;

    private final DocumentTextExtractor extractor;

    public DocumentController(LegalAnalysisService analysisService, ReportPdfService reportPdfService,
                              DocumentTextExtractor extractor) {
        this.extractor = extractor;
        this.analysisService = analysisService;
        this.reportPdfService = reportPdfService;
    }

    @PostMapping(value = "/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public WebAnalysis analyze(@RequestParam("file") MultipartFile file,
                               @RequestParam(value = "preview", defaultValue = "false") boolean preview) {
        if (file.isEmpty()) throw new ApiException("Выберите непустой файл.");
        var result = analysisService.analyze(file);
        String text = null;
        if (preview && !result.fileName().toLowerCase(java.util.Locale.ROOT).endsWith(".txt")) {
            try {
                text = extractor.extract(file);
            } catch (IOException | RuntimeException e) {
                log.warn("Предпросмотр недоступен, возвращаем разбор без текста");
            }
        }
        return new WebAnalysis(result, text);
    }

    public record WebAnalysis(@JsonUnwrapped AnalysisResponse analysis,
            @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
            String previewText) {}

    @PostMapping(value = "/report", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_PDF_VALUE)
    public org.springframework.http.ResponseEntity<byte[]> report(@RequestBody AnalysisResponse analysis) {
        byte[] pdf = reportPdfService.create(analysis);
        return org.springframework.http.ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=legal-analysis.pdf")
                .header("Content-Type", MediaType.APPLICATION_PDF_VALUE)
                .body(pdf);
    }

    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(ApiException.class)
    public ErrorResponse handle(ApiException e) { return new ErrorResponse(e.getMessage()); }

    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    @ExceptionHandler(GigaChatException.class)
    public ErrorResponse handle(GigaChatException e) {
        log.warn("Ошибка интеграции GigaChat: {}", e.getMessage());
        return new ErrorResponse(GigaChatException.USER_MESSAGE);
    }

    public record ErrorResponse(String message) {}
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(DocumentValidationException.class)
    public ErrorResponse handle(DocumentValidationException e) { return new ErrorResponse(e.getMessage()); }
    public static class ApiException extends RuntimeException { public ApiException(String message) { super(message); } }
}
