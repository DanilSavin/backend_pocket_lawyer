package ru.pocketlawyer.service;

import ru.pocketlawyer.api.AnalysisResponse.Finding;
import java.util.*;
import java.util.regex.Pattern;

// One normalized index per contract. All displayed excerpts come from the approved copy.
final class QuoteIndex {
    private static final Pattern SPACE = Pattern.compile("[\\s\\p{Z}]+");
    private static final Pattern NUMBER = Pattern.compile("(?m)^[\\t ]*(\\d{1,4}(?:\\.\\d{1,4}){0,6})[.)]?(?=\\h)");
    private static final Pattern HINT = Pattern.compile("(?<![\\d.])\\d+(?:\\.\\d+)+");
    private final String original;
    private final String normalized;
    private final int[] offsets;
    private final NavigableMap<Integer,String> clauses = new TreeMap<>();


    QuoteIndex(String text) {
        original = text;

        offsets = new int[text.length()+1];
        var buffer = new StringBuilder(text.length());
        var spaces = SPACE.matcher(text);
        int start = 0;
        while (spaces.find()) {
            while (start < spaces.start()) {
                offsets[buffer.length()] = start;
                buffer.append(text.charAt(start++));
            }
            offsets[buffer.length()] = spaces.start();
            buffer.append(' ');
            start = spaces.end();
        }
        while (start < text.length()) {
            offsets[buffer.length()] = start;
            buffer.append(text.charAt(start++));
        }
        offsets[buffer.length()] = text.length();
        normalized = buffer.toString();
        var numbers = NUMBER.matcher(text);
        while (numbers.find()) clauses.put(numbers.start(1),numbers.group(1));
    }

    record Match(String quote, String clause, int start) {}

    Match match(Finding f) {
        String q = SPACE.matcher(f.quote()).replaceAll(" ").strip();
        if (q.length() < 12 || q.length() > 1200) return null;
        int pos = normalized.indexOf(q);
        if (pos < 0 && (q.startsWith("«") && q.endsWith("»") || q.startsWith("\"") && q.endsWith("\""))) {
            q = q.substring(1,q.length()-1).strip();
            pos = normalized.indexOf(q);
        }
        if (pos < 0 || q.length()<12) return null;
        boolean repeated = normalized.indexOf(q,pos+1)>=0;
        var hint = HINT.matcher(f.clause());
        String preferred = hint.find() ? hint.group() : "";
        if (repeated && !preferred.isEmpty()) {
            for (int i=pos; i>=0; i=normalized.indexOf(q,i+1)) {
                var entry = clauses.floorEntry(offsets[i]);
                if (entry!=null && preferred.equals(entry.getValue())) { pos=i; break; }
            }
        }
        int start=offsets[pos], end=offsets[pos+q.length()];
        var number = clauses.floorEntry(start);
        String clause = "";
        if (number!=null && start-number.getKey() < 1800) {
            clause = number.getValue();
            // Repeated boilerplate needs its original paragraph number to navigate unambiguously.
            if (repeated && end-number.getKey() <= 600) start=number.getKey();
        }
        return new Match(original.substring(start,end),clause,start);
    }
}
