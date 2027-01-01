package ru.pocketlawyer.service;

import ru.pocketlawyer.api.AnalysisResponse.Finding;
import ru.pocketlawyer.rag.LawLibrary;
import ru.pocketlawyer.rag.LawLibrary.Source;
import ru.pocketlawyer.rag.Statute;

import java.util.*;

import static ru.pocketlawyer.rag.Statute.*;
import static ru.pocketlawyer.service.LawTopics.*;

final class FindingLaws {
    private final Map<String, List<Source>> articles = new HashMap<>();
    private final Map<String, Source> current = new HashMap<>();
    private final boolean labor, housing, services, consumer, sale, concession, business;

    FindingLaws(String text, LawLibrary library) {
        String intro = text.substring(0, Math.min(3000, text.length())).toLowerCase(Locale.ROOT);
        labor = intro.contains("трудовой договор") || intro.contains("работодатель") && intro.contains("работник");
        housing = intro.contains("квартир") || intro.contains("жилого помещения") || intro.contains("наймодател");
        services = intro.contains("оказания услуг") || intro.contains("оказание услуг") || intro.contains("оказать услуги");
        business = intro.contains("коммерческими организациями") || intro.contains("для предпринимательской деятельности");
        consumer = !business && (intro.contains("потребител") || intro.contains("для личн") || intro.contains("для бытовых"));
        sale = intro.contains("купли-продажи") || intro.contains("продавец") && intro.contains("покупател");
        concession = intro.contains("коммерческой концессии");
        for (var s : library.all()) {
            current.put(s.id(),s);
            articles.computeIfAbsent(s.law()+":"+s.article(), k -> new ArrayList<>()).add(s);
        }
    }

    private void add(Set<Source> refs, Statute law, String article, String point) {
        for (Source s : articles.getOrDefault(law+":"+article, List.of())) {
            if (point.equals(s.point())) {
                refs.add(s);
                return;
            }
        }
    }

    private Set<Source> candidates(String q) {
        var refs = new LinkedHashSet<Source>();

        if (labor) {
            if (q.contains("испытан") || q.contains("испытательн")) add(refs,TK,"70","");
            if (q.contains("зарплат") || q.contains("заработн")) add(refs,TK,"136","");
            if (q.contains("ежегодн") && q.contains("отпуск")) add(refs,TK,"115","");
            if (q.contains("рабочего времени")) add(refs,TK,"91","");
        } else {
            if (services && q.contains("отказаться") && q.contains("заказчик")) add(refs,GK,"782","1");
            if (services && !q.contains("исключительн") && (q.contains("оплат") || q.contains("оплач") || q.contains("заплат"))) add(refs,GK,"781","1");
            if (consumer && services && q.contains("отказаться")) add(refs,ZPP,"32","");
            if (sale && q.contains("недостат")) {
                if (consumer) add(refs,ZPP,"18","1");
                add(refs,GK,"475","1");
            }
            if (sale && q.contains("предварительн") && q.contains("оплат")) add(refs,GK,"487","1");
            if (housing && q.contains("коммунальн") && (q.contains("плат") || q.contains("оплач"))) {
                add(refs,ZHK,"153","1");
                add(refs,ZHK,"155","1");
            }
            if (housing && q.contains("плат") && q.contains("найм")) add(refs,GK,"682","1");
            if (q.contains("штраф") || q.contains("неустойк") || q.contains("пени за")) {
                add(refs,GK,"330","1");
                add(refs,GK,"333","1");
            }
            if (q.contains("исключительн") && q.contains("прав") &&
                    (q.contains("переход") || q.contains("отчужд") || q.contains("переда"))) {
                add(refs,GK,"1234","1");
                if (q.contains("оплат") || q.contains("вознагражден")) add(refs,GK,"1234","3");
            }
            if (q.contains("убытк")) {
                add(refs,GK,"393","1");
                if (q.contains("упущенн")) add(refs,GK,"15","2");
                if (q.contains("действиями заказчика") || q.contains("вине кредитора")) add(refs,GK,"404","1");
            }
            if (q.contains("односторонн") && (q.contains("измен") || q.contains("увелич") || q.contains("отказ"))) {
                add(refs,GK,"310","1");
                if (business) add(refs,GK,"310","2");
            }
            if (q.contains("уведом") || q.contains("извещен")) add(refs,GK,"165.1","1");
            if (q.contains("срок") && (q.contains("не ограничен") || q.contains("не определен"))) add(refs,GK,"314","2");
        }
        return refs;
    }

    List<Source> resolve(Finding finding) {
        String q = normalize(finding.quote());
        // Treat retrieved IDs as candidates, never as proof of relevance. For a known
        // rule require the quoted trigger, and for every source check the issue itself.
        String issue = normalize(finding.title());
        if (issue.isBlank() || issue.equals("условие требует проверки")) issue = q;
        var accepted = new LinkedHashSet<Source>();
        for (Source ref : candidates(q)) {
            if (supports(ref, issue)) accepted.add(ref);
        }
        if (finding.legalBasis() != null) {
            for (var requested : finding.legalBasis()) {
                if (requested == null || !requested.equals(current.get(requested.id()))) continue;
                if (rule(requested) != null || !allowed(requested)) continue;
                Set<String> terms = roots(requested.title());
                terms.retainAll(roots(requested.text()));
                terms.retainAll(roots(q));
                terms.retainAll(roots(issue));
                if (terms.size() >= 2) accepted.add(requested);
            }
        }
        return accepted.stream().limit(3).toList();
    }

    private boolean allowed(Source s) {
        return switch (s.law()) {
            case GK -> !labor && (!s.article().equals("1037") || concession);
            case ZPP -> consumer && !labor;
            case TK -> labor;
            case ZHK -> housing && !labor;
        };
    }

    private boolean supports(Source s, String issue) {
        String pattern = rule(s);
        return allowed(s) && pattern != null && issue.matches(".*(" + pattern + ").*");
    }
}
