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
        System.out.println("12 history selection checks passed");
    }
}
