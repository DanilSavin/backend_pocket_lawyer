package ru.pocketlawyer.api;

import ru.pocketlawyer.service.LegalAnalysisService;
import ru.pocketlawyer.service.DocumentReviews;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import ru.pocketlawyer.service.GigaChatException;
import ru.pocketlawyer.service.ReportPdfService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;
import ru.pocketlawyer.service.DocumentValidationException;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {
    private static final Logger log = LoggerFactory.getLogger(DocumentController.class);
    private final LegalAnalysisService analysisService;
    private final ReportPdfService reportPdfService;

    private final DocumentReviews reviews;

    public DocumentController(LegalAnalysisService analysisService, ReportPdfService reportPdfService,
                              DocumentReviews reviews) {
        this.reviews = reviews;
        this.analysisService = analysisService;
        this.reportPdfService = reportPdfService;
    }

    @ModelAttribute
    public void noStore(jakarta.servlet.http.HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
    }

    @PostMapping(value = "/prepare", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public DocumentReviews.Draft prepare(@RequestParam("file") MultipartFile file) {
        return reviews.prepare(file, null);
    }

    public record Discard(UUID id) {}

    @PostMapping(value = "/discard", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void discard(@RequestBody Discard discard) {
        reviews.discard(discard.id());
    }

    @PostMapping(value = "/analyze", consumes = MediaType.APPLICATION_JSON_VALUE)
    public WebAnalysis analyze(@RequestBody DocumentReviews.Confirmation request) {
        var approved = reviews.confirm(request, null);
        return new WebAnalysis(analysisService.analyze(approved), approved.text());
    }

    public record WebAnalysis(@JsonUnwrapped AnalysisResponse analysis, String previewText) {}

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
        log.warn("Ошибка интеграции GigaChat");
        return new ErrorResponse(GigaChatException.USER_MESSAGE);
    }

    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse invalidJson() { return new ErrorResponse("Проверьте параметры запроса."); }

    public record ErrorResponse(String message) {}
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    @ExceptionHandler(DocumentValidationException.class)
    public ErrorResponse handle(DocumentValidationException e) { return new ErrorResponse(e.getMessage()); }
    public static class ApiException extends RuntimeException { public ApiException(String message) { super(message); } }
}
