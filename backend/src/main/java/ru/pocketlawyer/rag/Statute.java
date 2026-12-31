package ru.pocketlawyer.rag;

import java.net.URI;
import java.util.List;
import java.util.Locale;

public enum Statute {
    GK("ГК РФ", "Гражданский кодекс РФ", "10164072", "grajdansky_kodeks_rf", 1_600_000,
            new Part(1,453,594), new Part(454,1109,685), new Part(1110,1224,123), new Part(1225,1551,334)),
    TK("ТК РФ", "Трудовой кодекс РФ", "12125268", "trudovoy_kodeks_rf", 720_000,
            new Part(1,22,26), new Part(23,55,35), new Part(56,250,229), new Part(251,351,175),
            new Part(352,419,70), new Part(420,424,5)),
    ZHK("ЖК РФ", "Жилищный кодекс РФ", "12138291", "zhilischny_kodeks_rf", 590_000,
            new Part(1,202,243)),
    ZPP("Закона РФ «О защите прав потребителей»", "Закон РФ \"О защите прав потребителей\"",
            "10106035", "potrebitel_rf", 110_000, new Part(1,46,55));

    record Part(int first, int last, int minimum) {}
    final String nameRu, title, documentId, key;
    final URI download;
    final int minimumLength;
    final List<Part> parts;

    Statute(String nameRu, String title, String documentId, String file, int minimumLength, Part... parts) {
        this.nameRu = nameRu;
        this.title = title;
        this.documentId = documentId;
        this.minimumLength = minimumLength;
        this.parts = List.of(parts);
        this.key = name().toLowerCase(Locale.ROOT);
        this.download = URI.create("https://www.garant.ru/download/?/files/9/2/343529/garant_" + file + ".fb2");
    }

    String articleUrl(String number) {
        if (this != ZPP) return "https://pravo.ppt.ru/kodeks/" + key + "/st-" + number;
        String root = "https://legalacts.ru/doc/ZZPP/";
        if (number.isEmpty()) return root;
        int n = Integer.parseInt(number.split("[.-]")[0]);
        String chapter = n < 18 ? "i" : n < 27 ? "ii" : n < 40 ? "iii" : "iv";
        return root + "glava-" + chapter + "/statja-" + number + "/";
    }
}
