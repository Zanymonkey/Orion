package org.orion.radar;

/** Interpret declarations only; never infer or certify a provider's price basis. */
enum HistoryPriceBasis {
    ADJUSTED, RAW, UNKNOWN;

    static HistoryPriceBasis fromJson(Object adjusted, Object basis) {
        if (basis == null) {
            return Boolean.TRUE.equals(adjusted) ? ADJUSTED : UNKNOWN;
        }
        if ("raw".equals(basis)) {
            if (!Boolean.FALSE.equals(adjusted)) {
                throw new IllegalArgumentException("Base de prix contradictoire ou incomplète.");
            }
            return RAW;
        }
        // An unfamiliar explicit declaration cannot authorize a strategy or a position.
        return UNKNOWN;
    }
}
