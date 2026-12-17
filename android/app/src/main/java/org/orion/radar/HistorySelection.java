package org.orion.radar;

/** A declared registry key, never a verified market or a quotation. */
final class HistorySelection {
    private HistorySelection() {}

    static String key(String market, String ticker) {
        if (market == null || ticker == null || !market.matches("[A-Za-z0-9][A-Za-z0-9 ._-]{0,34}")
                || !ticker.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")) return "";
        return market + ":" + ticker;
    }

    static boolean accepts(String expected, String actual) {
        return expected == null || expected.isEmpty() || expected.equals(actual);
    }

    // Only the two individually verified pilot listings have a fixed unit.
    static String pilotCurrency(String key) {
        if ("XTAI:2330".equals(key) || "XTAI:2317".equals(key)) return "TWD";
        return "";
    }

    // A manually entered quote code identifies only an exact pilot listing.
    static String pilotKeyForCode(String code) {
        if (code == null) return "";
        String candidate = "XTAI:" + code.trim();
        return pilotCurrency(candidate).isEmpty() ? "" : candidate;
    }
}
