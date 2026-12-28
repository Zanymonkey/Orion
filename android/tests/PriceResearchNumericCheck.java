package org.orion.radar;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Synthetic inputs: finite OHLC can still overflow intermediate arithmetic. */
public final class PriceResearchNumericCheck {
    private static List<PriceResearch.Bar> flat(int count, double price) {
        var bars = new ArrayList<PriceResearch.Bar>();
        LocalDate day = LocalDate.of(2025, 1, 1);
        for (int i = 0; i < count; i++)
            bars.add(new PriceResearch.Bar(day.plusDays(i), price, price, price, price));
        return bars;
    }

    private static void rejected(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Invalid history or calculation accepted");
    }

    public static void main(String[] args) {
        var regular = PriceResearch.analyze(flat(65, 100));
        if (regular.indicators().sma50() != 100 || !Double.isNaN(regular.indicators().sma200())
                || regular.candidate() != null) throw new AssertionError("Ordinary history changed");
        rejected(() -> PriceResearch.analyze(flat(65, 1e308)));
        var alternating = flat(65, 1);
        for (int i = 1; i < alternating.size(); i += 2) {
            var bar = alternating.get(i);
            alternating.set(i, new PriceResearch.Bar(bar.date(), 1e308, 1e308, 1e308, 1e308));
        }
        rejected(() -> PriceResearch.analyze(alternating));
        rejected(() -> PriceResearch.backtest(alternating, 10000, .01, .001));
        var ratio = flat(62, 1e-200);
        var last = ratio.get(61);
        ratio.set(61, new PriceResearch.Bar(last.date(), 1e200, 1e200, 1e200, 1e200));
        rejected(() -> PriceResearch.backtest(ratio, 10000, .01, .001));
        var result = PriceResearch.backtest(flat(62, 100), 10000, .01, .001);
        if (result.performance() != 0 || !Double.isFinite(result.benchmark()))
            throw new AssertionError("Ordinary backtest changed");
        // Keep the native engine's direct entry points consistent with civil ISO imports.
        for (int year : new int[]{-1, 0, 10000}) {
            var invalid = flat(62, 100);
            int index = year > 9999 ? invalid.size() - 1 : 0;
            invalid.set(index, new PriceResearch.Bar(LocalDate.of(year, 1, 1), 100, 100, 100, 100));
            rejected(() -> PriceResearch.analyze(invalid));
            rejected(() -> PriceResearch.backtest(invalid, 10000, .01, .001));
        }
        rejected(() -> PriceResearch.analyze(null));
        var absentBar = flat(62, 100);
        absentBar.set(0, null);
        rejected(() -> PriceResearch.analyze(absentBar));
        rejected(() -> PriceResearch.backtest(absentBar, 10000, .01, .001));
        var absentDate = flat(62, 100);
        absentDate.set(0, new PriceResearch.Bar(null, 100, 100, 100, 100));
        rejected(() -> PriceResearch.analyze(absentDate));
        rejected(() -> PriceResearch.backtest(absentDate, 10000, .01, .001));
        var boundaries = flat(62, 100);
        boundaries.set(0, new PriceResearch.Bar(LocalDate.of(1, 1, 1), 100, 100, 100, 100));
        boundaries.set(61, new PriceResearch.Bar(LocalDate.of(9999, 12, 31), 100, 100, 100, 100));
        if (PriceResearch.analyze(boundaries).indicators().sma50() != 100
                || PriceResearch.backtest(boundaries, 10000, .01, .001).performance() != 0)
            throw new AssertionError("Valid civil boundaries or gaps rejected");
        if (!Double.isFinite(PriceResearch.analyze(ratio).indicators().sma50()))
            throw new AssertionError("Fixture must have a valid independent analysis");
        if (PriceResearch.backtestForReport(ratio, 10000, .01, .001) != null)
            throw new AssertionError("Unrepresentable simulation must not enter the report");
        if (!result.equals(PriceResearch.backtestForReport(flat(62, 100), 10000, .01, .001)))
            throw new AssertionError("Representable report changed");
        rejected(() -> PriceResearch.backtestForReport(absentBar, 10000, .01, .001));
        rejected(() -> PriceResearch.backtestForReport(flat(62, 100), 10000, .01, .1));
        // A valid technical candidate with prices so small that binary64 cannot
        // distinguish consecutive whole-unit quantities must not simulate a trade.
        var tiny = flat(62, 100);
        for (int i = 0; i < 60; i++) {
            double c = 100 + i * .1;
            var day = tiny.get(i).date();
            tiny.set(i, new PriceResearch.Bar(day, c, i == 0 ? 150 : c + 1, c - 1, c));
        }
        tiny.set(60, new PriceResearch.Bar(tiny.get(60).date(), 104, 105, 98, 100));
        tiny.set(61, new PriceResearch.Bar(tiny.get(61).date(), 200, 201, 199, 200));
        double scale = 1e-20;
        for (int i = 0; i < tiny.size(); i++) {
            var b = tiny.get(i);
            tiny.set(i, new PriceResearch.Bar(b.date(), b.open() * scale, b.high() * scale,
                    b.low() * scale, b.close() * scale));
        }
        if (PriceResearch.analyze(tiny.subList(0, 60)).candidate() == null)
            throw new AssertionError("Tiny fixture must have a technical candidate");
        rejected(() -> PriceResearch.backtest(tiny, 10000, .01, .001));
        if (PriceResearch.backtestForReport(tiny, 10000, .01, .001) != null)
            throw new AssertionError("Inexact quantity must not enter a report");
        System.out.println("Numeric and civil date safety, report isolation and whole-unit precision checks passed");
    }
}
