package ru.pocketlawyer.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import ru.pocketlawyer.api.AnalysisResponse;
import ru.pocketlawyer.rag.LawLibrary;
import ru.pocketlawyer.rag.LawRetriever;
import ru.pocketlawyer.rag.LegalContext;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Service
public class LegalAnalysisService {
    private final GigaChatClient gigaChat;
    private final AnalysisResponseParser parser;
    private final String prompt;
    private final LawRetriever retriever;
    private final LawLibrary code;

    public LegalAnalysisService(GigaChatClient gigaChat, AnalysisResponseParser parser,
                                LawRetriever retriever, LawLibrary code,
                                @Value("classpath:prompts/contract-analysis-prompt.txt") Resource promptResource) {
        this.retriever = retriever;
        this.code = code;
        this.gigaChat = gigaChat;
        this.parser = parser;
        try (var stream = promptResource.getInputStream()) {
            this.prompt = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Не удалось загрузить промт анализа договора.", e);
        }
    }

    public AnalysisResponse analyze(DocumentReviews.Approved approved) {
        String text = approved.text();
        LegalContext context = LegalContext.EMPTY;
        try {
            context = LegalContext.search(text, retriever, code);
        } catch (RuntimeException e) {
            LoggerFactory.getLogger(getClass()).warn("Поиск по законодательству пропущен: {}", e.getClass().getSimpleName());
        }
        return parser.parse(text, gigaChat.analyzeContract(approved, context.augment(prompt)), context);
    }
}
