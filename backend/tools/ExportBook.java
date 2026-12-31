import ru.pocketlawyer.rag.CodeBook;
import ru.pocketlawyer.rag.Statute;
import com.fasterxml.jackson.databind.*;
import java.nio.file.*;
import java.time.LocalDate;

public class ExportBook {
    public static void main(String[] args) throws Exception {
        var book = CodeBook.parse(Statute.valueOf(args[0]), Files.readAllBytes(Path.of(args[1])), LocalDate.now(CodeBook.MOSCOW));
        new ObjectMapper().findAndRegisterModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .writerWithDefaultPrettyPrinter().writeValue(Path.of(args[2]).toFile(), book);
        System.out.println(book.asOf() + " articles: " + book.articles().size());
    }
}
