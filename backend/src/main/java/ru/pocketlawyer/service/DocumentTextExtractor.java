package ru.pocketlawyer.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.openxml4j.exceptions.InvalidFormatException;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;

@Service
public class DocumentTextExtractor {
    public String extract(MultipartFile file) throws IOException {
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        String text = name.endsWith(".txt") ? readText(file) : readDocument(file, name);
        text = text == null ? "" : text.trim();
        if (text.isBlank()) throw new IOException("Нет текстового слоя");
        return text;
    }

    private String readDocument(MultipartFile file, String name) throws IOException {
        // Use random access to the upload in /tmp (tmpfs in Compose), without a file-sized byte array.
        var path = Files.createTempFile("contract-", ".tmp");
        try {
            file.transferTo(path.toFile());
            if (name.endsWith(".pdf")) {
                try (var document = Loader.loadPDF(path.toFile())) {
                    return new PDFTextStripper().getText(document);
                }
            }
            if (name.endsWith(".docx")) {
                try (var pkg = OPCPackage.open(path.toFile(), PackageAccess.READ);
                     var document = new XWPFDocument(pkg);
                     var extractor = new XWPFWordExtractor(document)) {
                    return extractor.getText();
                } catch (InvalidFormatException e) {
                    throw new IOException("Неверный формат DOCX", e);
                }
            }
            throw new DocumentValidationException("Поддерживаются только файлы PDF, DOCX и TXT.");
        } finally {
            Files.deleteIfExists(path);
        }
    }

    private String readText(MultipartFile file) throws IOException {
        // Reject overlong input without reading a 200 MB TXT into a String or truncating the contract.
        try (var reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8)) {
            var text = new StringBuilder();
            char[] chunk = new char[8192];
            boolean previousCR = false;
            for (int n; (n = reader.read(chunk)) != -1;) {
                for (int i = 0; i < n; i++) {
                    char c = chunk[i];
                    if (c != '\n' || !previousCR) text.append(c == '\r' ? '\n' : c);
                    previousCR = c == '\r';
                }
                if (text.length() > DocumentReviews.MAX_CHARS)
                    throw new DocumentValidationException(DocumentReviews.TOO_LONG);
            }
            return text.toString();
        }
    }
}
