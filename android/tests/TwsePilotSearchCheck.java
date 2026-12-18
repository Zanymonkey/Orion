package org.orion.radar;

public final class TwsePilotSearchCheck {
    private static int checks;
    private static void expect(String query, String expected) {
        checks++;
        if (!expected.equals(TwsePilotSearch.key(query))) throw new AssertionError("Search check " + checks);
    }

    public static void main(String[] args) {
        for (String query : new String[]{"TSMC", " tsmc ", "Taiwan Semiconductor Manufacturing", "Taiwan  Semiconductor Manufacturing Company", "2330", "xtai:2330"}) expect(query, "XTAI:2330");
        for (String query : new String[]{"Hon Hai", "HON HAI PRECISION INDUSTRY", "2317", "XTAI:2317"}) expect(query, "XTAI:2317");
        for (String query : new String[]{"MediaTek", " mediatek inc. ", "MEDIATEK INC", "2454", "xtai:2454"}) expect(query, "XTAI:2454");
        for (String query : new String[]{"MediaTek ADR", "XNYS:2454", "2454 @XPAR", null, "", "TSM", "NYSE:TSM", "XNYS:2330", "TSMC ADR", "Foxconn", "Hon", "2330 @XPAR", "9999", "XTAI:9999", "TSMC" + " ".repeat(100)}) expect(query, "");
        System.out.println("TWSE pilot search: " + checks + " checks passed");
    }
}
