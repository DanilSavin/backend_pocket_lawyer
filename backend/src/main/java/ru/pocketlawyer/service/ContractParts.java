package ru.pocketlawyer.service;

import ru.pocketlawyer.api.AnalysisResponse;
import ru.pocketlawyer.api.AnalysisResponse.Finding;
import ru.pocketlawyer.service.DocumentReviews.Approved;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

final class ContractParts {
    private static final int MAX_CHARS = 40_000;
    private static final int OVERLAP = 1_200;

    // Leave room for the system prompt, the retrieved statutes and the response.
    static List<Approved> split(Approved document) {
        String text = document.text();
        List<Approved> result = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = start;
            int bytes = 0;
            while (end < text.length() && end - start < MAX_CHARS) {
                int cp = text.codePointAt(end);
                bytes += cp <= 0x7f ? 1 : cp <= 0x7ff ? 2 : cp <= 0xffff ? 3 : 4;
                if (bytes > 80_000 || end + Character.charCount(cp) - start > MAX_CHARS) break;
                end += Character.charCount(cp);
            }
            if (end < text.length()) {
                int floor = end - 4_000;
                String tail = text.substring(floor, end);
                int boundary = tail.lastIndexOf('\n');
                if (boundary < 0) boundary = tail.lastIndexOf(' ');
                if (boundary >= 0) end = floor + boundary + 1;
            }
            result.add(document.slice(start, end));
            if (end == text.length()) break;
            start = end - OVERLAP;
            if (Character.isLowSurrogate(text.charAt(start))) start--;
        }
        return result;
    }

    // Only compact, generated notes go into the overview request. Quotes and legal links
    // are kept on the server and come directly from the individual validated reports.
    static String notes(List<AnalysisResponse> reports) {
        StringBuilder notes = new StringBuilder();
        int budget = 32_000 / reports.size();
        for (int i = 0; i < reports.size(); i++) {
            var report = reports.get(i);
            notes.append("\nЧасть ").append(i + 1).append(" / ").append(report.riskLevel()).append('\n');
            append(notes, report.summary(), budget / 2);
            int items = report.findings().size() + report.strengths().size();
            int perItem = budget / 2 / Math.max(1, items);
            for (var f : report.findings()) append(notes, f.severity() + " " + f.clause() + " " + f.title(), perItem);
            for (String strength : report.strengths()) append(notes, "+ " + strength, perItem);
        }
        return notes.toString();
    }

    private static void append(StringBuilder out, String text, int limit) {
        if (limit < 2) return;
        int end = Math.min(limit - 1, text.length());
        if (end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) end--;
        out.append(text, 0, end).append('\n');
    }

    static AnalysisResponse merge(Approved document, List<AnalysisResponse> reports, AnalysisResponse overview) {
        var findings = new ArrayList<Finding>();
        var strengths = new LinkedHashSet<>(overview.strengths());
        List<Finding> previous = List.of();
        for (var report : reports) {
            strengths.addAll(report.strengths());
            for (var current : report.findings()) {
                // Only suppress repeated findings across adjacent overlapping parts.
                if (previous.stream().noneMatch(prior -> duplicate(prior, current))) findings.add(current);
            }
            previous = report.findings();
        }
        String disclaimer = "Договор проверен по частям (" + reports.size()
                + "). Сверьте связанные условия в разных разделах. Автоматическая проверка не заменяет консультацию юриста.";
        return new AnalysisResponse("Договор.txt", document.text().getBytes(StandardCharsets.UTF_8).length,
                overview.summary(), List.copyOf(strengths), overview.riskLevel(), findings, disclaimer);
    }

    private static boolean duplicate(Finding first, Finding second) {
        return !first.quote().isBlank() && first.clause().equalsIgnoreCase(second.clause())
                && normalize(first.quote()).equals(normalize(second.quote()))
                && normalize(first.title()).equals(normalize(second.title()))
                && first.severity().equals(second.severity()) && first.legalBasis().containsAll(second.legalBasis());
    }

    private static String normalize(String text) {
        return text.strip().replaceAll("[\\s\\p{Z}]+", " ").toLowerCase(Locale.ROOT);
    }
}
