package org.orion.radar;

public final class HistorySelectionCheck {
    private static void check(boolean value) {
        if (!value) throw new AssertionError("History selection");
    }
    public static void main(String[] args) {
        check(HistorySelection.key("XPAR", "EF").equals("XPAR:EF"));
        check(HistorySelection.key("Nasdaq", "BRK.B").equals("Nasdaq:BRK.B"));
        check(HistorySelection.key("XPAR:other", "EF").isEmpty());
        check(HistorySelection.key("XPAR", "E:F").isEmpty());
        check(HistorySelection.key("XPAR", "E\nF").isEmpty());
        check(HistorySelection.key(null, "EF").isEmpty());
        check(HistorySelection.accepts("XPAR:EF", "XPAR:EF"));
        check(!HistorySelection.accepts("XPAR:EF", "XBRU:EF"));
        check(!HistorySelection.accepts("XPAR:EF", "EF"));
        check(!HistorySelection.accepts("XPAR:EF", "xpar:EF"));
        check(HistorySelection.accepts("", "ANY"));
        check(HistorySelection.accepts(null, "ANY"));
        check(HistorySelection.pilotCurrency("XTAI:2330").equals("TWD"));
        check(HistorySelection.pilotCurrency("XTAI:2317").equals("TWD"));
        check(HistorySelection.pilotCurrency("NYSE:TSM").isEmpty());
        check(HistorySelection.pilotCurrency("XTAI:9999").isEmpty());
        check(HistorySelection.pilotCurrency("xtai:2330").isEmpty());
        check(HistorySelection.pilotCurrency(null).isEmpty());
        check(HistorySelection.accepts(HistorySelection.pilotCurrency("XTAI:2330"), "TWD"));
        check(!HistorySelection.accepts(HistorySelection.pilotCurrency("XTAI:2330"), "USD"));
        check(!HistorySelection.accepts(HistorySelection.pilotCurrency("XTAI:2317"), "EUR"));
        check(!HistorySelection.accepts(HistorySelection.pilotCurrency("XTAI:2317"), null));
        check(HistorySelection.pilotKeyForCode("2330").equals("XTAI:2330"));
        check(HistorySelection.pilotKeyForCode(" 2317 ").equals("XTAI:2317"));
        check(HistorySelection.pilotKeyForCode("2330A").isEmpty());
        check(HistorySelection.pilotKeyForCode("9999").isEmpty());
        check(HistorySelection.pilotKeyForCode("XTAI:2330").isEmpty());
        check(HistorySelection.pilotKeyForCode("TSMC").isEmpty());
        check(HistorySelection.pilotKeyForCode("233 0").isEmpty());
        check(HistorySelection.pilotKeyForCode("").isEmpty());
        check(HistorySelection.pilotKeyForCode(null).isEmpty());
        check(HistorySelection.pilotCurrency(HistorySelection.pilotKeyForCode("2317")).equals("TWD"));
        check(!HistorySelection.acceptsCurrency("", "XTAI:2330", "USD"));
        check(!HistorySelection.acceptsCurrency(null, "XTAI:2317", "EUR"));
        check(!HistorySelection.acceptsCurrency("", "xtai:2330", "USD"));
        check(!HistorySelection.acceptsCurrency("USD", "XTAI:2330", "USD"));
        check(HistorySelection.acceptsCurrency("", "XTAI:2330", "TWD"));
        check(HistorySelection.acceptsCurrency(null, "xtai:2317", "TWD"));
        check(HistorySelection.acceptsCurrency("USD", "NYSE:TSM", "USD"));
        check(HistorySelection.acceptsCurrency("", "XTAI:9999", "EUR"));
        check(!HistorySelection.acceptsCurrency("EUR", "XPAR:EF", "USD"));
        check(!HistorySelection.acceptsCurrency("", "XPAR:EF", null));
        check(!HistorySelection.acceptsCurrency("", "XPAR:EF", "usd"));
        check(HistorySelection.acceptsCurrency("", "XPAR:EF", "EUR"));
        check(HistorySelection.historyCurrency("XTAI:2454").equals("TWD"));
        check(HistorySelection.pilotCurrency("XTAI:2454").isEmpty());
        check(HistorySelection.pilotKeyForCode("2454").isEmpty());
        check(HistorySelection.acceptsCurrency("", "XTAI:2454", "TWD"));
        check(!HistorySelection.acceptsCurrency("", "xtai:2454", "USD"));
        check(!HistorySelection.acceptsCurrency("EUR", "XTAI:2454", "EUR"));
        check(HistorySelection.historyKeyForCode("2454").equals("XTAI:2454"));
        check(HistorySelection.historyKeyForCode(" 2317 ").equals("XTAI:2317"));
        check(HistorySelection.historyKeyForCode("2330").equals("XTAI:2330"));
        check(HistorySelection.historyKeyForCode("9999").isEmpty());
        check(HistorySelection.historyKeyForCode("XTAI:2454").isEmpty());
        check(HistorySelection.historyKeyForCode(null).isEmpty());
        System.out.println("56 history selection checks passed");
    }
}
