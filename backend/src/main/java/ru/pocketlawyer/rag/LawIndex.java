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
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.*;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "rag.enabled", havingValue = "true")
public class LawIndex {
    private static final Logger log = LoggerFactory.getLogger(LawIndex.class);
    private static final String MODEL = "bge-m3";
    private final CivilCode code;
    private final JdbcTemplate db;
    private final EmbeddingModel embeddings;
    private final EmbeddingModel indexEmbeddings;
    private volatile boolean ready;
    private volatile boolean vectorsReady;

    public LawIndex(CivilCode code, @Value("${rag.jdbc-url}") String url, @Value("${rag.password}") String password,
                    @Value("${rag.ollama-url}") String ollama) {
        this.code = code;
        db = new JdbcTemplate(new DriverManagerDataSource(url, "lawyer", password.strip()));
        embeddings = model(ollama, 15000);
        // Loading BGE-M3 on a CPU-only server can take longer than a user request should wait.
        indexEmbeddings = model(ollama, 180000);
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
        if (vectorsReady) return;
        try {
            if (!ready) {
                Flyway.configure().dataSource(db.getDataSource()).load().migrate();
                db.batchUpdate("""
                        INSERT INTO gk_sections (snapshot, id, article, heading, body, edition, source_url, model)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (snapshot, id) DO UPDATE SET
                          heading=excluded.heading, body=excluded.body, edition=excluded.edition,
                          source_url=excluded.source_url, model=excluded.model, embedding=NULL
                        WHERE (gk_sections.heading,gk_sections.body,gk_sections.edition,gk_sections.source_url,gk_sections.model)
                           IS DISTINCT FROM (excluded.heading,excluded.body,excluded.edition,excluded.source_url,excluded.model)
                        """, code.all().stream().map(s -> new Object[]{s.retrievedOn(), s.id(), s.article(),
                        s.title(), s.text(), s.edition(), s.url(), MODEL}).toList());
                ready = true;
                log.info("Поиск по тексту ГК РФ готов, фрагментов: {}", code.all().size());
            }
            var missing = db.queryForList("SELECT id FROM gk_sections WHERE snapshot=? AND embedding IS NULL ORDER BY id",
                    String.class, code.retrievedOn()).stream().map(code::find).filter(Objects::nonNull).toList();
            for (int i=0; i<missing.size(); i+=4) {
                var batch = missing.subList(i, Math.min(i+4, missing.size()));
                var vectors = indexEmbeddings.embed(batch.stream().map(s -> s.document().getText()).toList());
                List<Object[]> rows = new ArrayList<>();
                for (int j=0; j<batch.size(); j++)
                    rows.add(new Object[]{Arrays.toString(vectors.get(j)), code.retrievedOn(), batch.get(j).id()});
                db.batchUpdate("UPDATE gk_sections SET embedding=?::vector WHERE snapshot=? AND id=?", rows);
            }
            vectorsReady = true;
            log.info("Векторный индекс ГК РФ готов");
        } catch (RuntimeException e) {
            log.warn("Индекс ГК РФ ещё не готов, повторим позже: {}", e.getClass().getSimpleName());
        }
    }

    List<String> keywords(String tokens) {
        if (!ready || tokens.isBlank()) return List.of();
        return db.queryForList("""
                SELECT id FROM gk_sections, to_tsquery('russian', ?) q
                WHERE snapshot=? AND search @@ q ORDER BY ts_rank(search,q) DESC, id LIMIT 18
                """, String.class, tokens, code.retrievedOn());
    }

    List<String> similar(String query) {
        if (!vectorsReady || query.isBlank()) return List.of();
        String vector = Arrays.toString(embeddings.embed(query));
        return db.queryForList("""
                SELECT id FROM gk_sections WHERE snapshot=? AND model=?
                AND embedding <=> ?::vector < 0.55 ORDER BY embedding <=> ?::vector, id LIMIT 12
                """, String.class, code.retrievedOn(), MODEL, vector, vector);
    }
}
