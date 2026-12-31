package ru.pocketlawyer.rag;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.retrieval.search.DocumentRetriever;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
public class LawRetriever implements DocumentRetriever {
    private static final Logger log = LoggerFactory.getLogger(LawRetriever.class);
    private static final Pattern REFERENCE = Pattern.compile(
            "(?:(?:пункт[аеу]?|п\\.|ч\\.|част[ьи])\\s*(\\d+(?:[.-]\\d+)*)\\s+)?" +
            "(?:стать[яеию]|ст\\.)\\s*(\\d{1,4}(?:[.-]\\d+)*)\\s*" +
            "(?:(гк\\s*(?:рф)?|гражданского кодекса)|(тк\\s*(?:рф)?|трудового кодекса)|" +
            "(жк\\s*(?:рф)?|жилищного кодекса)|(?:зозпп|зпп|(?:закона?\\s*(?:рф)?\\s*[«\"]?)?" +
            "о защите прав потребителей|(?:закона?\\s*(?:рф)?\\s*)?№?\\s*2300-[1i]))(?![а-я])");
    private static final Pattern WORD = Pattern.compile("[а-я]{5,48}");
    private static final Pattern SENTENCE = Pattern.compile("[\\n;]+|(?<=[.!?])\\s+");
    private static final Set<String> STOP = Set.of("насто", "догов", "сторо", "обяза", "котор", "одной",
            "друго", "может", "услов", "случа", "право", "согла", "также", "указа", "должн");
    private static final Pattern ISSUE = Pattern.compile(
            "отказ|расторж|прекра[тщ]|неустой|штраф|пени|оплат|платеж|залог|возврат|приемк|недостат|гаранти|ответствен|убыт|ущерб|процент|высел|испытан|отпуск|увольнен|зарплат|заработн|коммунальн|потребител");
    private final LawLibrary code;
    private final Optional<LawIndex> index;
    private Lexicon lexicon;
    private record Lexicon(String revision, List<Passage> passages) {}

    private record Passage(LawLibrary.Source law, Set<String> title, Set<String> body) {}

    public LawRetriever(LawLibrary code, Optional<LawIndex> index) {
        this.code = code;
        this.index = index;
    }

    private synchronized List<Passage> passages(LawLibrary.View view) {
        if (lexicon == null || !lexicon.revision().equals(view.revision())) {
            lexicon = new Lexicon(view.revision(), view.sources().values().stream()
                    .map(s -> new Passage(s, roots(s.title()), roots(s.text()))).toList());
        }
        return lexicon.passages();
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replace('ё','е');
    }

    private static Set<String> roots(String text) {
        return WORD.matcher(normalize(text)).results().map(m -> m.group().substring(0,5))
                .filter(s -> !STOP.contains(s)).collect(Collectors.toSet());
    }

    @Override
    public List<Document> retrieve(Query query) {
        return retrieve(query, code.view());
    }

    List<Document> retrieve(Query query, LawLibrary.View view) {
        String contract = normalize(query.text());
        Map<String,Double> scores = new HashMap<>();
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

        String subject = contract.substring(0, Math.min(contract.length(), 120));
        var issues = new LinkedHashMap<String,String>();
        for (var lines = SENTENCE.splitAsStream(contract).iterator(); lines.hasNext() && issues.size() < 4;) {
            String line = lines.next().strip();
            var match = ISSUE.matcher(line);
            if (line.length() < 12 || !match.find()) continue;
            int start = Math.max(0, match.start() - 70);
            issues.putIfAbsent(match.group(), line.substring(start, Math.min(line.length(), start+150)));
        }
        String searchText = issues.isEmpty() ? contract.substring(0, Math.min(600,contract.length()))
                : subject + "\n" + String.join("\n", issues.values());
        Set<String> words = roots(searchText);
        var lexical = new HashMap<String,Integer>();
        for (Passage p : passages(view)) {
            if (!laws.contains(p.law().law())) continue;
            int title = hits(p.title(), words);
            int body = hits(p.body(), words);
            if (title >= 1 && body >= 1 || body >= 4) lexical.put(p.law().id(), title*4 + Math.min(7,body));
        }
        merge(scores, lexical.entrySet().stream().sorted(Map.Entry.<String,Integer>comparingByValue().reversed()
                .thenComparing(Map.Entry::getKey)).limit(18).map(Map.Entry::getKey).toList(), 16);
        index.ifPresent(db -> {
            try {
                String keys = laws.stream().map(law -> law.key).collect(Collectors.joining(","));
                String tokens = WORD.matcher(searchText).results().map(m -> m.group())
                        .filter(w -> !STOP.contains(w.substring(0,5))).distinct().limit(40).collect(Collectors.joining(" | "));
                merge(scores, db.keywords(view.revision(), tokens, keys), 16);
                merge(scores, db.similar(view.revision(), searchText, keys), 24);
            } catch (RuntimeException e) {
                log.warn("Используем локальный поиск по законодательству: {}", e.getClass().getSimpleName());
            }
        });
        List<Document> result = new ArrayList<>();
        Map<String,Integer> counts = new HashMap<>();
        int budget = 10000;
        for (String id : scores.keySet().stream().sorted(Comparator.<String>comparingDouble(scores::get)
                .reversed().thenComparing(Comparator.naturalOrder())).toList()) {
            var s = view.sources().get(id);
            if (s == null || s.text().length()>budget || counts.merge(s.law().key + "-" + s.article(),1,Integer::sum)>3) continue;
            result.add(s.document());
            budget -= s.text().length();
            if (result.size() == 14) break;
        }
        return result;
    }

    private static int hits(Set<String> terms, Set<String> words) {
        return (int)terms.stream().filter(words::contains).count();
    }

    private void boost(LawLibrary.View view, Map<String,Double> scores, Statute law, String number, int weight) {
        int position = 0;
        for (var s : view.article(law, number))
            scores.merge(s.id(), weight / (1 + 0.4*position++), Math::max);
    }

    private static void merge(Map<String,Double> scores, List<String> ids, double weight) {
        for (int i=0; i<ids.size(); i++) scores.merge(ids.get(i), weight * 5/(5+i), Double::sum);
    }
}
