package ru.pocketlawyer.rag;

import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.ollama.OllamaEmbeddingModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaEmbeddingOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.*;

@Component
@ConditionalOnProperty(name = "rag.enabled", havingValue = "true")
public class LawIndex {
    private static final Logger log = LoggerFactory.getLogger(LawIndex.class);
    private static final String MODEL = "bge-m3";
    private final LawLibrary code;
    private final JdbcTemplate db;
    private final EmbeddingModel embeddings;
    private final EmbeddingModel indexEmbeddings;
    record Progress(String revision, int vectors) {}
    private volatile Progress progress = new Progress("", 0);
    private LawLibrary.View indexed;

    Progress progress() { return progress; }

    public LawIndex(LawLibrary code, @Value("${rag.jdbc-url}") String url, @Value("${rag.password}") String password,
                    @Value("${rag.ollama-url}") String ollama) {
        this.code = code;
        db = new JdbcTemplate(new DriverManagerDataSource(url, "lawyer", password.strip()));
        embeddings = model(ollama, 45000);
        // Loading BGE-M3 on a CPU-only server can take longer than a user request should wait.
        indexEmbeddings = model(ollama, 180000);
    }

    // Runs on the scheduler, independently of whether the current index needs rebuilding.
    private long nextWarmup;
    @Scheduled(initialDelay = 0, fixedDelay = 60000)
    public void warmup() {
        long now = System.currentTimeMillis();
        if (now < nextWarmup) return;
        try {
            float[] vector = indexEmbeddings.embed("Проверка условий договора");
            if (vector.length == 0) throw new IllegalStateException();
            nextWarmup = System.currentTimeMillis() + 600_000;
            log.info("Прогрев {} завершён за {} мс", MODEL, System.currentTimeMillis() - now);
        } catch (RuntimeException e) {
            log.warn("Прогрев {} отложен на минуту ({})", MODEL, e.getClass().getSimpleName());
        }
    }

    private static EmbeddingModel model(String ollama, int timeoutMs) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(timeoutMs);
        var api = OllamaApi.builder().baseUrl(ollama)
                .restClientBuilder(RestClient.builder().requestFactory(factory)).build();
        return OllamaEmbeddingModel.builder().ollamaApi(api)
                .defaultOptions(OllamaEmbeddingOptions.builder().model(MODEL).build()).build();
    }

    @Scheduled(fixedDelayString = "${rag.retry-ms:60000}")
    public void sync() {
        var view = code.view();
        var revision = view.revision();
        int total = view.sources().size();
        if (indexed == view && progress.vectors() == total) return;
        try {
            if (indexed != view) {
                Flyway.configure().dataSource(db.getDataSource()).load().migrate();
                db.batchUpdate("""
                        INSERT INTO gk_sections (revision, snapshot, id, article, heading, body, edition, source_url, model)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (revision, id) DO NOTHING
                        """, view.sources().values().stream().map(s -> new Object[]{revision, s.retrievedOn(), s.id(),
                        s.article(), s.title(), s.text(), s.edition(), s.url(), MODEL}).toList());
                for (var book : view.books().values()) {
                    String edition = "ГАРАНТ от " + CodeBook.RUSSIAN.format(book.asOf());
                    db.update("""
                            UPDATE gk_sections SET snapshot=?, edition=?, model=?,
                                embedding=CASE WHEN model=? THEN embedding ELSE NULL END
                            WHERE revision=? AND statute=? AND (snapshot<>? OR edition<>? OR model<>?)
                            """, book.retrievedOn(), edition, MODEL, MODEL, revision, book.law().key,
                            book.retrievedOn(), edition, MODEL);
                }
                db.update("""
                        UPDATE gk_sections fresh SET embedding=old.embedding FROM gk_sections old
                        WHERE fresh.revision=? AND fresh.embedding IS NULL AND old.embedding IS NOT NULL
                        AND fresh.id=old.id AND fresh.model=old.model
                        AND fresh.heading=old.heading AND fresh.body=old.body
                        """, revision);
                log.info("Поиск по тексту законодательства готов, фрагментов: {}", total);
            }
            var missing = db.queryForList("SELECT id FROM gk_sections WHERE revision=? AND embedding IS NULL ORDER BY row_number() OVER (PARTITION BY statute ORDER BY id), statute",
                    String.class, revision);
            progress = new Progress(revision, total - missing.size());
            indexed = view;
            for (int i=0; i<missing.size(); i+=4) {
                if (!code.view().revision().equals(revision) || Thread.currentThread().isInterrupted()) return;
                var batch = missing.subList(i, Math.min(i+4, missing.size()));
                var vectors = indexEmbeddings.embed(batch.stream().map(id -> view.sources().get(id).document().getText()).toList());
                List<Object[]> rows = new ArrayList<>();
                for (int j=0; j<batch.size(); j++)
                    rows.add(new Object[]{Arrays.toString(vectors.get(j)), revision, batch.get(j)});
                db.batchUpdate("UPDATE gk_sections SET embedding=?::vector WHERE revision=? AND id=?", rows);
                progress = new Progress(revision, progress.vectors()+batch.size());
            }
            log.info("Векторный индекс законодательства готов");
        } catch (RuntimeException e) {
            log.warn("Индекс законодательства ещё не готов, повторим позже: {}", e.getClass().getSimpleName());
        }
    }

    List<String> keywords(String revision, String tokens, String laws) {
        if (!progress.revision().equals(revision) || tokens.isBlank()) return List.of();
        return db.queryForList("""
                SELECT id FROM gk_sections, to_tsquery('russian', ?) q
                WHERE revision=? AND statute = ANY(string_to_array(?, ',')) AND search @@ q ORDER BY ts_rank(search,q) DESC, id LIMIT 18
                """, String.class, tokens, revision, laws);
    }

    List<String> similar(String revision, String query, String laws) {
        if (!progress.revision().equals(revision) || progress.vectors()==0 || query.isBlank()) return List.of();
        String vector = Arrays.toString(embeddings.embed(query));
        return db.queryForList("""
                SELECT id FROM gk_sections WHERE revision=? AND statute = ANY(string_to_array(?, ',')) AND model=? AND embedding IS NOT NULL
                AND embedding <=> ?::vector < 0.55 ORDER BY embedding <=> ?::vector, id LIMIT 12
                """, String.class, revision, laws, MODEL, vector, vector);
    }
}
