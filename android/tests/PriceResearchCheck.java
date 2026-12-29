package org.orion.radar;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

public final class PriceResearchCheck {
    public static void main(String[] args) {
        List<PriceResearch.Bar> bars = new ArrayList<>();
        try (Scanner input = new Scanner(System.in)) {
            while (input.hasNextLine()) {
                String[] row = input.nextLine().split(",");
                bars.add(new PriceResearch.Bar(LocalDate.parse(row[0]), Double.parseDouble(row[1]),
                        Double.parseDouble(row[2]), Double.parseDouble(row[3]), Double.parseDouble(row[4])));
            }
        }
        PriceResearch.Analysis analysis = PriceResearch.analyze(bars);
        PriceResearch.Indicators values = analysis.indicators();
        System.out.println(values.atr() + "," + values.rsi() + "," + values.sma20() + ","
                + values.sma50() + "," + values.sma200());
        PriceResearch.Plan plan = analysis.candidate();
        System.out.println(plan == null ? "-" : plan.entry() + "," + plan.stop() + ","
                + plan.target() + "," + plan.resistance());
        if (bars.size() >= 62) {
            double fee = Double.parseDouble(args[0]);
            PriceResearch.Backtest test = PriceResearch.backtest(bars, 10_000, .01, fee);
            System.out.println(test.performance() + "," + test.benchmark() + "," + test.drawdown()
                    + "," + test.openPosition() + "," + test.observations());
            BacktestRisk.Metrics risk = BacktestRisk.calculate(test.equityPath());
            if (risk == null) throw new AssertionError("Missing risk metrics");
            System.out.println(risk.volatility() + "," + risk.sharpe() + "," + risk.sortino() + "," + risk.downside());
            StringBuilder equity = new StringBuilder();
            for (double value : test.equityPath()) {
                if (equity.length() > 0) equity.append(',');
                equity.append(value);
            }
            System.out.println(equity);
            List<Double> pnls = new ArrayList<>();
            for (PriceResearch.Trade trade : test.trades()) pnls.add(trade.pnl());
            BacktestRisk.ClosedTrades closed = BacktestRisk.closedTrades(pnls);
            if (closed == null) throw new AssertionError("Missing closed trade metrics");
            System.out.println(closed.wins() + "," + closed.losses() + "," + closed.flat() + ","
                    + closed.netPnl() + "," + closed.winRate() + "," + closed.profitFactor());
            PriceResearch.OpenTrade mark = test.finalTrade();
            System.out.println(mark == null ? "-" : mark.opened() + "," + mark.marked()
                    + "," + mark.units() + "," + mark.entry() + "," + mark.stop()
                    + "," + mark.target() + "," + mark.lastClose() + "," + mark.netValue() + "," + mark.netPnl());
            for (PriceResearch.Trade trade : test.trades()) {
                System.out.println(trade.opened() + "," + trade.closed() + "," + trade.pnl()
                        + "," + trade.units() + "," + trade.entry() + "," + trade.exit() + "," + trade.reason());
            }
        }
    }
}
