package org.orion.radar;
import java.io.StringReader;
import java.math.BigDecimal;
import java.time.LocalDate;

public final class TwseCloseOnlyCheck {
    private static final LocalDate NOW = LocalDate.of(2026, 12, 14);
    private static final String HEADER = "日期,股票代號,股票名稱,收盤價,月平均價\n";
    private static final String ROW = "1151214,2330,Fictif,10.25,99.0\n";
    private static TwseCloseOnly parse(String data, String code) throws Exception {
        return TwseCloseOnly.lookup(new StringReader(data), code, NOW);
    }
    private static void rejects(String data, String code) throws Exception {
        try { parse(data, code); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Invalid close accepted");
    }
    public static void main(String[] args) throws Exception {
        TwseCloseOnly q = parse("\uFEFF" + HEADER + ROW, "2330");
        BigDecimal v = new BigDecimal("10.2500");
        if (!q.agreesWith(new TwseDailyQuote("2330", NOW, v, v, v, v))) throw new AssertionError("Exact close");
        if (q.agreesWith(new TwseDailyQuote("2330", NOW, v, v, v, new BigDecimal("99.0"))))
            throw new AssertionError("Monthly average must not be used");
        rejects(HEADER + ROW + ROW, "2330");
        rejects(HEADER + ROW.replace("1151214", "1151209"), "2330");
        rejects(HEADER + ROW.replace("1151214", "1151215"), "2330");
        rejects(HEADER + ROW.replace("1151214", "1150230"), "2330");
        rejects(HEADER + ROW.replace("1151214", "1150229"), "2330");
        rejects(HEADER + ROW.replace("1151214", "0001214"), "2330");
        rejects(HEADER + ROW.replace("1151214", "20261214"), "2330");
        TwseCloseOnly leap = TwseCloseOnly.lookup(new StringReader(HEADER + ROW.replace("1151214", "1130229")),
                "2330", LocalDate.of(2024, 2, 29));
        if (!leap.session().equals(LocalDate.of(2024, 2, 29))) throw new AssertionError("Leap day");
        rejects(HEADER + ROW, "00636K");
        rejects(ROW, "2330");
        for (int status : new int[]{408, 500, 502, 503, 504})
            if (!TwseCloseOnly.canFallbackForHttp(status, false)) throw new AssertionError("Transient failure");
        for (int status : new int[]{200, 302, 401, 403, 404, 429})
            if (TwseCloseOnly.canFallbackForHttp(status, false)) throw new AssertionError("No fallback for access or quota");
        if (TwseCloseOnly.canFallbackForHttp(503, true)) throw new AssertionError("Respect Retry-After");
        System.out.println("TWSE fallback checks passed");
    }
}
