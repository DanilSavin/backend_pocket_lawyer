package ru.pocketlawyer.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ru.pocketlawyer.api.AnalysisResponse;
import ru.pocketlawyer.rag.CivilCode;
import ru.pocketlawyer.rag.CivilCodeRetriever;
import ru.pocketlawyer.rag.LegalContext;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Service
public class LegalAnalysisService {
    private final GigaChatClient gigaChat;
    private final AnalysisResponseParser parser;
    private final DocumentValidator validator;
    private final String prompt;
    private final DocumentTextExtractor extractor;
    private final CivilCodeRetriever retriever;
    private final CivilCode code;

    public LegalAnalysisService(GigaChatClient gigaChat, AnalysisResponseParser parser, DocumentValidator validator,
                                DocumentTextExtractor extractor, CivilCodeRetriever retriever, CivilCode code,
                                @Value("classpath:prompts/contract-analysis-prompt.txt") Resource promptResource) {
        this.extractor = extractor;
        this.retriever = retriever;
        this.code = code;
        this.gigaChat = gigaChat;
        this.parser = parser;
        this.validator = validator;
        try (var stream = promptResource.getInputStream()) {
            this.prompt = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Не удалось загрузить промт анализа договора.", e);
        }
    }

    public AnalysisResponse analyze(MultipartFile file) {
        validator.validate(file.getOriginalFilename(), file.getSize());
        LegalContext context = LegalContext.EMPTY;
        try {
            String text = extractor.extract(file);
            context = LegalContext.search(text, retriever, code);
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger(getClass()).warn("Поиск по ГК РФ пропущен: {}", e.getClass().getSimpleName());
        }
        return parser.parse(file, gigaChat.analyzeContract(file, context.augment(prompt)), context);
    }
}
