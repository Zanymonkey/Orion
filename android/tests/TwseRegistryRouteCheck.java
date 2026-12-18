package org.orion.radar;

public final class TwseRegistryRouteCheck {
    private static void expect(String key, String code) {
        if (!code.equals(TwseDailyQuote.codeForRegistryKey(key)))
            throw new AssertionError("Unexpected registry route: " + key);
    }

    public static void main(String[] args) {
        expect("XTAI:2330", "2330");
        expect("XTAI:2317", "2317");
        expect("XTAI:2454", "2454");
        expect("XNYS:2454", "");
        expect("xtai:2454", "");
        expect(null, "");
        expect("", "");
        expect("2330", "");
        expect("XNYS:2330", "");
        expect("XTPE:2330", "");
        expect("xtai:2330", "");
        expect("XTAI:00636K", "");
        expect("XTAI:9999", "");
        expect("XTAI:2330 ", "");
        expect("XTAI:2330:2317", "");
        expect("XTAI:", "");
        if (!TwseDailyQuote.isPositionPilot("2330") || TwseDailyQuote.isPositionPilot("2317") || TwseDailyQuote.isPositionPilot("2454"))
            throw new AssertionError("Position pilot changed");
        System.out.println("TWSE registry route: 17 checks passed");
    }
}
