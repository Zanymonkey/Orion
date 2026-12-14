package org.orion.radar;

import java.time.LocalDate;

/** Only an explicitly associated, compatible position may receive a new daily close. */
final class TwseRefreshPolicy {
    private TwseRefreshPolicy() {}

    static boolean eligible(String symbol, String currency, boolean officialBasis) {
        return officialBasis && "XTAI:2330".equals(symbol) && "TWD".equals(currency);
    }

    static boolean newer(LocalDate previous, LocalDate next, LocalDate today) {
        return previous != null && next != null && today != null && next.isAfter(previous)
                && !next.isAfter(today) && !next.isBefore(today.minusDays(4));
    }
}
