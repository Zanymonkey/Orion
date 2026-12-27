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
        var large = BacktestRisk.calculate(List.of(1.0, 1e200, 1.0));
        near(large.volatility() / 1e200, 1 / Math.sqrt(2));
        near(large.downside(), 1 / Math.sqrt(2));
        near(large.sharpe(), 1 / Math.sqrt(2));
        near(large.sortino() / 1e200, 1 / Math.sqrt(2));
        var maximum = BacktestRisk.calculate(List.of(1.0, Double.MAX_VALUE, 1.0));
        near(maximum.volatility() / Double.MAX_VALUE, 1 / Math.sqrt(2));
        near(maximum.sharpe(), 1 / Math.sqrt(2));
        near(maximum.downside(), 1 / Math.sqrt(2));
        var longPath = BacktestRisk.calculate(List.of(1.0, 1e200, 1.0, 1e200, 1.0));
        near(longPath.volatility() / 1e200, 1 / Math.sqrt(3));
        near(longPath.downside(), 1 / Math.sqrt(2));
        near(longPath.sharpe(), Math.sqrt(3) / 2);
        var noTrades = BacktestRisk.closedTrades(List.of());
        check(noTrades.wins() == 0 && noTrades.losses() == 0 && noTrades.flat() == 0);
        near(noTrades.netPnl(), 0); check(noTrades.winRate() == null && noTrades.profitFactor() == null);
        var closed = BacktestRisk.closedTrades(List.of(20.0, -10.0, 0.0, 5.0));
        check(closed.wins() == 2 && closed.losses() == 1 && closed.flat() == 1);
        near(closed.netPnl(), 15); near(closed.winRate(), .5); near(closed.profitFactor(), 2.5);
        var wins = BacktestRisk.closedTrades(List.of(5.0, 1.0));
        near(wins.winRate(), 1); check(wins.profitFactor() == null);
        var losses = BacktestRisk.closedTrades(List.of(-1.0, -2.0));
        near(losses.netPnl(), -3); near(losses.winRate(), 0); near(losses.profitFactor(), 0);
        var neutral = BacktestRisk.closedTrades(List.of(-0.0, 0.0));
        check(neutral.flat() == 2 && neutral.profitFactor() == null); near(neutral.winRate(), 0);
        check(BacktestRisk.closedTrades(Arrays.asList(1.0, null)) == null);
        check(BacktestRisk.closedTrades(List.of(Double.POSITIVE_INFINITY)) == null);
        check(BacktestRisk.closedTrades(List.of(Double.MAX_VALUE, Double.MAX_VALUE)) == null);
        var extreme = BacktestRisk.closedTrades(List.of(1.0, -Double.MIN_VALUE));
        check(extreme.profitFactor() == null && Double.isFinite(extreme.netPnl()));
        System.out.println("Backtest risk: 21 scenarios passed (9 closed-trade scenarios)");
    }
}
