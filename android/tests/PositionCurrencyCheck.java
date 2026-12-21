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
        check(HistorySelection.positionSymbol("XPAR:EF").equals("XPAR:EF"));
        check(HistorySelection.positionSymbol(" Nasdaq:brk.b ").equals("NASDAQ:BRK.B"));
        check(HistorySelection.positionSymbol("TEST:A/B-1_2").equals("TEST:A/B-1_2"));
        check(HistorySelection.positionSymbol("A".repeat(16) + ":" + "B".repeat(32)).length() == 49);
        check(HistorySelection.positionSymbol("A".repeat(17) + ":B").isEmpty());
        check(HistorySelection.positionSymbol("A:" + "B".repeat(33)).isEmpty());
        check(HistorySelection.positionSymbol("NYSE American:FA").isEmpty());
        check(HistorySelection.key("NYSE American", "FA").equals("NYSE American:FA"));
        check(HistorySelection.positionSymbol("FA").isEmpty());
        check(HistorySelection.positionSymbol("A:B:C").isEmpty());
        check(HistorySelection.positionSymbol(":B").isEmpty());
        check(HistorySelection.positionSymbol("A:").isEmpty());
        check(HistorySelection.positionSymbol("A:B C").isEmpty());
        check(HistorySelection.positionSymbol("A:ß").isEmpty());
        check(HistorySelection.positionSymbol(null).isEmpty());
        check(HistorySelection.positionSymbol("").isEmpty());
        check(HistorySelection.acceptsCurrency("", "xtai:2330", "TWD"));
        check(!HistorySelection.acceptsCurrency("", "xtai:2330", "USD"));
        System.out.println(count + " position currency checks passed");
    }
}
