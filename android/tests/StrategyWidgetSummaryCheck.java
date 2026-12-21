package org.orion.radar;

import java.time.LocalDate;

final class StrategyWidgetSummaryCheck {
    private static int checks;
    private static void check(boolean value) {
        if (!value) throw new AssertionError("Check " + (checks + 1));
        checks++;
    }
    public static void main(String[] args) {
        LocalDate today = LocalDate.of(2026, 12, 14);
        String candidate = StrategyWidgetSummary.snapshot(today, today, true, 60, true);
        String none = StrategyWidgetSummary.snapshot(today.minusDays(7), today, true, 61, false);
        check(candidate.equals("2026-12-14|candidate"));
        check(none.equals("2026-12-07|none"));
        check(StrategyWidgetSummary.snapshot(today, today, false, 60, true).isEmpty());
        check(StrategyWidgetSummary.snapshot(today, today, true, 59, true).isEmpty());
        check(StrategyWidgetSummary.snapshot(today.plusDays(1), today, true, 60, true).isEmpty());
        check(StrategyWidgetSummary.snapshot(today.minusDays(8), today, true, 60, true).isEmpty());
        check(StrategyWidgetSummary.render(candidate, today).contains("Candidat technique expérimental"));
        check(StrategyWidgetSummary.render(none, today).contains("Aucun candidat technique"));
        check(StrategyWidgetSummary.render(none, today.plusDays(1)).contains("périmée"));
        check(!StrategyWidgetSummary.render(candidate, today.plusDays(8)).contains("Candidat technique"));
        check(StrategyWidgetSummary.render(candidate, today.minusDays(1)).equals(StrategyWidgetSummary.EMPTY));
        check(StrategyWidgetSummary.render("2026-02-31|candidate", today).equals(StrategyWidgetSummary.EMPTY));
        check(StrategyWidgetSummary.render("2026-12-14|private symbol", today).equals(StrategyWidgetSummary.EMPTY));
        check(StrategyWidgetSummary.render("", today).equals(StrategyWidgetSummary.EMPTY));
        check(StrategyWidgetSummary.render(null, today).equals(StrategyWidgetSummary.EMPTY));
        check(StrategyWidgetSummary.render("0000-12-31|candidate", today).equals(StrategyWidgetSummary.EMPTY));
        check(StrategyWidgetSummary.snapshot(LocalDate.of(0, 12, 31), LocalDate.of(1, 1, 1), true, 60, true).isEmpty());
        for (int year : new int[]{-1, 0, 10000}) {
            LocalDate invalid = LocalDate.of(year, 1, 1);
            check(StrategyWidgetSummary.snapshot(invalid, invalid, true, 60, true).isEmpty());
            check(StrategyWidgetSummary.render(candidate, invalid).equals(StrategyWidgetSummary.EMPTY));
        }
        check(StrategyWidgetSummary.shareEligible(candidate, today));
        check(StrategyWidgetSummary.shareEligible(none, today));
        check(!StrategyWidgetSummary.shareEligible(none, today.plusDays(1)));
        check(!StrategyWidgetSummary.shareEligible(candidate, today.minusDays(1)));
        check(!StrategyWidgetSummary.shareEligible(candidate, null));
        check(!StrategyWidgetSummary.shareEligible(candidate, LocalDate.of(10000, 1, 1)));
        check(!StrategyWidgetSummary.shareEligible("0000-12-31|candidate", LocalDate.of(1, 1, 1)));
        check(!StrategyWidgetSummary.shareEligible("2026-02-31|candidate", today));
        check(!StrategyWidgetSummary.shareEligible("2026-12-14|private", today));
        check(!StrategyWidgetSummary.shareEligible("", today));
        check(!StrategyWidgetSummary.shareEligible(null, today));
        System.out.println("Strategy widget: " + checks + " checks passed");
    }
}
