package org.orion.radar;

public final class PositionCurrencyCheck {
    private static int count;
    private static void check(boolean value) {
        if (!value) throw new AssertionError("Position currency check " + (count + 1));
        count++;
    }
    public static void main(String[] args) {
        check(HistorySelection.positionCurrencyBlock("XTAI:2330", "USD") != null);
        check(HistorySelection.positionCurrencyBlock("XTAI:2317", "EUR") != null);
        check(HistorySelection.positionCurrencyBlock("xtai:2330", "USD") != null);
        check(HistorySelection.positionCurrencyBlock("XTAI:2330", "TWD") == null);
        check(HistorySelection.positionCurrencyBlock("XTAI:2317", "TWD") == null);
        check(HistorySelection.positionCurrencyBlock("NYSE:TSM", "USD") == null);
        check(HistorySelection.positionCurrencyBlock("XPAR:AI", "EUR") == null);
        check(HistorySelection.positionCurrencyBlock("XTAI:9999", "USD") == null);
        check(HistorySelection.positionCurrencyBlock("XTAI:2330", null) != null);
        check(HistorySelection.positionCurrencyBlock("XTAI:2330", "twd") != null);
        check("TWD".equals(HistorySelection.pilotCurrency("XTAI:2330")));
        check("TWD".equals(HistorySelection.pilotCurrency("XTAI:2317")));
        check(HistorySelection.pilotCurrency("NYSE:TSM").isEmpty());
        check(HistorySelection.pilotCurrency("XTAI:9999").isEmpty());
        check(HistorySelection.pilotCurrency("xtai:2330").isEmpty());
        check(HistorySelection.pilotCurrency("XTAI:2330 ").isEmpty());
        check(HistorySelection.pilotCurrency(null).isEmpty());
        System.out.println(count + " position currency checks passed");
    }
}
