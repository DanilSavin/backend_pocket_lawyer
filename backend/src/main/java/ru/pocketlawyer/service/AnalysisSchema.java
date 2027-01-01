package ru.pocketlawyer.service;

import java.util.*;

final class AnalysisSchema {
    private AnalysisSchema() {}

    static Map<String, Object> responseFormat() {
        var string = Map.of("type", "string");
        var strings = Map.of("type", "array", "items", string);
        var risk = Map.of("type", "string", "enum", List.of("LOW", "MEDIUM", "HIGH"));
        var finding = new LinkedHashMap<String,Object>();
        finding.put("title", string);
        finding.put("severity", risk);
        finding.put("clause", string);
        finding.put("quote", string);
        finding.put("lawIds", strings);
        for (String name : List.of("description", "recommendation", "explanation", "suggestedRevision"))
            finding.put(name, string);
        var report = new LinkedHashMap<String,Object>();
        report.put("summary", string);
        report.put("riskLevel", risk);
        report.put("strengths", strings);
        report.put("weaknesses", Map.of("type", "array", "items", requiredObject(finding)));
        return Map.of("type", "json_schema", "schema", requiredObject(report), "strict", true);
    }

    private static Map<String,Object> requiredObject(Map<String,Object> fields) {
        return Map.of("type","object", "properties",fields, "required",List.copyOf(fields.keySet()),
                "additionalProperties",false);
    }

}
