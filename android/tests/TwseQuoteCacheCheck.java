package org.orion.radar;

import java.time.LocalDate;
import java.math.BigDecimal;

public final class TwseQuoteCacheCheck {
    private static int checks;
    private static void check(boolean ok) {
        checks++;
        if (!ok) throw new AssertionError("TWSE cache check " + checks);
    }

    private static TwseQuoteCache.Entry entry(String code, LocalDate date) {
        return new TwseQuoteCache.Entry(new TwseDailyQuote(code, date, new BigDecimal("10.25"),
                new BigDecimal("12"), new BigDecimal("9"), new BigDecimal("11.50"),
                TwseDailyQuote.ComparisonHint.NOT_COMPARED), "a".repeat(64));
    }

    public static void main(String[] args) {
        LocalDate today = LocalDate.of(2026, 12, 16);
        var current = entry("2330", today);
        String stored = current.encode();
        check(current.equals(TwseQuoteCache.visible(stored, "2330", today)));
        check(TwseQuoteCache.visible(stored, "2317", today) == null);
        check(TwseQuoteCache.visible(stored, "2330", today.minusDays(1)) == null);
        check(TwseQuoteCache.visible(stored, "2330", today.plusDays(5)).display(today.plusDays(5)).contains("Données anciennes"));
        check(current.display(today).contains("lecture seule") && current.display(today).contains(current.hash()));
        check(current.display(today).contains("séance non comparée"));
        check(TwseQuoteCache.decode(123, "2330") == null);
        check(TwseQuoteCache.decode("x".repeat(257), "2330") == null);
        check(TwseQuoteCache.decode(stored.replace("1|2330", "2|2330"), "2330") == null);
        check(TwseQuoteCache.decode(stored.replace("10.25", "0"), "2330") == null);
        check(TwseQuoteCache.decode(stored.replace("|12|", "|10|"), "2330") == null);
        check(TwseQuoteCache.decode(stored.replace("2026-12-16", "2026-02-30"), "2330") == null);
        check(TwseQuoteCache.decode(stored.replace("NOT_COMPARED", "NEW"), "2330") == null);
        check(TwseQuoteCache.decode(stored.replace(current.hash(), "bad"), "2330") == null);
        check(TwseQuoteCache.decode(entry("9999", today).encode(), "9999") == null);
        check(TwseQuoteCache.canReplace(null, current, today));
        check(TwseQuoteCache.canReplace(stored, current, today));
        check(!TwseQuoteCache.canReplace(stored, entry("2330", today.minusDays(1)), today));
        check(!TwseQuoteCache.canReplace(stored, entry("2330", today.minusDays(1)), today.minusDays(1)));
        check(!TwseQuoteCache.canReplace(null, entry("2330", today.plusDays(1)), today));
        check(TwseQuoteCache.canReplace("corrupt", current, today));
        check(TwseQuoteCache.canReplace(entry("2317", today).encode(), current, today));
        check(TwseQuoteCache.visible(entry("2317", today).encode(), "2317", today) != null);
        for (String code : new String[]{"2330", "2317"}) {
            var outside = entry(code, LocalDate.of(2017, 5, 22));
            var boundary = entry(code, LocalDate.of(2017, 5, 23));
            check(TwseQuoteCache.visible(outside.encode(), code, today) == null);
            check(!TwseQuoteCache.canReplace(null, outside, today));
            check(TwseQuoteCache.visible(boundary.encode(), code, today) != null);
            check(TwseQuoteCache.canReplace(outside.encode(), boundary, today));
        }
        System.out.println("TWSE quote cache: " + checks + " checks passed");
    }
}
