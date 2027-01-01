package org.orion.radar;

import java.time.LocalDate;

final class TwseRefreshPolicyCheck {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("TWSE refresh policy");
    }
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
    public static void main(String[] args) {
        LocalDate today = LocalDate.of(2026, 12, 14);
        LocalDate old = today.minusDays(5);
        check(TwseRefreshPolicy.eligible("XTAI:2330", "TWD", true));
        check(!TwseRefreshPolicy.eligible("XTAI:2330", "USD", true));
        check(!TwseRefreshPolicy.eligible("XTAI:2331", "TWD", true));
        check(!TwseRefreshPolicy.eligible("XTAI:2330", "TWD", false));
        check(!TwseRefreshPolicy.eligible(null, null, true));
        check(TwseRefreshPolicy.newer(old, today, today));
        check(TwseRefreshPolicy.newer(old, today.minusDays(4), today));
        check(!TwseRefreshPolicy.newer(old, old, today));
        check(!TwseRefreshPolicy.newer(old, old.minusDays(1), today));
        check(!TwseRefreshPolicy.newer(old, today.plusDays(1), today));
        check(!TwseRefreshPolicy.newer(old.minusDays(1), old, today));
        check(!TwseRefreshPolicy.newer(null, today, today));
        var pre = LocalDate.of(2026, 12, 9);
        var exDate = LocalDate.of(2026, 12, 10);
        var prior = LocalDate.of(2026, 12, 11);
        var next = LocalDate.of(2026, 12, 14);
        var coverage = new TwseRefreshPolicy.VerifiedActions("XTAI:2330", "TWD", exDate, next, java.util.Collections.singletonList(exDate));
        check(decide(prior, next, pre, coverage, true) == TwseRefreshPolicy.ThresholdDecision.REVIEW_CORPORATE_ACTION,
                "Ex-date after confirmed basis requires review");
        check(decide(prior, next, exDate, coverage, true) == TwseRefreshPolicy.ThresholdDecision.COMPARABLE,
                "Basis confirmed on the ex session already includes event");
        check(decide(prior, next, prior, coverage, true) == TwseRefreshPolicy.ThresholdDecision.COMPARABLE,
                "Basis confirmed after event does not pause twice");
        check(decide(prior, next, pre, null, true) == TwseRefreshPolicy.ThresholdDecision.COVERAGE_UNKNOWN,
                "Source unavailable is not evidence of no event");
        var incomplete = new TwseRefreshPolicy.VerifiedActions("XTAI:2330", "TWD", prior, next, java.util.Collections.emptyList());
        check(decide(prior, next, pre, incomplete, true) == TwseRefreshPolicy.ThresholdDecision.COVERAGE_UNKNOWN,
                "Partial empty feed is not evidence of no event");
        check(decide(prior, next, null, coverage, true) == TwseRefreshPolicy.ThresholdDecision.CONFIRM_BASIS,
                "Older positions remain unconfirmed");
        check(decide(prior, next, pre, coverage, false) == TwseRefreshPolicy.ThresholdDecision.NOT_ELIGIBLE,
                "Display-only fallback never enters the policy");
        check(decide(next, next, pre, coverage, true) == TwseRefreshPolicy.ThresholdDecision.NOT_ELIGIBLE,
                "Duplicate session never enters the policy");
        // The date contract must agree with the position and quote validators.
        LocalDate zero = LocalDate.of(0, 12, 31), far = LocalDate.of(10000, 1, 2);
        check(!TwseRefreshPolicy.newer(zero, today, today), "Invalid previous date");
        check(!TwseRefreshPolicy.newer(zero.minusDays(1), zero, LocalDate.of(1, 1, 1)), "Invalid next date");
        check(!TwseRefreshPolicy.newer(far.minusDays(2), far.minusDays(1), far), "Invalid clock");
        check(!TwseRefreshPolicy.newer(LocalDate.MIN, LocalDate.MIN.plusDays(1), LocalDate.MIN.plusDays(2)), "Extreme dates");
        check(TwseRefreshPolicy.newer(LocalDate.of(1, 1, 1), LocalDate.of(1, 1, 2), LocalDate.of(1, 1, 2)), "Valid lower boundary");
        check(TwseRefreshPolicy.newer(LocalDate.of(9999, 12, 30), LocalDate.of(9999, 12, 31), LocalDate.of(9999, 12, 31)), "Valid upper boundary");
        check(decide(prior, next, zero, coverage, true) == TwseRefreshPolicy.ThresholdDecision.CONFIRM_BASIS, "Invalid basis");
        rejectCoverage(zero, next, java.util.List.of());
        rejectCoverage(pre, far, java.util.List.of());
        rejectCoverage(pre, next, java.util.List.of(zero));
        var otherSecurity = new TwseRefreshPolicy.VerifiedActions("XTAI:2317", "TWD", exDate, next, java.util.List.of());
        check(decide(prior, next, pre, otherSecurity, true) == TwseRefreshPolicy.ThresholdDecision.COVERAGE_UNKNOWN,
                "Empty coverage for another security must not authorize a threshold");
        var otherCurrency = new TwseRefreshPolicy.VerifiedActions("XTAI:2330", "USD", exDate, next, java.util.List.of());
        check(decide(prior, next, pre, otherCurrency, true) == TwseRefreshPolicy.ThresholdDecision.COVERAGE_UNKNOWN,
                "Coverage in another currency must not authorize a threshold");
        System.out.println("TWSE refresh policy: 32 checks passed");
    }
    private static void rejectCoverage(LocalDate from, LocalDate through, java.util.List<LocalDate> events) {
        try {
            new TwseRefreshPolicy.VerifiedActions("XTAI:2330", "TWD", from, through, events);
            throw new AssertionError("Invalid coverage accepted");
        } catch (IllegalArgumentException expected) { }
    }
    private static TwseRefreshPolicy.ThresholdDecision decide(LocalDate previous, LocalDate next, LocalDate basis,
            TwseRefreshPolicy.VerifiedActions coverage, boolean primary) {
        return TwseRefreshPolicy.thresholdDecision("XTAI:2330", "TWD", primary, previous, next, next, basis, coverage);
    }
}
