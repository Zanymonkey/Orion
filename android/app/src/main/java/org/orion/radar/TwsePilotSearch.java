package org.orion.radar;

import java.util.Locale;

/** Explicit, offline search restricted to individually verified TWSE listings. */
final class TwsePilotSearch {
    private TwsePilotSearch() {}

    static String key(String query) {
        if (query == null || query.length() > 100) return "";
        return switch (query.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", " ")) {
            case "TSMC", "TAIWAN SEMICONDUCTOR MANUFACTURING", "TAIWAN SEMICONDUCTOR MANUFACTURING COMPANY", "2330", "XTAI:2330" -> "XTAI:2330";
            case "HON HAI", "HON HAI PRECISION INDUSTRY", "2317", "XTAI:2317" -> "XTAI:2317";
            case "MEDIATEK", "MEDIATEK INC", "MEDIATEK INC.", "2454", "XTAI:2454" -> "XTAI:2454";
            default -> "";
        };
    }
}
