package ru.pocketlawyer.service;

import ru.pocketlawyer.api.AnalysisResponse.Finding;
import ru.pocketlawyer.api.AnalysisResponse.Evidence;
import java.util.*;
import java.util.regex.Pattern;

final class RiskGroups {
    private static final Pattern SPACE = Pattern.compile("[\\s\\p{Z}]+");
    private final List<Group> groups = new ArrayList<>();

    void add(Finding finding, String anchor, int start) {
        var item = new Item(finding, key(anchor).replaceFirst("[.,!?…:;]+$", ""), topic(finding.title()), start);
        for (Group group : groups) {
            if (same(group.main, item)) {
                group.add(item);
                return;
            }
        }
        groups.add(new Group(item));
    }

    List<Finding> ordered() {
        return groups.stream()
                .sorted(Comparator.comparingInt((Group g) -> rank(g.main.finding)).reversed()
                        .thenComparingInt(g -> g.main.start))
                .map(Group::result).toList();
    }

    private static String key(String text) {
        return SPACE.matcher(text).replaceAll(" ").strip().toLowerCase(Locale.ROOT).replace('ё','е');
    }

    private static String topic(String title) {
        String t = key(title);
        if (t.contains("замечани") && (t.contains("критери") || t.contains("признак"))
                && (t.contains("нет") || t.contains("отсутствия замечаний"))) return "критерии отсутствия замечаний";
        if (t.contains("согласованн") && t.contains("заявк") && (t.contains("неопредел") || t.contains("согласования"))) return "порядок согласования заявки";
        if ((t.contains("разнородн") || t.contains("различ") || t.contains("разрыв") || t.contains("несопоставим"))
                && t.contains("срок") && (t.contains("площадк") || t.contains("между раздел"))) return "расхождение сроков по площадкам";
        if (t.contains("замечани") && t.contains("фиксаци") && t.contains("порядк")) return "фиксация замечаний";
        if (t.contains("срок") && (t.contains("приемк") || t.contains("проверки акта"))
                && (t.contains("неогранич") || t.contains("отсутств") || t.contains("не определ"))) return "не ограничен срок приемки";
        if (t.contains("подтверждения исполнения") || t.contains("регистрационн") && t.contains("запис") || t.contains("подтвержден") && (t.contains("передач") || t.contains("систем"))) return "регистрация передачи";
        if (t.contains("совместн") && t.contains("решени")) return "совместное решение";
        if (t.contains("сопоставим") && t.contains("данн")) return "сопоставимость данных";
        if (t.contains("электронн") && t.contains("пакет")) return "электронный пакет";
        if (t.contains("устранения замечаний") || t.contains("урегулирования замечаний")) return "устранение замечаний";
        if (t.contains("продлен") || t.contains("пролонгац"))
            return t.contains("штраф") || t.contains("неустойк") ? "продление со штрафом" : "продление";
        if ((t.contains("штраф") || t.contains("неустойк")) && !t.contains("цены") && !t.contains("зачет") && !t.contains("индексац")) return "неустойка";
        return t;
    }

    private record Item(Finding finding, String anchor, String topic, int start) {}
    private static int rank(Finding f) {
        return switch (f.severity()) { case "HIGH" -> 3; case "MEDIUM" -> 2; default -> 1; };
    }

    private static final Set<String> GENERAL = Set.of("риск", "услов", "догов", "отсут", "неопр", "поряд", "части", "пункт", "сроки");

    private static Set<String> roots(String title) {
        Set<String> roots = new HashSet<>();
        for (String word : key(title).split("[^а-я0-9]+")) {
            if (word.length() < 4) continue;
            String root = word.substring(0, Math.min(5, word.length()));
            if (word.startsWith("неустой") || word.startsWith("штраф") || word.startsWith("пеня")) root = "штраф";
            if (word.startsWith("задерж") || word.startsWith("просроч")) root = "просрочка";
            if (word.startsWith("оплат") || word.startsWith("платеж") || word.startsWith("расчет")) root = "оплата";
            if (word.startsWith("расторж") || word.startsWith("прекращ")) root = "расторжение";
            if (word.startsWith("пролонгац") || word.startsWith("продлен")) root = "продление";
            if (!GENERAL.contains(root)) roots.add(root);
        }
        return roots;
    }

    private static boolean same(Item a, Item b) {
        boolean sameText = a.anchor.equals(b.anchor);
        boolean samePassage = sameText || a.start == b.start || !a.finding.clause().isEmpty()
                && a.finding.clause().equals(b.finding.clause())
                && (a.anchor.contains(b.anchor) || b.anchor.contains(a.anchor));
        if (samePassage && key(a.finding.title()).equals(key(b.finding.title()))) return true;

        // Only specific concepts can span unrelated excerpts. A shared penalty or renewal
        // keyword alone cannot establish that the obligations have the same effect.
        String left = key(a.finding.title()), right = key(b.finding.title());
        for (String role : List.of("заказчик","исполнител","продав","покупател","работодател","работник","арендатор","арендодател")) {
            if (left.contains(role) != right.contains(role)) return false;
        }
        if (!left.replaceAll("\\D+", " ").strip().equals(right.replaceAll("\\D+", " ").strip())) return false;
        if (samePassage && a.topic.equals(b.topic)) return true;
        if (a.topic.equals(b.topic) && Set.of("критерии отсутствия замечаний","порядок согласования заявки",
                "расхождение сроков по площадкам","фиксация замечаний","не ограничен срок приемки",
                "регистрация передачи","сопоставимость данных","совместное решение","электронный пакет",
                "устранение замечаний").contains(a.topic)) return true;
        Set<String> x = roots(left), y = roots(right);
        int larger = Math.max(x.size(), y.size());
        x.retainAll(y);
        if (x.size() < 3 || x.size() < larger * .85) return false;
        if (samePassage) return true;
        // Across clauses require corroboration from both excerpts, not just similar labels.
        var common = roots(a.anchor);
        common.retainAll(roots(b.anchor));
        common.retainAll(x);
        return common.size() >= 2 && a.finding.legalBasis().equals(b.finding.legalBasis());
    }

    private static final class Group {
        private Item main;
        private final Set<Evidence> evidence = new LinkedHashSet<>();
        Group(Item first) { main = first; add(first); }

        void add(Item item) {
            Finding f = item.finding;
            evidence.add(new Evidence(f.clause(), f.quote()));
            if (rank(f) > rank(main.finding) || rank(f) == rank(main.finding)
                    && f.legalBasis().size() > main.finding.legalBasis().size()) main = item;
        }

        Finding result() {
            Finding f = main.finding;
            var related = evidence.stream().filter(e -> !e.clause().equals(f.clause())
                    || !key(e.quote()).replaceFirst("[.,!?…:;]+$", "").equals(
                            key(f.quote()).replaceFirst("[.,!?…:;]+$", ""))).toList();
            return new Finding(f.title(), f.severity(), f.description(), f.recommendation(), f.clause(),
                    f.quote(), f.explanation(), f.suggestedRevision(), f.legalBasis(), related);
        }
    }
}
