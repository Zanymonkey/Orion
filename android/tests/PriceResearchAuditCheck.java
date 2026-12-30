package org.orion.radar;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class PriceResearchAuditCheck {
    private static void check(boolean ok, String why) { if (!ok) throw new AssertionError(why); }

    private static List<PriceResearch.Bar> history(int n, int slope, boolean wideResistance) {
        var bars = new ArrayList<PriceResearch.Bar>();
        LocalDate start = LocalDate.of(2026, 1, 1);
        for (int i = 0; i < n; i++) {
            double mid = 100 + slope * i / 5.0;
            bars.add(new PriceResearch.Bar(start.plusDays(i), mid,
                    wideResistance && i == 5 ? 250 : mid + 1, mid - 1, mid));
        }
        return bars;
    }

    private static void execution(double[] first, double[] last, PriceResearch.ExitReason expected,
                                  String reasonLabel) {
        var bars = new ArrayList<PriceResearch.Bar>();
        LocalDate start = LocalDate.of(2025, 1, 1);
        for (int i = 0; i < 60; i++) {
            double mid = 100 + i * .1;
            bars.add(new PriceResearch.Bar(start.plusDays(i), mid, i == 0 ? 150 : mid + 1, mid - 1, mid));
        }
        var plan = PriceResearch.analyze(bars).candidate();
        check(plan != null, "Execution fixture has a genuine candidate");
        bars.add(new PriceResearch.Bar(start.plusDays(60), first[0], first[1], first[2], first[3]));
        bars.add(new PriceResearch.Bar(start.plusDays(61), last[0], last[1], last[2], last[3]));
        for (double fee : new double[]{0, .001}) {
            var result = PriceResearch.backtest(bars, 10_000, .01, fee);
            check(result.trades().size() == 1, "Exactly one simulated closed trade");
            var trade = result.trades().get(0);
            var mark = result.finalTrade();
            // The same-day stop fixture legitimately re-enters on the next bar.
            // A closed trade and a DIFFERENT final open trade may coexist.
            if (expected == PriceResearch.ExitReason.STOP) {
                check(result.openPosition() && mark != null
                        && trade.closed().equals(start.plusDays(60))
                        && mark.opened().isAfter(trade.closed())
                        && mark.opened().equals(start.plusDays(61))
                        && mark.marked().equals(start.plusDays(61))
                        && mark.units() == 9 && mark.entry() == 110 && mark.lastClose() == 110
                        && mark.stop() == 99 && mark.target() == 132,
                        "Same-day stop followed by a distinct next-session open trade");
                double newCost = mark.units() * mark.entry() * (1 + fee);
                double newValue = mark.units() * mark.lastClose() * (1 - fee);
                check(mark.netValue() == newValue && mark.netPnl() == newValue - newCost
                        && Math.abs(result.equityPath().get(result.equityPath().size() - 1)
                            - (10_000 + trade.pnl() - newCost + newValue)) < 1e-10,
                        "Final open mark reconciles with the earlier realized PnL and both fees");
                check(PriceResearchAudit.describeFinalTrade(mark, "EUR").contains("Non réalisé"),
                        "Re-entry is displayed as unrealized, not as the closed trade");
            } else {
                check(!result.openPosition() && mark == null
                        && PriceResearchAudit.describeFinalTrade(mark, "EUR").isEmpty(),
                        "Closed-only fixture has no phantom final open mark");
            }
            double exit = switch (expected) {
                case STOP_GAP -> last[0];
                case TARGET_GAP, TARGET -> plan.target();
                case STOP -> plan.stop();
            };
            check(trade.reason() == expected && trade.entry() == first[0] && trade.exit() == exit
                    && trade.units() == 14, "Execution reflects actual fill and whole-unit quantity");
            double net = trade.units() * exit * (1 - fee) - trade.units() * first[0] * (1 + fee);
            check(Math.abs(trade.pnl() - net) < 1e-10, "Net PnL still includes both fees");
            String ledger = PriceResearchAudit.describeClosedTrades(result.trades(), "EUR");
            check(ledger.contains(reasonLabel) && ledger.contains("Quantité : 14")
                    && ledger.contains("Entrée : " + PriceResearchAudit.price(first[0]) + " EUR")
                    && ledger.contains("Sortie : " + PriceResearchAudit.price(exit) + " EUR"),
                    "Report shows exact execution details and reason");
        }
    }

    private static void finalOpenTrade() {
        var bars = new ArrayList<PriceResearch.Bar>();
        LocalDate start = LocalDate.of(2025, 1, 1);
        for (int i = 0; i < 60; i++) {
            double mid = 100 + i * .1;
            bars.add(new PriceResearch.Bar(start.plusDays(i), mid, i == 0 ? 150 : mid + 1, mid - 1, mid));
        }
        var plan = PriceResearch.analyze(bars).candidate();
        check(plan != null, "Open position fixture has a genuine candidate");
        bars.add(new PriceResearch.Bar(start.plusDays(60), 105.9, 107, 104, 106));
        bars.add(new PriceResearch.Bar(start.plusDays(61), 106, 107, 104, 106.5));
        for (double fee : new double[]{0, .001}) {
            var result = PriceResearch.backtest(bars, 10_000, .01, fee);
            var mark = result.finalTrade();
            check(result.openPosition() && mark != null && result.trades().isEmpty(),
                    "Open trade stays separate from closed ledger");
            check(mark.opened().equals(start.plusDays(60)) && mark.marked().equals(start.plusDays(61))
                    && mark.units() == 14 && mark.entry() == 105.9 && mark.lastClose() == 106.5
                    && mark.stop() == plan.stop() && mark.target() == plan.target(),
                    "Historical mark retains execution, dates and original thresholds");
            double cost = mark.units() * mark.entry() * (1 + fee);
            double value = mark.units() * mark.lastClose() * (1 - fee);
            check(mark.netValue() == value && mark.netPnl() == value - cost
                    && Math.abs(result.equityPath().get(result.equityPath().size() - 1)
                        - (10_000 - cost + value)) < 1e-10,
                    "Open mark reconciles with existing simulated equity and both fees");
            String report = PriceResearchAudit.describeFinalTrade(mark, "EUR");
            check(report.contains("2025-03-02") && report.contains("2025-03-03")
                    && report.contains("Quantité : 14")
                    && report.contains("Dernière clôture importée : 106,5 EUR")
                    && report.contains("Résultat latent simulé : " + PriceResearchAudit.price(mark.netPnl()) + " EUR")
                    && report.contains("Non réalisé") && report.contains("aucune cotation actuelle"),
                    "Open mark is explicit, dated, and not an order");
        }
        var flat = PriceResearch.backtest(history(62, 0, false), 10_000, .01, .001);
        check(!flat.openPosition() && flat.finalTrade() == null, "No phantom open mark without trades");
    }

    public static void main(String[] args) {
        check(PriceResearchAudit.describeBenchmark(.10, .05).contains("5,00 points de pourcentage"), "Positive gap");
        check(PriceResearchAudit.describeBenchmark(.05, .10).contains("-5,00 points de pourcentage"), "Negative gap");
        check(PriceResearchAudit.describeBenchmark(.05, .05).contains("0,00 points de pourcentage"), "Equal returns");
        check(PriceResearchAudit.describeBenchmark(Double.MAX_VALUE, -Double.MAX_VALUE).contains("indisponible"), "Overflow gap unavailable");
        check(PriceResearchAudit.describeBenchmark(Double.NaN, 0).contains("indisponible"), "Invalid return unavailable");
        check(PriceResearchAudit.describeBenchmark(1e-12, 0).contains("1E-10 points de pourcentage"), "Small gap remains visible");
        check(PriceResearchAudit.describeBenchmark(0, 0).contains("fractions admises"), "Fractional benchmark disclosed");
        check(PriceResearchAudit.describeBenchmark(0, 0).contains("unités entières"), "Strategy whole units disclosed");
        var valid = PriceResearch.analyze(history(65, 1, true));
        check(valid.reason() == PriceResearch.CandidateReason.CANDIDATE && valid.candidate() != null,
                "Positive fixture genuinely has a candidate");
        var plan = valid.candidate();
        check(PriceResearchAudit.currentCandidate(true, 0, valid) == plan
                        && PriceResearchAudit.currentCandidate(true, 7, valid) == plan,
                "Same plan across accepted freshness boundaries");
        for (long day : new long[]{-1, 8, 200}) {
            check(PriceResearchAudit.currentCandidate(true, day, valid) == null, "Date outside current signal window");
            check(!PriceResearchAudit.describe(true, day, valid).contains("Stop ="), "No old/future plan values displayed");
        }
        check(PriceResearchAudit.currentCandidate(false, 0, valid) == null, "No current plan for raw history");
        check(PriceResearchAudit.describe(false, 0, valid).contains("description seulement")
                        && !PriceResearchAudit.describe(false, 0, valid).contains("Stop ="), "No hidden raw plan");
        check(PriceResearchAudit.describe(true, 8, valid).contains("backtest éventuel reste historique"),
                "Stale plan distinguished from historical backtest");
        check(PriceResearchAudit.describe(true, -1, valid).contains("futur"), "Separate future reason");
        var shortHistory = PriceResearch.analyze(history(59, 1, false));
        check(shortHistory.reason() == PriceResearch.CandidateReason.NOT_ENOUGH_BARS
                        && PriceResearchAudit.describe(true, 7, shortHistory).contains("60 séances"),
                "Minimum observations explained");
        var flat = PriceResearch.analyze(history(65, 0, false));
        check(flat.reason() == PriceResearch.CandidateReason.TREND
                        && PriceResearchAudit.describe(true, 0, flat).contains("moyenne mobile"),
                "Fresh adjusted history without a pattern is not stale or unadjusted");
        check(PriceResearchAudit.describe(true, 0, flat).contains("MM20 : 100 · MM50 : 100"),
                "Trend rejection exposes the observed moving averages");
        var low = PriceResearch.analyze(history(65, 1, false));
        check(low.reason() == PriceResearch.CandidateReason.LOW_REWARD_TO_RISK
                && low.candidate() == null && low.rejected() != null, "Low-ratio fixture is genuinely rejected");
        var rejected = low.rejected();
        check(rejected.ratio() == (rejected.resistance() - rejected.entry()) / (rejected.entry() - rejected.stop())
                && rejected.ratio() < 2, "Trace contains the exact rejected comparison");
        String rejectedText = PriceResearchAudit.describe(true, 0, low);
        check(rejectedText.contains("Ratio du filtre rejeté : " + PriceResearchAudit.price(rejected.ratio()))
                && rejectedText.contains("minimum 2") && rejectedText.contains("aucune entrée ni seuil proposé")
                && !rejectedText.contains("Objectif ="), "Diagnostic is explicit and not a candidate");
        var outsideBars = history(65, 1, false);
        var last = outsideBars.get(64);
        outsideBars.set(64, new PriceResearch.Bar(last.date(), 180, 181, 179, 180));
        var outside = PriceResearch.analyze(outsideBars);
        check(outside.reason() == PriceResearch.CandidateReason.PRICE_OUTSIDE_RANGE && outside.candidate() == null
                && PriceResearchAudit.describe(true, 0, outside).contains("Clôture observée : 180")
                && !PriceResearchAudit.describe(true, 0, outside).contains("Ratio du filtre rejeté"),
                "Outside-range rejection does not pretend the later ratio gate was evaluated");
        var invalidBars = history(65, 1, false);
        var prior = invalidBars.get(63);
        invalidBars.set(63, new PriceResearch.Bar(prior.date(), prior.open(), 10000, prior.low(), prior.close()));
        var invalidStop = PriceResearch.analyze(invalidBars);
        check(invalidStop.reason() == PriceResearch.CandidateReason.INVALID_STOP && invalidStop.candidate() == null
                && invalidStop.rejected().stop() <= 0
                && PriceResearchAudit.describe(true, 0, invalidStop).contains("Valeur du stop rejeté : ")
                && !PriceResearchAudit.describe(true, 0, invalidStop).contains("Ratio du filtre rejeté"),
                "Invalid stop is diagnostic only");
        for (var refusal : List.of(low, outside, invalidStop)) {
            check(PriceResearchAudit.currentCandidate(true, 0, refusal) == null, "No handoff for a rejected filter");
            check(!PriceResearchAudit.describe(false, 0, refusal).contains("Calcul rejeté")
                    && !PriceResearchAudit.describe(true, 8, refusal).contains("Calcul rejeté")
                    && !PriceResearchAudit.describe(true, -1, refusal).contains("Calcul rejeté"),
                    "Raw, stale and future histories suppress current diagnostic levels");
        }
        check(valid.rejected() == null, "Accepted plan has no rejection trace");
        String explanation = PriceResearchAudit.describe(true, 0, valid);
        for (double value : new double[]{plan.entry(), plan.stop(), plan.target(), plan.resistance(), valid.support(),
                valid.indicators().atr()}) {
            check(explanation.contains(PriceResearchAudit.price(value)), "Audit reflects exact plan and indicators");
        }
        check(plan.stop() == Math.min(valid.support(), plan.entry() - 2 * valid.indicators().atr())
                        && plan.target() == plan.entry() + 2 * (plan.entry() - plan.stop()),
                "Audit formulas reflect original engine");
        check(explanation.contains("pas une preuve d’exactitude") && explanation.contains("pas un ordre"),
                "No assertion of provider validation or investment instruction");
        check(explanation.contains("minimum(support, entrée − 2 × ATR)")
                        && explanation.contains(PriceResearchAudit.describeRisk(plan)),
                "Unambiguous stop formula and same risk distance in audit");
        check(PriceResearchAudit.describeRisk(new PriceResearch.Plan(100, 95, 110, 120))
                        .contains("5 par unité (5 %"), "Risk distance in price units and percentage");
        check(PriceResearchAudit.describeRisk(new PriceResearch.Plan(0.00001, 0.0000099, 0.0000102, 0.000011))
                        .contains(" % de l’entrée"), "Small price risk remains expressible");
        check(PriceResearchAudit.describeRisk(new PriceResearch.Plan(Double.MAX_VALUE, Double.MAX_VALUE / 2,
                        Double.MAX_VALUE, Double.MAX_VALUE)).contains("50 %"), "Divide before scaling to avoid overflow");
        check(PriceResearchAudit.describeRisk(new PriceResearch.Plan(100, 100, 110, 120))
                        .contains("indisponible"), "Zero distance unavailable");
        check(PriceResearchAudit.describeRisk(new PriceResearch.Plan(Double.NaN, 5, 10, 15))
                        .contains("indisponible"), "Nonfinite entry unavailable");
        check(PriceResearchAudit.describeRisk(plan).contains("hors frais et écarts d’exécution"),
                "No guaranteed maximum loss");
        check(!PriceResearchAudit.describe(true, 8, valid).contains("Distance au stop")
                        && !PriceResearchAudit.describe(false, 0, valid).contains("Distance au stop"),
                "No current risk distance from stale or raw series");
        String reward = PriceResearchAudit.describeRisk(new PriceResearch.Plan(100, 95, 110, 120));
        check(reward.contains("Distance à l’objectif : 10 par unité")
                && reward.contains("Rapport gain/risque brut : 2 ("), "Exact theoretical reward and reward/risk");
        for (double target : new double[]{100, 90, Double.NaN, Double.POSITIVE_INFINITY}) {
            String invalid = PriceResearchAudit.describeRisk(new PriceResearch.Plan(100, 95, target, 120));
            check(invalid.contains("Distance au stop : 5") && invalid.contains("Rapport gain/risque brut indisponible")
                    && !invalid.contains("Distance à l’objectif"), "Invalid target preserves independently valid stop");
        }
        check(PriceResearchAudit.describeRisk(new PriceResearch.Plan(Double.MIN_VALUE * 2, Double.MIN_VALUE,
                        Double.MAX_VALUE, Double.MAX_VALUE)).contains("Rapport gain/risque brut indisponible"),
                "Unrepresentable ratio is not displayed as a number");
        check(!PriceResearchAudit.describe(true, 8, valid).contains("Rapport gain/risque")
                        && !PriceResearchAudit.describe(false, 0, valid).contains("Rapport gain/risque"),
                "No current reward ratio for stale or raw histories");
        check(reward.contains("Marge jusqu’à la résistance : 20 par unité (4 fois")
                && reward.contains("Seuil du filtre : 2"), "Observed resistance headroom differs from theoretical target");
        check(PriceResearchAudit.describeResistance(new PriceResearch.Plan(100, 95, 110, 110))
                .contains("10 par unité (2 fois"), "Filter boundary");
        check(PriceResearchAudit.describeResistance(new PriceResearch.Plan(100, 95, 110, 107))
                .contains("7 par unité (1,4 fois"), "Helper does not invent a passing ratio");
        check(PriceResearchAudit.describeRisk(new PriceResearch.Plan(100, 95, Double.NaN, 120))
                .contains("4 fois"), "Independent resistance remains available when target is invalid");
        for (double resistance : new double[]{90, 100, Double.NaN, Double.POSITIVE_INFINITY}) {
            check(PriceResearchAudit.describeResistance(new PriceResearch.Plan(100, 95, 110, resistance))
                    .contains("indisponible"), "Invalid resistance unavailable");
        }
        check(PriceResearchAudit.describeResistance(new PriceResearch.Plan(100, 100, 110, 120))
                .contains("indisponible"), "Zero risk unavailable");
        check(PriceResearchAudit.describeResistance(new PriceResearch.Plan(100, 0, 110, 120))
                .contains("indisponible"), "Nonpositive stop unavailable");
        check(PriceResearchAudit.describeResistance(new PriceResearch.Plan(Double.MIN_VALUE * 2,
                Double.MIN_VALUE, 1, Double.MAX_VALUE)).contains("indisponible"), "Overflow unavailable");
        check(!PriceResearchAudit.describe(true, 8, valid).contains("Marge jusqu’à la résistance")
                && !PriceResearchAudit.describe(false, 0, valid).contains("Marge jusqu’à la résistance"),
                "No current resistance margin for stale or raw histories");
        LocalDate day = LocalDate.of(2025, 1, 1);
        check(PriceResearchAudit.describeClosedTrades(List.of(), "EUR").contains("aucun trade clôturé"), "Empty ledger");
        var single = List.of(new PriceResearch.Trade(day, day, -1.25, 1, 100, 98.75, PriceResearch.ExitReason.STOP));
        String one = PriceResearchAudit.describeClosedTrades(single, "TWD");
        check(one.contains("1 / 1") && one.contains("2025-01-01 → 2025-01-01 : -1,25 TWD")
                && !one.contains("non affichés"), "Single closed trade, exact PnL and currency");
        var trades = new ArrayList<PriceResearch.Trade>();
        for (int i = 0; i < 12; i++) trades.add(new PriceResearch.Trade(day.plusDays(i), day.plusDays(i), i - 2.0, 1, 100, 98 + i, PriceResearch.ExitReason.TARGET));
        String ledger = PriceResearchAudit.describeClosedTrades(trades, "EUR");
        check(ledger.contains("10 / 12") && ledger.contains("Trades plus anciens non affichés : 2"), "Bounded ledger");
        check(ledger.contains("2025-01-03 → 2025-01-03 : 0 EUR") && !ledger.contains("2025-01-02")
                && !ledger.contains("2025-01-01"), "Only latest ten, including flat trade");
        check(ledger.indexOf("2025-01-12") < ledger.indexOf("2025-01-03") && ledger.contains("frais inclus"), "Newest first, net PnL");
        check(trades.size() == 12 && trades.get(0).opened().equals(day), "No mutation of engine results");
        execution(new double[]{105.9, 125, 98, 110}, new double[]{110, 111, 109, 110},
                PriceResearch.ExitReason.STOP, "Stop touché en séance");
        execution(new double[]{105.9, 125, 105, 120}, new double[]{120, 121, 119, 120},
                PriceResearch.ExitReason.TARGET, "Objectif touché en séance");
        execution(new double[]{105.9, 107, 104, 106}, new double[]{90, 92, 89, 91},
                PriceResearch.ExitReason.STOP_GAP, "Stop franchi à l’ouverture");
        execution(new double[]{105.9, 107, 104, 106}, new double[]{130, 131, 129, 130},
                PriceResearch.ExitReason.TARGET_GAP, "Objectif franchi à l’ouverture");
        finalOpenTrade();
        System.out.println("ORION_LOCAL_AUDIT_OK");
    }
}
