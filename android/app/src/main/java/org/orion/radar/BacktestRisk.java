package org.orion.radar;

import java.util.List;

/** Risk of the simulated equity path, per observation, without calendar assumptions. */
final class BacktestRisk {
    record Metrics(double volatility, double downside, Double sharpe, Double sortino) {}

    record ClosedTrades(int wins, int losses, int flat, double netPnl, Double winRate, Double profitFactor) {}

    private BacktestRisk() {}

    /** Closed simulated trades only: PnL already includes entry and exit fees. */
    static ClosedTrades closedTrades(List<Double> pnl) {
        if (pnl == null) return null;
        int wins = 0, losses = 0, flat = 0;
        double gains = 0, lossesAmount = 0;
        for (Double value : pnl) {
            if (value == null || !Double.isFinite(value)) return null;
            if (value > 0) { wins++; gains += value; }
            else if (value < 0) { losses++; lossesAmount -= value; }
            else flat++;
            if (!Double.isFinite(gains) || !Double.isFinite(lossesAmount)) return null;
        }
        return new ClosedTrades(wins, losses, flat, gains - lossesAmount,
                pnl.isEmpty() ? null : (double) wins / pnl.size(), ratio(gains, lossesAmount));
    }

    static Metrics calculate(List<Double> equity) {
        if (equity == null || equity.size() < 3) return null;
        for (Double value : equity)
            if (value == null || !Double.isFinite(value) || value <= 0) return null;
        int n = equity.size() - 1;
        double mean = 0, m2 = 0, negativeSquares = 0;
        for (int i = 1; i <= n; i++) {
            double r = equity.get(i) / equity.get(i - 1) - 1;
            if (!Double.isFinite(r)) return null;
            double delta = r - mean;
            mean += delta / i;
            m2 += delta * (r - mean);
            if (r < 0) negativeSquares += r * r;
        }
        double volatility = Math.sqrt(Math.max(0, m2) / (n - 1));
        double downside = Math.sqrt(negativeSquares / n);
        if (!Double.isFinite(volatility) || !Double.isFinite(downside)) return null;
        return new Metrics(volatility, downside, ratio(mean, volatility), ratio(mean, downside));
    }

    private static Double ratio(double mean, double denominator) {
        if (denominator == 0) return null;
        double result = mean / denominator;
        return Double.isFinite(result) ? result : null;
    }
}
