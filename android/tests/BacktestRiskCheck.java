package org.orion.radar;

import java.util.Arrays;
import java.util.List;

final class BacktestRiskCheck {
    private static void near(double actual, double expected) {
        if (!Double.isFinite(actual) || Math.abs(actual - expected) > 1e-12)
            throw new AssertionError(actual + " != " + expected);
    }
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Unexpected risk result");
    }
    public static void main(String[] args) {
        var flat = BacktestRisk.calculate(List.of(100.0, 100.0, 100.0));
        near(flat.volatility(), 0); near(flat.downside(), 0);
        check(flat.sharpe() == null && flat.sortino() == null);
        var mixed = BacktestRisk.calculate(List.of(100.0, 110.0, 99.0));
        near(mixed.volatility(), Math.sqrt(.02)); near(mixed.downside(), Math.sqrt(.005));
        near(mixed.sharpe(), 0); near(mixed.sortino(), 0);
        var rise = BacktestRisk.calculate(List.of(100.0, 125.0, 150.0));
        near(rise.volatility(), Math.sqrt(.00125)); near(rise.downside(), 0);
        near(rise.sharpe(), .225 / Math.sqrt(.00125)); check(rise.sortino() == null);
        var loss = BacktestRisk.calculate(List.of(100.0, 50.0, 25.0));
        near(loss.volatility(), 0); near(loss.downside(), .5);
        check(loss.sharpe() == null); near(loss.sortino(), -1);
        check(BacktestRisk.calculate(List.of(100.0, 90.0)) == null);
        check(BacktestRisk.calculate(List.of(100.0, 0.0, 90.0)) == null);
        check(BacktestRisk.calculate(List.of(100.0, Double.NaN, 90.0)) == null);
        check(BacktestRisk.calculate(Arrays.asList(100.0, null, 90.0)) == null);
        check(BacktestRisk.calculate(List.of(Double.MIN_VALUE, Double.MAX_VALUE, 1.0)) == null);
        System.out.println("Backtest risk: 9 scenarios passed");
    }
}
