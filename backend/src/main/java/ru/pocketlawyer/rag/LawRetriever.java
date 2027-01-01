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
        var laws = LawHints.score(contract, view, scores);
        String searchText = searchExcerpt(contract);
        scoreLocal(view, laws, searchText, scores);
        scoreIndex(view, laws, searchText, scores);
        return select(view, scores);
    }

    private static String searchExcerpt(String contract) {
        String subject = contract.substring(0, Math.min(contract.length(), 120));
        var issues = new LinkedHashMap<String,String>();
        for (var lines = SENTENCE.splitAsStream(contract).iterator(); lines.hasNext() && issues.size() < 4;) {
            String line = lines.next().strip();
            var match = ISSUE.matcher(line);
            if (line.length() < 12 || !match.find()) continue;
            int start = Math.max(0, match.start() - 70);
            issues.putIfAbsent(match.group(), line.substring(start, Math.min(line.length(), start+150)));
        }
        return issues.isEmpty() ? contract.substring(0, Math.min(600,contract.length()))
                : subject + "\n" + String.join("\n", issues.values());
    }

    private void scoreLocal(LawLibrary.View view, Set<Statute> laws, String searchText, Map<String,Double> scores) {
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
    }

    private void scoreIndex(LawLibrary.View view, Set<Statute> laws, String searchText, Map<String,Double> scores) {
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
    }

    private List<Document> select(LawLibrary.View view, Map<String,Double> scores) {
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

    private static void merge(Map<String,Double> scores, List<String> ids, double weight) {
        for (int i=0; i<ids.size(); i++) scores.merge(ids.get(i), weight * 5/(5+i), Double::sum);
    }
}
