package ru.pocketlawyer.rag;

import java.util.*;
import java.util.regex.Pattern;

/** Search hints only. Final article relevance is checked per finding. */
final class LawHints {
    private LawHints() {}
    private static final Pattern REFERENCE = Pattern.compile(
            "(?:(?:пункт[аеу]?|п\\.|ч\\.|част[ьи])\\s*(\\d+(?:[.-]\\d+)*)\\s+)?" +
            "(?:стать[яеию]|ст\\.)\\s*(\\d{1,4}(?:[.-]\\d+)*)\\s*" +
            "(?:(гк\\s*(?:рф)?|гражданского кодекса)|(тк\\s*(?:рф)?|трудового кодекса)|" +
            "(жк\\s*(?:рф)?|жилищного кодекса)|(?:зозпп|зпп|(?:закона?\\s*(?:рф)?\\s*[«\"]?)?" +
            "о защите прав потребителей|(?:закона?\\s*(?:рф)?\\s*)?№?\\s*2300-[1i]))(?![а-я])");

    static Set<Statute> score(String contract, LawLibrary.View view, Map<String,Double> scores) {
        var laws = EnumSet.noneOf(Statute.class);
        var references = REFERENCE.matcher(contract);
        while (references.find()) {
            var law = references.group(3) != null ? Statute.GK : references.group(4) != null ? Statute.TK :
                    references.group(5) != null ? Statute.ZHK : Statute.ZPP;
            laws.add(law);
            String article = references.group(2);
            String point = references.group(1);
            if (point == null || law == Statute.TK) {
                boost(view, scores, law, article, 100);
            } else {
                for (var s : view.article(law, article))
                    if (point.equals(s.point())) scores.merge(s.id(), 120.0, Math::max);
            }
        }
        boolean labor = contract.contains("трудовой договор") || contract.contains("трудового договора") ||
                contract.contains("трудовых отношени") || contract.contains("работодател") || contract.contains("зарплат") ||
                contract.contains("заработн") || contract.contains("увольнен") || contract.contains("испытательный срок");
        boolean housing = contract.contains("квартир") || contract.contains("жилого помещени") ||
                contract.contains("жилое помещени") || contract.contains("наймодател") ||
                contract.contains("коммунальн") || contract.contains("социального найма") ||
                contract.contains("жилищн") || contract.contains("капитальный ремонт общего имущества") ||
                contract.contains("взнос") && contract.contains("капитальн");
        boolean consumer = contract.contains("потребител") || contract.contains("для личн") ||
                contract.contains("розничн") || contract.contains("интернет-магазин") || contract.contains("зозпп") ||
                contract.contains("для бытовых") || contract.contains("дистанционн") && contract.contains("товар");
        if (labor) laws.add(Statute.TK);
        if (housing) laws.add(Statute.ZHK);
        if (consumer) laws.add(Statute.ZPP);
        if (laws.isEmpty() || housing || consumer || contract.contains("гражданско-правов") ||
                contract.contains("договор оказания услуг") || contract.contains("договор подряда"))
            laws.add(Statute.GK);

        // These are retrieval hints. Applicability still depends on the text and the parties.
        boolean services = contract.contains("услуг") && (!housing || contract.contains("оказания услуг"));
        boolean sale = contract.contains("продавец") || contract.contains("покупател");
        boolean works = contract.contains("подряд");
        boolean refusal = contract.contains("отказ") || contract.contains("расторж") || contract.contains("прекрат");
        if (laws.contains(Statute.TK)) {
            if (contract.contains("испытан") || contract.contains("испытател")) boost(view,scores,Statute.TK,"70",50);
            if (contract.contains("зарплат") || contract.contains("заработн")) boost(view,scores,Statute.TK,"136",45);
            if (contract.contains("отпуск")) boost(view,scores,Statute.TK,"115",40);
            if (contract.contains("рабочего времени")) boost(view,scores,Statute.TK,"91",40);
            if (contract.contains("трудовой договор")) boost(view,scores,Statute.TK,"57",25);
        }
        if (laws.contains(Statute.ZHK)) {
            if (contract.contains("коммунальн")) {
                boost(view,scores,Statute.ZHK,"153",45);
                boost(view,scores,Statute.ZHK,"155",42);
            }
            if (contract.contains("социального найма")) boost(view,scores,Statute.ZHK,refusal ? "83" : "60",45);
            if (contract.contains("управления многоквартирным")) boost(view,scores,Statute.ZHK,"162",46);
            if (contract.contains("капитальн") && contract.contains("взнос")) boost(view,scores,Statute.ZHK,"169",45);
        }
        if (laws.contains(Statute.ZPP)) {
            if (contract.contains("недостат")) boost(view,scores,Statute.ZPP,services || works ? "29" : "18",49);
            if (refusal && (services || works)) boost(view,scores,Statute.ZPP,"32",50);
            if (contract.contains("навяз") || contract.contains("ущемля") || contract.contains("дополнительн"))
                boost(view,scores,Statute.ZPP,"16",48);
            if (contract.contains("дистанционн")) boost(view,scores,Statute.ZPP,"26.1",45);
        }
        if (laws.contains(Statute.GK)) {
            if (services && refusal) boost(view,scores,Statute.GK,"782",45);
            if (services && (contract.contains("оплат") || contract.contains("расчет"))) boost(view,scores,Statute.GK,"781",40);
            if (contract.contains("неустой") || contract.contains("штраф") || contract.contains("пени")) {
                boost(view,scores,Statute.GK,"330",35);
                boost(view,scores,Statute.GK,"333",32);
            }
            if (housing && (contract.contains("высел") || refusal)) boost(view,scores,Statute.GK,"687",45);
            if (housing && contract.contains("плат")) boost(view,scores,Statute.GK,"682",32);
            if (contract.contains("обеспечительн") || (housing && contract.contains("залог"))) boost(view,scores,Statute.GK,"381.1",42);
            if (works && refusal) boost(view,scores,Statute.GK,"717",40);
            if (sale && contract.contains("недостат")) boost(view,scores,Statute.GK,"475",40);
            if (sale && contract.contains("предварительн")) boost(view,scores,Statute.GK,"487",38);
        }

        return laws;
    }

    private static void boost(LawLibrary.View view, Map<String,Double> scores, Statute law, String number, int weight) {
        int position = 0;
        for (var s : view.article(law, number))
            scores.merge(s.id(), weight / (1 + 0.4*position++), Math::max);
    }

}
