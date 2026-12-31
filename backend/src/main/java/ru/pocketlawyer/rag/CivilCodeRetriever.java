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
public class CivilCodeRetriever implements DocumentRetriever {
    private static final Logger log = LoggerFactory.getLogger(CivilCodeRetriever.class);
    private static final Pattern REFERENCE = Pattern.compile(
            "(?:стать[яеию]|ст\\.)\\s*(\\d{1,4}(?:\\.\\d+)?)\\s*(?:гк\\s*(?:рф)?|гражданского кодекса)");
    private static final Pattern WORD = Pattern.compile("[а-я]{5,48}");
    private static final Pattern SENTENCE = Pattern.compile("[\\n;]+|(?<=[.!?])\\s+");
    private static final Set<String> STOP = Set.of("насто", "догов", "сторо", "обяза", "котор", "одной",
            "друго", "может", "услов", "случа", "право", "согла", "также", "указа", "должн");
    private static final Pattern ISSUE = Pattern.compile(
            "отказ|расторж|прекра[тщ]|неустой|штраф|пени|оплат|платеж|залог|возврат|приемк|недостат|гаранти|ответствен|убыт|ущерб|процент|высел");
    private final CivilCode code;
    private final Optional<LawIndex> index;
    private final List<Passage> passages;

    private record Passage(CivilCode.Source law, Set<String> title, Set<String> body) {}

    public CivilCodeRetriever(CivilCode code, Optional<LawIndex> index) {
        this.code = code;
        this.index = index;
        passages = code.all().stream().map(s -> new Passage(s, roots(s.title()), roots(s.text()))).toList();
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
        String contract = normalize(query.text());
        Map<String,Double> scores = new HashMap<>();
        var references = REFERENCE.matcher(contract);
        while (references.find()) boost(scores, references.group(1), 100);
        boolean housing = contract.contains("квартир") || contract.contains("жилого помещени") ||
                contract.contains("наймодател");
        boolean services = contract.contains("услуг") && (!housing || contract.contains("оказания услуг"));
        boolean sale = contract.contains("продавец") || contract.contains("покупател");
        boolean works = contract.contains("подряд");
        if (contract.contains("трудовой договор") && !services && !sale && !works && scores.isEmpty()) return List.of();

        // Topic hints complement the full-text search for common paraphrases in contracts.
        if (services) {
            if (contract.contains("отказ") || contract.contains("расторж") || contract.contains("прекрат"))
                boost(scores, "782", 45);
            if (contract.contains("оплат") || contract.contains("расчет")) boost(scores,"781",40);
        }
        if (contract.contains("неустой") || contract.contains("штраф") || contract.contains("пени")) {
            boost(scores,"330",35);
            boost(scores,"333",32);
        }
        if (housing && (contract.contains("высел") || contract.contains("расторж"))) boost(scores,"687",45);
        if (housing && contract.contains("плат")) boost(scores,"682",32);
        if (contract.contains("обеспечительн") || (housing && contract.contains("залог"))) boost(scores,"381.1",42);
        if (works && contract.contains("отказ")) boost(scores,"717",40);
        if (sale && contract.contains("недостат")) boost(scores,"475",40);
        if (sale && contract.contains("предварительн")) boost(scores,"487",38);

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
        for (Passage p : passages) {
            int title = hits(p.title(), words);
            int body = hits(p.body(), words);
            if (title >= 1 && body >= 1 || body >= 4) lexical.put(p.law().id(), title*4 + Math.min(7,body));
        }
        merge(scores, lexical.entrySet().stream().sorted(Map.Entry.<String,Integer>comparingByValue().reversed()
                .thenComparing(Map.Entry::getKey)).limit(18).map(Map.Entry::getKey).toList(), 16);
        index.ifPresent(db -> {
            try {
                String tokens = WORD.matcher(searchText).results().map(m -> m.group())
                        .filter(w -> !STOP.contains(w.substring(0,5))).distinct().limit(40).collect(Collectors.joining(" | "));
                merge(scores, db.keywords(tokens), 16);
                merge(scores, db.similar(searchText), 24);
            } catch (RuntimeException e) {
                log.warn("Используем локальный поиск ГК РФ: {}", e.getClass().getSimpleName());
            }
        });
        List<Document> result = new ArrayList<>();
        Map<String,Integer> counts = new HashMap<>();
        int budget = 10000;
        for (String id : scores.keySet().stream().sorted(Comparator.<String>comparingDouble(scores::get)
                .reversed().thenComparing(Comparator.naturalOrder())).toList()) {
            var s = code.find(id);
            if (s == null || s.text().length()>budget || counts.merge(s.article(),1,Integer::sum)>3) continue;
            result.add(s.document());
            budget -= s.text().length();
            if (result.size() == 14) break;
        }
        return result;
    }

    private static int hits(Set<String> terms, Set<String> words) {
        return (int)terms.stream().filter(words::contains).count();
    }

    private void boost(Map<String,Double> scores, String number, int weight) {
        int position = 0;
        for (var s : code.all()) {
            if (s.article().equals(number)) scores.merge(s.id(), weight / (1 + 0.4*position++), Math::max);
        }
    }

    private static void merge(Map<String,Double> scores, List<String> ids, double weight) {
        for (int i=0; i<ids.size(); i++) scores.merge(ids.get(i), weight * 5/(5+i), Double::sum);
    }
}
