package org.orion.radar;

final class HistoryPriceBasisCheck {
    private static void expect(HistoryPriceBasis expected, Object adjusted, Object basis) {
        if (HistoryPriceBasis.fromJson(adjusted, basis) != expected) throw new AssertionError("Price basis");
    }

    private static void reject(Object adjusted, Object basis) {
        try {
            HistoryPriceBasis.fromJson(adjusted, basis);
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Contradictory or incomplete raw declaration accepted");
    }

    public static void main(String[] args) {
        expect(HistoryPriceBasis.ADJUSTED, true, null);
        expect(HistoryPriceBasis.UNKNOWN, false, null);
        expect(HistoryPriceBasis.UNKNOWN, null, null);
        expect(HistoryPriceBasis.UNKNOWN, "true", null);
        expect(HistoryPriceBasis.RAW, false, "raw");
        reject(true, "raw");
        reject(null, "raw");
        reject("false", "raw");
        expect(HistoryPriceBasis.UNKNOWN, true, "unrecognized");
        expect(HistoryPriceBasis.UNKNOWN, false, "unrecognized");
        expect(HistoryPriceBasis.UNKNOWN, true, new Object());
        expect(HistoryPriceBasis.UNKNOWN, true, "");
        System.out.println("12 price basis checks passed");
    }
}
