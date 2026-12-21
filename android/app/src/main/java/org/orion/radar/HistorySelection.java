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

    // A declared analysis key can be wider than the existing position format.
    // Only ASCII case normalization is allowed; never guess a market alias.
    static String positionSymbol(String declared) {
        if (declared == null) return "";
        String value = declared.trim();
        if (!value.matches("[A-Za-z0-9._-]{1,16}:[A-Za-z0-9._/-]{1,32}")) return "";
        return value.toUpperCase(java.util.Locale.ROOT);
    }

    // Only the two individually verified pilot listings have a fixed unit.
    static String pilotCurrency(String key) {
        if ("XTAI:2330".equals(key) || "XTAI:2317".equals(key)) return "TWD";
        return "";
    }

    // Verified units for descriptive histories, independent of the position pilot scope.
    static String historyCurrency(String key) {
        return "XTAI:2454".equals(key) ? "TWD" : pilotCurrency(key);
    }

    // Free imports must not bypass a known price unit. Case folding is used only
    // to enforce the currency restriction, not to establish instrument identity.
    static boolean acceptsCurrency(String expected, String symbol, String actual) {
        if (actual == null || !actual.matches("[A-Z]{3}") || !accepts(expected, actual)) return false;
        String known = historyCurrency(symbol == null ? null : symbol.toUpperCase(java.util.Locale.ROOT));
        return accepts(known, actual);
    }

    // Keep incompatible legacy positions readable, but never compare their prices.
    static String positionCurrencyBlock(String symbol, String currency) {
        return acceptsCurrency("", symbol, currency) ? null
                : "Devise incompatible avec la cotation connue.";
    }

    // A manually entered code may also identify a descriptive-only listing.
    static String historyKeyForCode(String code) {
        if (code == null) return "";
        String candidate = "XTAI:" + code.trim();
        return historyCurrency(candidate).isEmpty() ? "" : candidate;
    }

    // A position pilot remains a separate, narrower selection.
    static String pilotKeyForCode(String code) {
        if (code == null) return "";
        String candidate = "XTAI:" + code.trim();
        return pilotCurrency(candidate).isEmpty() ? "" : candidate;
    }
}
