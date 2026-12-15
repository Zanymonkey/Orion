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

    public static void main(String[] args) {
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
        System.out.println("ORION_LOCAL_AUDIT_OK");
    }
}
