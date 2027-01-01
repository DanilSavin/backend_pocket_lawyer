package ru.pocketlawyer.service;

import ru.pocketlawyer.rag.LawLibrary.Source;
import java.util.*;

final class LawTopics {
    private LawTopics() {}

    static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT).replace('ё','е');
    }

    static Set<String> roots(String s) {
        Set<String> result = new HashSet<>();
        for (String word : normalize(s).split("[^а-я]+")) {
            if (word.length() >= 5) result.add(word.substring(0,5));
        }
        result.removeAll(Set.of("стать","догов","сторо","обяза","право","услов","случа","поряд","гражд","росси","федер","насто","преду","котор","срока","сроки"));
        return result;
    }

    static String rule(Source s) {
        return switch (s.law() + ":" + s.article()) {
            case "GK:782", "ZPP:32" -> "отказ|расторж|прекращ";
            case "GK:781" -> "оплат|оплач|платеж|расчет|вознагражден";
            case "GK:475", "ZPP:18" -> "недостат|дефект|качеств";
            case "GK:487" -> "предоплат|предварительн|аванс";
            case "GK:682" -> "найм|плат";
            case "ZHK:153", "ZHK:155" -> "коммунальн|плат";
            case "GK:330", "GK:333" -> "штраф|неустойк|пени|пеня";
            case "GK:1234" -> "исключительн|разработк|отчужд|авторск";
            case "GK:393", "GK:15", "GK:404" -> "убыт|ущерб|выгод|ответствен|вин[аеу]";
            case "GK:310" -> "односторонн|без согласия";
            case "GK:165.1" -> "уведом|извещ|сообщен|продлен|пролонгац";
            case "GK:314" -> "срок|просроч|приемк|проверки акта";
            case "TK:70" -> "испытан|испытательн";
            case "TK:136" -> "зарплат|заработн|оплат|выплат";
            case "TK:115" -> "отпуск";
            case "TK:91" -> "времен|рабоч|смен";
            default -> null;
        };
    }

}
