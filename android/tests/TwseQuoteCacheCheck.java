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

    private static void rejects(Runnable operation) {
        try { operation.run(); }
        catch (IllegalArgumentException expected) { check(true); return; }
        check(false);
    }

    private static void historyChecks(LocalDate today) {
        for (String code : new String[]{"2330", "2317", "2454"}) {
            var empty = TwseQuoteCache.historyStatus(null, code, today);
            check(TwseQuoteCache.widgetHistory(null, code, today).equals("0"));
            check(TwseQuoteCache.widgetHistory("corrupt", code, today).equals("indisponible"));
            check(!empty.ready() && empty.text().contains("0 / 250")
                    && empty.text().contains("Encore 15"));
            var corrupt = TwseQuoteCache.historyStatus("corrupt", code, today);
            check(!corrupt.ready() && corrupt.text().contains("indisponible")
                    && !corrupt.text().contains("corrupt"));
            String shortHistory = null;
            for (int i = 14; i >= 1; i--)
                shortHistory = TwseQuoteCache.appendHistory(shortHistory, entry(code, today.minusDays(i * 2)), today);
            var shortStatus = TwseQuoteCache.historyStatus(shortHistory, code, today);
            check(!shortStatus.ready() && shortStatus.text().contains("14 / 250")
                    && shortStatus.text().contains("Encore 1 "));
            String readyHistory = TwseQuoteCache.appendHistory(shortHistory, entry(code, today), today);
            check(TwseQuoteCache.widgetHistory(readyHistory, code, today).equals("15 · " + today));
            check(TwseQuoteCache.widgetHistory(readyHistory, code, today.minusDays(1)).equals("indisponible"));
            check(TwseQuoteCache.widgetHistory(readyHistory, code.equals("2330") ? "2317" : "2330", today).equals("indisponible"));
            // The archive remains descriptive and usable even when its newest session is old.
            check(TwseQuoteCache.widgetHistory(readyHistory, code, today.plusDays(4)).equals("15 · " + today));
            check(TwseQuoteCache.widgetHistory(readyHistory, code, today.plusDays(5)).equals("15 · ancien · " + today));
            var boundary = TwseQuoteCache.historyStatus(readyHistory, code, today.plusDays(4));
            check(boundary.ready() && !boundary.text().contains("Dernière séance ancienne"));
            var stale = TwseQuoteCache.historyStatus(readyHistory, code, today.plusDays(5));
            check(stale.ready() && stale.text().contains("Dernière séance ancienne (plus de 4 jours calendaires)."));
            var shortStale = TwseQuoteCache.historyStatus(shortHistory, code, today.plusDays(5));
            check(!shortStale.ready() && shortStale.text().contains("Dernière séance ancienne")
                    && shortStale.text().contains("Encore 1 "));
            check(TwseQuoteCache.widgetHistory(shortHistory, code, today.plusDays(5))
                    .equals("14 · ancien · " + today.minusDays(2)));
            String recovered = TwseQuoteCache.appendHistory(readyHistory, entry(code, today.plusDays(6)), today.plusDays(6));
            check(TwseQuoteCache.widgetHistory(recovered, code, today.plusDays(6)).equals("16 · " + today.plusDays(6)));
            check(!TwseQuoteCache.historyStatus(recovered, code, today.plusDays(6)).text().contains("Dernière séance ancienne"));
            var ready = TwseQuoteCache.historyStatus(readyHistory, code, today.plusDays(100));
            check(ready.ready() && ready.text().contains("15 / 250")
                    && ready.text().contains(today.toString())
                    && ready.text().contains(today.minusDays(28).toString())
                    && ready.text().contains("descriptive"));
            check(!TwseQuoteCache.historyStatus(readyHistory, code, today.minusDays(1)).ready());
            check(!TwseQuoteCache.historyStatus(readyHistory, code.equals("2330") ? "2317" : "2330", today).ready());
            var last = entry(code, today);
            String first = TwseQuoteCache.appendHistory(null, entry(code, today.minusDays(2)), today);
            String two = TwseQuoteCache.appendHistory(first, last, today);
            check(TwseQuoteCache.history(two, code, today).size() == 2);
            check(TwseQuoteCache.appendHistory(two, last, today).equals(two));
            rejects(() -> TwseQuoteCache.appendHistory(two, entry(code, today.minusDays(1)), today));
            rejects(() -> TwseQuoteCache.appendHistory(two, new TwseQuoteCache.Entry(last.quote(), "b".repeat(64)), today));
            rejects(() -> TwseQuoteCache.history(two, code, today.minusDays(1)));
            rejects(() -> TwseQuoteCache.history(two + "\n" + last.encode(), code, today));
            rejects(() -> TwseQuoteCache.appendHistory("corrupt", last, today));
            rejects(() -> TwseQuoteCache.history(two, code.equals("2330") ? "2317" : "2330", today));
            String rolling = null;
            for (int i = TwseQuoteCache.MAX_HISTORY; i >= 0; i--)
                rolling = TwseQuoteCache.appendHistory(rolling, entry(code, today.minusDays(i)), today);
            var retained = TwseQuoteCache.history(rolling, code, today);
            check(retained.size() == TwseQuoteCache.MAX_HISTORY);
            check(retained.get(0).quote().session().equals(today.minusDays(TwseQuoteCache.MAX_HISTORY - 1)));
            check(retained.get(retained.size() - 1).quote().session().equals(today));
        }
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
        for (String code : new String[]{"2330", "2317", "2454"}) {
            var outside = entry(code, LocalDate.of(2017, 5, 22));
            var boundary = entry(code, LocalDate.of(2017, 5, 23));
            check(TwseQuoteCache.visible(outside.encode(), code, today) == null);
            check(!TwseQuoteCache.canReplace(null, outside, today));
            check(TwseQuoteCache.visible(boundary.encode(), code, today) != null);
            check(TwseQuoteCache.canReplace(outside.encode(), boundary, today));
        }
        var third = entry("2454", today);
        check(TwseQuoteCache.visible(third.encode(), "2454", today).display(today).contains("Consultation seule"));
        check(TwseQuoteCache.visible(third.encode(), "2330", today) == null);
        check(TwseQuoteCache.visible(stored, "2454", today) == null);
        for (LocalDate invalid : new LocalDate[]{null, LocalDate.MIN, LocalDate.of(0, 12, 31), LocalDate.of(10000, 1, 1), LocalDate.MAX}) {
            check(TwseQuoteCache.visible(stored, "2330", invalid) == null);
            check(!TwseQuoteCache.canReplace(stored, current, invalid));
            check(!TwseQuoteCache.historyStatus(stored, "2330", invalid).ready());
            check(TwseQuoteCache.widgetHistory(stored, "2330", invalid).equals("indisponible"));
            check(TwseQuoteCache.widgetHistory(null, "2330", invalid).equals("indisponible"));
            rejects(() -> TwseQuoteCache.appendHistory(stored, current, invalid));
        }
        check(TwseQuoteCache.visible(stored, "2330", LocalDate.of(9999, 12, 31)) != null);
        historyChecks(today);
        var comparison = current.quote().comparison();
        var price = current.quote().close();
        check(TwseQuoteCache.reviewSession(null, today, price, comparison, today) == null);
        check(TwseQuoteCache.reviewSession(stored, today, price, comparison, today) == null);
        check(TwseQuoteCache.reviewSession(stored, today, price.add(BigDecimal.ONE), comparison, today).contains("Divergence"));
        check(TwseQuoteCache.reviewSession(stored, today, price, TwseDailyQuote.ComparisonHint.UNKNOWN, today).contains("Divergence"));
        check(TwseQuoteCache.reviewSession(stored, today.minusDays(1), price, comparison, today).contains("récente"));
        check(TwseQuoteCache.reviewSession(stored, today, price, comparison, today.minusDays(1)).contains("illisible"));
        check(TwseQuoteCache.reviewSession("corrupt", today, price, comparison, today).contains("illisible"));
        check(TwseQuoteCache.reviewSession(entry("2317", today).encode(), today, price, comparison, today).contains("illisible"));
        // A primary read can leave a conflicting single copy while retaining history.
        String corrected = stored.replace("|11.50|", "|11.75|");
        check(TwseQuoteCache.reviewSession(stored, corrected, today, price, comparison, today).contains("Divergence"));
        check(TwseQuoteCache.reviewSession(stored, stored, today, price, comparison, today) == null);
        check(TwseQuoteCache.reviewSession(stored, null, today, price, comparison, today) == null);
        check(TwseQuoteCache.reviewSession(null, stored, today.minusDays(1), price, comparison, today).contains("récente"));
        check(TwseQuoteCache.reviewSession(stored, "corrupt", today, price, comparison, today).contains("illisible"));
        check(TwseQuoteCache.reviewSession(stored, entry("2317", today).encode(), today, price, comparison, today).contains("illisible"));
        check(TwseQuoteCache.reviewSession(stored, entry("2330", today.plusDays(1)).encode(), today, price, comparison, today).contains("futur"));
        check(TwseQuoteCache.reviewSession(stored, entry("2330", today.minusDays(1)).encode(), today, price, comparison, today) == null);
        check(TwseQuoteCache.reviewSession("corrupt", stored, today, price, comparison, today).contains("illisible"));
        check(TwseQuoteCache.reviewSession(stored, stored.replace("NOT_COMPARED", "UNKNOWN"), today, price, comparison, today).contains("Divergence"));
        System.out.println("TWSE quote cache: " + checks + " checks passed");
    }
}
