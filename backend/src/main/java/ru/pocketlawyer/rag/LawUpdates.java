package ru.pocketlawyer.rag;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.net.ssl.HttpsURLConnection;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@RestController
@EnableScheduling
public class LawUpdates {
    private static final Logger log = LoggerFactory.getLogger(LawUpdates.class);
    private static final int LIMIT = 12 * 1024 * 1024;
    private final LawLibrary code;
    private final Optional<LawIndex> index;
    private final ObjectMapper json;
    private final Path directory;
    private final boolean enabled;
    private record Check(String state, Instant lastSuccess, Instant nextCheck) {}
    private final Map<Statute, Check> checks = new ConcurrentHashMap<>();

    public LawUpdates(LawLibrary code, Optional<LawIndex> index, ObjectMapper json,
                            @Value("${rag.updates.directory}") String directory,
                            @Value("${rag.updates.enabled}") boolean enabled) {
        this.code = code;
        this.index = index;
        this.json = json;
        this.enabled = enabled;
        this.directory = Path.of(directory);
        for (var law : Statute.values()) {
            checks.put(law, new Check(enabled ? "pending" : "disabled", null, null));
            Path cache = cache(law);
            if (!Files.exists(cache)) continue;
            try {
                if (Files.size(cache) > LIMIT) throw new IOException("Слишком большой файл");
                var book = json.readValue(cache.toFile(), CodeBook.class);
                if (book.law() != law) throw new IOException("Другой документ");
                book.validate(null, LocalDate.now(CodeBook.MOSCOW));
                if (!book.asOf().isBefore(code.view().books().get(law).asOf())) code.publish(code.replacing(book));
            } catch (Exception e) {
                log.warn("Ошибка чтения копии {}, используем встроенную: {}", law, e.toString());
            }
        }
    }

    private Path cache(Statute law) {
        return directory.resolve(law.key + ".json");
    }

    private byte[] download(Statute law) throws IOException {
        var connection = (HttpsURLConnection) law.download.toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(30000);
        connection.setRequestProperty("User-Agent", "PocketLawyer/1.0 (Civil Code update)");
        long start = System.nanoTime();
        try {
            if (connection.getResponseCode() != 200)
                throw new IOException("HTTP " + connection.getResponseCode());
            if (connection.getContentLengthLong() > LIMIT) throw new IOException("Превышен размер файла");
            try (var input = connection.getInputStream()) {
                var out = new ByteArrayOutputStream();
                byte[] buffer = new byte[16384];
                for (int n; (n = input.read(buffer)) != -1;) {
                    if (out.size()+n > LIMIT || System.nanoTime()-start > TimeUnit.SECONDS.toNanos(90))
                        throw new IOException("Превышен лимит загрузки");
                    out.write(buffer,0,n);
                }
                return out.toByteArray();
            }
        } finally {
            connection.disconnect();
        }
    }

    // One writer. A failed parse, validation or atomic rename leaves the running view untouched.
    boolean install(CodeBook candidate, LocalDate today) throws IOException {
        var law = candidate.law();
        Path cache = cache(law);
        var old = code.view().books().get(law);
        candidate.validate(old, today);
        boolean unchanged = candidate.asOf().equals(old.asOf()) && candidate.articles().equals(old.articles());
        if (unchanged && Files.isRegularFile(cache) && checks.get(law).lastSuccess() != null) return false;
        var view = unchanged ? code.view() : code.replacing(candidate);
        Files.createDirectories(cache.getParent());
        var temp = Files.createTempFile(cache.getParent(), law.key + "-", ".tmp");
        try {
            json.writer().without(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                    .writeValue(temp.toFile(), view.books().get(law));
            if (Files.size(temp)>LIMIT) throw new IOException("Превышен размер снимка");
            Files.move(temp, cache, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
        code.publish(view);
        return !unchanged;
    }

    @Scheduled(initialDelay = 10000, fixedDelay = 60000)
    public void check() {
        if (!enabled) return;
        for (var law : Statute.values()) {
            var previous = checks.get(law);
            if (previous.nextCheck() != null && Instant.now().isBefore(previous.nextCheck())) continue;
            checks.put(law, new Check("checking", previous.lastSuccess(), null));
            try {
                var bytes = download(law);
                var today = LocalDate.now(CodeBook.MOSCOW);
                var book = CodeBook.parse(law, bytes, today);
                boolean changed = install(book, today);
                var now = ZonedDateTime.now(CodeBook.MOSCOW);
                var daily = now.toLocalDate().atTime(5,15).atZone(CodeBook.MOSCOW);
                var next = (now.isBefore(daily) ? daily : daily.plusDays(1)).toInstant();
                checks.put(law, new Check("ok", now.toInstant(), next));
                log.info("Проверка {} завершена, дата файла {}, обновлён: {}", law, book.asOf(), changed);
            } catch (Exception e) {
                checks.put(law, new Check("retry", previous.lastSuccess(), Instant.now().plus(Duration.ofHours(1))));
                log.warn("Не удалось обновить {}. Повтор через час: {}", law, e.toString());
            }
        }
    }

    record BookStatus(String title, LocalDate asOf, LocalDate retrievedOn, Map<Integer, Long> headingsByPart,
                      long articles, long fragments, String updateState, Instant lastSuccess, Instant nextCheck) {}
    record Status(Map<Statute, BookStatus> laws, long articles, int fragments,
                  boolean vectorSearchEnabled, int vectors, String updateState) {}

    @GetMapping("/api/law/status")
    public Status status() {
        var view = code.view();
        var result = new EnumMap<Statute, BookStatus>(Statute.class);
        var counts = view.sources().values().stream().collect(Collectors.groupingBy(LawLibrary.Source::law, Collectors.counting()));
        for (var book : view.books().values()) {
            var law = book.law();
            var parts = book.articles().stream().collect(Collectors.groupingBy(CodeBook.Article::part, Collectors.counting()));
            var check = checks.get(law);
            result.put(law, new BookStatus(law.title, book.asOf(), book.retrievedOn(), parts,
                    book.articles().stream().filter(a -> !a.excluded()).count(), counts.get(law),
                    check.state(), check.lastSuccess(), check.nextCheck()));
        }
        int vectors = index.map(LawIndex::progress).filter(p -> p.revision().equals(view.revision()))
                .map(LawIndex.Progress::vectors).orElse(0);
        String state = result.values().stream().map(BookStatus::updateState)
                .min(Comparator.comparingInt(List.of("retry","checking","pending","disabled","ok")::indexOf)).orElseThrow();
        return new Status(result, result.values().stream().mapToLong(BookStatus::articles).sum(),
                view.sources().size(), index.isPresent(), vectors, state);
    }
}
