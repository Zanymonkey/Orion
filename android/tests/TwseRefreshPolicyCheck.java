package org.orion.radar;

import java.time.LocalDate;

final class TwseRefreshPolicyCheck {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("TWSE refresh policy");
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
        System.out.println("TWSE refresh policy: 12 checks passed");
    }
}
