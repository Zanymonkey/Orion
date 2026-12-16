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
        throw new AssertionError("Non-finite calculation accepted");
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
        System.out.println("6 numeric safety scenarios passed");
    }
}
