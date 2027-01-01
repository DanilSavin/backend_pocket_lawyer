package ru.pocketlawyer.service;

import ru.pocketlawyer.api.AnalysisResponse;
import ru.pocketlawyer.api.AnalysisResponse.Finding;
import ru.pocketlawyer.rag.LawLibrary;

import java.util.List;

final class ReportReview {
    private final QuoteIndex quotes;
    private final FindingLaws laws;

    ReportReview(String text, LawLibrary library) {
        quotes = new QuoteIndex(text);
        laws = new FindingLaws(text, library);
    }

    AnalysisResponse apply(AnalysisResponse report) {
        var groups = new RiskGroups();
        int missing = 0;
        for (Finding finding : report.findings()) {
            var hit = quotes.match(finding);
            if (hit == null) {
                missing++;
                continue;
            }
            // Classify the original excerpt, not the longer context added for navigation.
            var verified = new Finding(finding.title(), finding.severity(), finding.description(),
                    finding.recommendation(), hit.clause(), hit.quote(), finding.explanation(),
                    finding.suggestedRevision(), laws.resolve(finding));
            groups.add(verified, finding.quote(), hit.start());
        }
        var findings = groups.ordered();
        return new AnalysisResponse(report.fileName(), report.fileSizeBytes(), report.summary(),
                report.strengths().stream().distinct().toList(), report.riskLevel(), findings,
                disclaimer(report, findings, missing));
    }

    private String disclaimer(AnalysisResponse report, List<Finding> findings, int missing) {
        int merged = report.findings().size() - missing - findings.size();
        String note = report.disclaimer()
                .replace("Нормы для сверки не подобраны. ", "")
                .replace("Подобраны нормы для сверки. Применимость норм и редакций требует проверки. ", "");
        if (merged > 0) note += " Объединено повторных замечаний — " + merged + ".";
        if (findings.stream().anyMatch(f -> !f.legalBasis().isEmpty()))
            note += " Проверьте, применимы ли указанные нормы и редакции к вашей сделке.";
        else if (!findings.isEmpty()) note += " Подходящие нормы для сверки не найдены.";
        if (missing > 0) note += " Без подтверждённой цитаты исключено замечаний — " + missing
                + ". Проверьте полноту условий вручную.";
        return note;
    }
}
