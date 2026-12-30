package org.orion.radar;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Android port of analytics.py, strategy.py and the single-asset backtest in backtest.py. */
final class PriceResearch {
    private static final int PERIOD = 14;

    record Bar(LocalDate date, double open, double high, double low, double close) {}
    record Indicators(double atr, double rsi, double sma20, double sma50, double sma200) {}
    record Plan(double entry, double stop, double target, double resistance) {}
    enum ExitReason { STOP_GAP, TARGET_GAP, STOP, TARGET }
    record Trade(LocalDate opened, LocalDate closed, double pnl, double units, double entry,
                 double exit, ExitReason reason) {}
    private record Exit(double price, ExitReason reason) {}
    // Historical mark, not a closed trade or a current investment signal.
    record OpenTrade(LocalDate opened, LocalDate marked, double units, double entry,
                     double stop, double target, double lastClose, double netValue, double netPnl) {}
    record Backtest(double performance, double benchmark, double drawdown, List<Trade> trades,
                    boolean openPosition, int observations, List<Double> equityPath, OpenTrade finalTrade) {}
    private record Position(double units, double entry, double stop, double target, double cost, LocalDate opened) {}

    static void validate(List<Bar> bars) {
        if (bars == null) throw new IllegalArgumentException("Historique absent.");
        LocalDate previous = LocalDate.MIN;
        for (Bar bar : bars) {
            if (bar == null || bar.date() == null || bar.date().getYear() < 1
                    || bar.date().getYear() > 9999 || !bar.date().isAfter(previous)
                    || !positive(bar.open()) || !positive(bar.high())
                    || !positive(bar.low()) || !positive(bar.close())
                    || bar.low() > Math.min(bar.open(), bar.close())
                    || bar.high() < Math.max(bar.open(), bar.close())) {
                throw new IllegalArgumentException("Dates ou valeurs OHLC invalides.");
            }
            previous = bar.date();
        }
    }

    private static boolean positive(double value) {
        return Double.isFinite(value) && value > 0;
    }

    static final class NumericRangeException extends IllegalArgumentException {
        NumericRangeException() { super("Calcul hors plage numerique."); }
    }

    private static double finite(double value) {
        if (!Double.isFinite(value)) throw new NumericRangeException();
        return value;
    }

    /** Updates Wilder averages once per bar so the backtest never reprocesses a prefix. */
    private static final class History {
        private final List<Bar> bars;
        private int size;
        private double atr, gain, loss;

        History(List<Bar> bars) { this.bars = bars; }

        void advance() {
            Bar bar = bars.get(size);
            if (size > 0) {
                double previous = bars.get(size - 1).close();
                double delta = bar.close() - previous;
                double range = Math.max(bar.high() - bar.low(),
                        Math.max(Math.abs(bar.high() - previous), Math.abs(bar.low() - previous)));
                atr = smooth(atr, range);
                gain = smooth(gain, Math.max(0, delta));
                loss = smooth(loss, Math.max(0, -delta));
            }
            size++;
        }

        private double smooth(double old, double value) {
            if (size < PERIOD) return finite(old + value);
            if (size == PERIOD) return finite((old + value) / PERIOD);
            return finite((old * (PERIOD - 1) + value) / PERIOD);
        }

        private double average(int length) {
            if (size < length) return Double.NaN;
            double sum = 0;
            for (int i = size - length; i < size; i++) sum += bars.get(i).close();
            return finite(sum / length);
        }

        Indicators indicators() {
            double rsi = loss == 0 ? (gain == 0 ? 50 : 100) : 100 - 100 / (1 + gain / loss);
            return new Indicators(atr, rsi, average(20), average(50), average(200));
        }

        Plan candidate() { return candidate(null); }

        Plan candidate(CandidateTrace trace) {
            if (size < 60) return reject(trace, CandidateReason.NOT_ENOUGH_BARS);
            if (atr <= 0) return reject(trace, CandidateReason.NO_RANGE);
            if (average(20) <= average(50)) return reject(trace, CandidateReason.TREND);
            double support = Double.POSITIVE_INFINITY;
            double resistance = 0;
            for (int i = Math.max(0, size - 61); i < size - 1; i++) {
                support = Math.min(support, bars.get(i).low());
                resistance = Math.max(resistance, bars.get(i).high());
            }
            double entry = bars.get(size - 1).close();
            double stop = Math.min(support, entry - 2 * atr);
            if (entry <= support || entry >= resistance) {
                if (trace != null) trace.rejected = new RejectedRange(entry, support, resistance, stop, Double.NaN);
                return reject(trace, CandidateReason.PRICE_OUTSIDE_RANGE);
            }
            if (stop <= 0) {
                if (trace != null) trace.rejected = new RejectedRange(entry, support, resistance, stop, Double.NaN);
                return reject(trace, CandidateReason.INVALID_STOP);
            }
            double ratio = (resistance - entry) / (entry - stop);
            if (ratio < 2) {
                if (trace != null) trace.rejected = new RejectedRange(entry, support, resistance, stop, ratio);
                return reject(trace, CandidateReason.LOW_REWARD_TO_RISK);
            }
            if (trace != null) {
                trace.reason = CandidateReason.CANDIDATE;
                trace.support = support;
            }
            return new Plan(entry, stop, finite(entry + 2 * (entry - stop)), resistance);
        }
    }

    enum CandidateReason { NOT_ENOUGH_BARS, NO_RANGE, TREND, PRICE_OUTSIDE_RANGE,
        INVALID_STOP, LOW_REWARD_TO_RISK, CANDIDATE }

    private static final class CandidateTrace {
        CandidateReason reason;
        double support = Double.NaN;
        RejectedRange rejected;
    }

    private static Plan reject(CandidateTrace trace, CandidateReason reason) {
        if (trace != null) trace.reason = reason;
        return null;
    }

    // Diagnostic only: a rejected range is never a Plan or a position handoff.
    record RejectedRange(double entry, double support, double resistance, double stop, double ratio) {}
    record Analysis(Indicators indicators, Plan candidate, CandidateReason reason, double support, RejectedRange rejected) {
        Analysis(Indicators indicators, Plan candidate, CandidateReason reason, double support) {
            this(indicators, candidate, reason, support, null);
        }
    }

    static Analysis analyze(List<Bar> bars) {
        validate(bars);
        if (bars.size() <= PERIOD) throw new IllegalArgumentException("Au moins 15 séances sont nécessaires.");
        History history = new History(bars);
        for (Bar ignored : bars) history.advance();
        CandidateTrace trace = new CandidateTrace();
        Plan plan = history.candidate(trace);
        return new Analysis(history.indicators(), plan, trace.reason, trace.support, trace.rejected);
    }

    // A report may keep independently calculated indicators when the simulation
    // exceeds numeric range. Invalid input and programming errors still fail closed.
    static Backtest backtestForReport(List<Bar> bars, double capital, double risk, double fee) {
        try { return backtest(bars, capital, risk, fee); }
        catch (NumericRangeException unavailable) { return null; }
    }

    static Backtest backtest(List<Bar> bars, double capital, double risk, double fee) {
        validate(bars);
        if (bars.size() < 62 || !positive(capital) || !positive(risk) || risk > 1
                || !Double.isFinite(fee) || fee < 0 || fee >= .1) {
            throw new IllegalArgumentException("Paramètres de backtest invalides.");
        }
        History history = new History(bars);
        for (int i = 0; i < 60; i++) history.advance();
        double cash = capital;
        double equity = capital;
        double peak = capital;
        double drawdown = 0;
        List<Trade> trades = new ArrayList<>();
        List<Double> equityPath = new ArrayList<>();
        equityPath.add(capital);
        Position position = null;
        for (int i = 60; i < bars.size(); i++) {
            Bar bar = bars.get(i);
            if (position == null) {
                Plan plan = history.candidate();
                if (plan != null && plan.stop() < bar.open() && bar.open() < plan.target()
                        && (plan.target() - bar.open()) / (bar.open() - plan.stop()) >= 2) {
                    double units = Math.min(Math.floor(finite(cash * risk / (bar.open() - plan.stop()))),
                            Math.floor(finite(cash / (bar.open() * (1 + fee)))));
                    // All three engines use binary64 prices; do not simulate an inexact whole-unit count.
                    if (units < 0 || units > 9_007_199_254_740_991d) throw new NumericRangeException();
                    if (units > 0) {
                        double cost = finite(units * bar.open() * (1 + fee));
                        position = new Position(units, bar.open(), plan.stop(), plan.target(), cost, bar.date());
                        cash -= cost;
                    }
                }
            }
            if (position != null) {
                Exit exit = exit(position, bar);
                if (exit != null) {
                    double proceeds = finite(position.units() * exit.price() * (1 - fee));
                    cash = finite(cash + proceeds);
                    trades.add(new Trade(position.opened(), bar.date(), proceeds - position.cost(),
                            position.units(), position.entry(), exit.price(), exit.reason()));
                    position = null;
                }
            }
            equity = finite(cash + (position == null ? 0 : position.units() * bar.close() * (1 - fee)));
            equityPath.add(equity);
            peak = Math.max(peak, equity);
            drawdown = Math.max(drawdown, 1 - equity / peak);
            history.advance();
        }
        double benchmark = finite(bars.get(bars.size() - 1).close() / bars.get(60).open()
                * (1 - fee) / (1 + fee) - 1);
        OpenTrade finalTrade = null;
        if (position != null) {
            Bar last = bars.get(bars.size() - 1);
            // Use the very same liquidation estimate as the existing equity path.
            double netValue = position.units() * last.close() * (1 - fee);
            finalTrade = new OpenTrade(position.opened(), last.date(), position.units(), position.entry(),
                    position.stop(), position.target(), last.close(), netValue, netValue - position.cost());
        }
        return new Backtest(finite(equity / capital - 1), benchmark, finite(drawdown), Collections.unmodifiableList(trades),
                position != null, bars.size() - 60, Collections.unmodifiableList(equityPath), finalTrade);
    }

    private static Exit exit(Position position, Bar bar) {
        if (bar.open() <= position.stop()) return new Exit(bar.open(), ExitReason.STOP_GAP);
        if (bar.open() >= position.target()) return new Exit(position.target(), ExitReason.TARGET_GAP);
        if (bar.low() <= position.stop()) return new Exit(position.stop(), ExitReason.STOP);
        if (bar.high() >= position.target()) return new Exit(position.target(), ExitReason.TARGET);
        return null;
    }
}
