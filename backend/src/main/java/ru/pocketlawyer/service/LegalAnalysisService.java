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
import java.util.ArrayList;
import java.util.function.BiConsumer;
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
        return analyze(approved, (completed, total) -> {});
    }

    public AnalysisResponse analyze(DocumentReviews.Approved approved, BiConsumer<Integer, Integer> progress) {
        var parts = ContractParts.split(approved);
        var reports = new ArrayList<AnalysisResponse>();
        int prefix = Math.min(800, approved.text().length());
        if (Character.isHighSurrogate(approved.text().charAt(prefix - 1))) prefix--;
        String intro = approved.text().substring(0, prefix);
        for (var part : parts) {
            int number = reports.size() + 1;
            progress.accept(number - 1, parts.size());
            boolean multiple = parts.size() > 1;
            var context = lookup(part.text(), number == 1 ? "" : intro);
            String instructions = multiple ? prompt + """

                    Сейчас проверяешь часть %d из %d одного договора. Соседние части пересекаются.
                    Оцени только приведённый текст. Не считай отсутствие условий в этом фрагменте
                    доказательством их отсутствия в договоре. Сохраняй исходную нумерацию пунктов.
                    В summary кратко перечисли предмет, обязательства, суммы, сроки и важные связи
                    с другими пунктами этой части, чтобы затем сопоставить разделы договора.
                    """.formatted(number, parts.size()) : prompt;
            String promptForPart = context.augment(instructions);
            reports.add(checkedReport(part.text(), context, multiple,
                    () -> gigaChat.analyzeContract(part, promptForPart)));
        }
        var review = new ReportReview(approved.text(), code);
        if (parts.size() == 1) return review.apply(reports.get(0));
        progress.accept(parts.size(), parts.size());
        String notes = ContractParts.notes(reports);
        var summary = checkedReport("", LegalContext.EMPTY, true, () -> gigaChat.summarizeParts(notes));
        return review.apply(ContractParts.merge(approved, reports, summary));
    }

    private AnalysisResponse checkedReport(String text, LegalContext context, boolean multiple,
                                           java.util.function.Supplier<String> generate) {
        String answer = generate.get();
        try {
            return parser.parse(text, answer, context, multiple);
        } catch (GigaChatException invalid) {
            if (!multiple) throw invalid;
            // Retry only invalid structured output, never a network, quota or moderation failure.
            LoggerFactory.getLogger(getClass()).warn("Неполный ответ модели. Один повтор текущей части.");
            return parser.parse(text, generate.get(), context, true);
        }
    }

    private LegalContext lookup(String text, String intro) {
        try {
            return LegalContext.search(text, retriever, code, intro);
        } catch (RuntimeException e) {
            LoggerFactory.getLogger(getClass()).warn("Поиск по законодательству пропущен: {}", e.getClass().getSimpleName());
            return LegalContext.EMPTY;
        }
    }
}
