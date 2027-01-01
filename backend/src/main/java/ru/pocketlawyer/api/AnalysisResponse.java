package ru.pocketlawyer.api;

import java.util.List;
import ru.pocketlawyer.rag.LawLibrary;

public record AnalysisResponse(
        String fileName,
        long fileSizeBytes,
        String summary,
        List<String> strengths,
        String riskLevel,
        List<Finding> findings,
        String disclaimer
) {
    public record Finding(
            String title,
            String severity,
            String description,
            String recommendation,
            String clause,
            String quote,
            String explanation,
            String suggestedRevision,
            List<LawLibrary.Source> legalBasis,
            List<Evidence> related
    ) {
        public Finding(String title, String severity, String description, String recommendation, String clause,
                       String quote, String explanation, String suggestedRevision, List<LawLibrary.Source> legalBasis) {
            this(title, severity, description, recommendation, clause, quote, explanation, suggestedRevision, legalBasis, List.of());
        }
        public Finding {
            related = related == null ? List.of() : List.copyOf(related);
        }
    }
    public record Evidence(String clause, String quote) {}
}
