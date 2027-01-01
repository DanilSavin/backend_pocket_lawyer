package ru.pocketlawyer.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import ru.pocketlawyer.api.AnalysisResponse;
import ru.pocketlawyer.api.AnalysisResponse.Finding;
import ru.pocketlawyer.rag.LawLibrary;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ReportReviewTest {
    private static final ObjectMapper json = new ObjectMapper().findAndRegisterModules();
    private static LawLibrary library;
    @BeforeAll static void load() throws Exception { library=new LawLibrary(json); }
    private Finding finding(String title,String quote,String clause) {
        return new Finding(title,"MEDIUM","","",clause,quote,"","",List.of());
    }
    private AnalysisResponse review(String text, Finding... findings) {
        return new ReportReview(text,library).apply(new AnalysisResponse("test",100,"",List.of(),"HIGH",List.of(findings),""));
    }

    @Test void exactEvidenceAndSeparateRisks() {
        String q="При просрочке начисляется штраф и договор автоматически продлевается.";
        String original="Договор оказания услуг\n3.2. "+q.replace("штраф и","штраф\n  и");
        var result=review(original,finding("Штраф",q,"7.8"),finding("Автопродление",q,"3.2"),
                finding("Размер штрафа",q,"3.2"),finding("Иное","При просрочке ... продлевается.","3.2"));
        assertEquals(2,result.findings().size());
        for(var f:result.findings()) {
            assertTrue(original.contains(f.quote()));
            assertEquals("3.2",f.clause());
        }
        assertEquals("330",result.findings().get(0).legalBasis().get(0).article());
    }

    @Test void duplicateTextGetsTheCorrectNumber() {
        String q="Срок проверки акта не ограничен.";
        var f=review("Договор оказания услуг\n1.2. "+q+"\n3.4. "+q,finding("Приёмка",q,"3.4")).findings().get(0);
        assertEquals("3.4. "+q,f.quote());
        assertEquals("314",f.legalBasis().get(0).article());
    }

    @Test void distinguishesContractTypes() {
        String q="Испытательный срок составляет семь месяцев.";
        assertEquals("70",review("Трудовой договор\n"+q,finding("Испытание",q,"")).findings().get(0).legalBasis().get(0).article());
        assertTrue(review("Договор оказания услуг\n"+q,finding("Испытание",q,"")).findings().get(0).legalBasis().isEmpty());
    }

    @Test void groupsParaphrasesAcrossSectionsAndKeepsEvidence() {
        String first = "При отсутствии замечаний составляется акт.";
        String next = "Если замечаний нет, делается отметка в журнале.";
        var result = review("5.11. "+first+"\n6.15. "+next,
                finding("Неопределённость критериев «замечаний нет» и приёмки",first,"5.11"),
                finding("Отсутствие критериев «замечаний нет»",next,"6.15"));
        assertEquals(1,result.findings().size());
        assertEquals(List.of(new AnalysisResponse.Evidence("6.15",next)),result.findings().get(0).related());
    }

    @Test void generalizesAcrossDifferentWordingsButDistinguishesParties() {
        String a = "За просрочку оплаты начисляется штраф.";
        String b = "За задержку платежа предусмотрена неустойка.";
        var result = review("1.2. "+a+"\n4.2. "+b,
                finding("Штраф за просрочку оплаты",a,"1.2"),
                finding("Неустойка за задержку платежа",b,"4.2"),
                finding("Штраф для Заказчика",a,"1.2"));
        assertEquals(2,result.findings().size());
        assertEquals("4.2",result.findings().get(0).related().get(0).clause());
    }

    @Test void checksBothIssueAndQuoteEvenForCanonicalReferences() {
        String q = "При передаче отчёта после оплаты начисляется штраф за задержку.";
        var f = new Finding("Штраф за просрочку","MEDIUM","","","1.1",q,"","",List.of(
                library.find("gk-781-1"),library.find("gk-782-1")));
        var result = review("Договор оказания услуг\n1.1. "+q,f);
        assertEquals(List.of("330","333"),result.findings().get(0).legalBasis().stream().map(s->s.article()).toList());
        assertTrue(review("Договор оказания услуг\n"+q,finding("Формат отчёта",q,"")).findings().get(0).legalBasis().isEmpty());
    }

    @Test @EnabledIfSystemProperty(named="review.fixture",matches=".+")
    void replaySavedAnalysis() throws Exception {
        Path dir=Path.of(System.getProperty("review.fixture"));
        var report=json.readValue(dir.resolve("report.json").toFile(),AnalysisResponse.class);
        String input=Files.readString(dir.resolve("contract.txt")).strip().replace("test@example.org","[ПОЧТА_1]").replace("SAMPLE-042","[СКРЫТО]");
        var result=new ReportReview(input,library).apply(report);
        assertTrue(result.findings().stream().allMatch(f -> input.contains(f.quote())));
        json.writeValue(dir.resolve("reviewed.json").toFile(),result);
        Files.write(dir.resolve("reviewed.pdf"),new ReportPdfService(library).create(result));
        if (Files.exists(dir.resolve("second-report.json"))) {
            var second=json.readValue(dir.resolve("second-report.json").toFile(),AnalysisResponse.class);
            var grouped=new ReportReview(input,library).apply(second);
            for (var f : grouped.findings()) {
                assertTrue(input.contains(f.quote()));
                for (var e : f.related()) assertTrue(input.contains(e.quote()));
            }
            json.writeValue(dir.resolve("grouped.json").toFile(),grouped);
            Files.write(dir.resolve("grouped.pdf"),new ReportPdfService(library).create(grouped));
        }
    }
}
