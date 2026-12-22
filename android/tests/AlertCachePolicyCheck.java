package org.orion.radar;

import java.time.Instant;

final class AlertCachePolicyCheck {
    private static int checks;
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Check " + (checks + 1));
        checks++;
    }
    private static void rejected(Runnable action) {
        boolean refused = false;
        try { action.run(); } catch (IllegalArgumentException expected) { refused = true; }
        check(refused);
    }
    public static void main(String[] args) {
        Instant saved = Instant.parse("2026-12-16T10:00:00Z");
        Instant older = saved.minusSeconds(1), newer = saved.plusSeconds(1);
        for (Object bad : new Object[] {null, "", "broken", 42, true}) {
            check(!AlertPolicy.notOlder(older, bad, saved));
            check(AlertPolicy.notOlder(saved, bad, saved));
            check(AlertPolicy.notOlder(newer, bad, saved));
            check(AlertPolicy.notOlder(older, bad, null));
        }
        check(!AlertPolicy.notOlder(older, saved.toString(), null));
        check(!AlertPolicy.notOlder(saved, newer.toString(), older));
        check(!AlertPolicy.notOlder(saved, older.toString(), newer));
        check(AlertPolicy.notOlder(newer, saved.toString(), saved));
        check(!AlertPolicy.notOlder(null, null, null));
        check(!AlertPolicy.hasRefreshError(null));
        check(!AlertPolicy.hasRefreshError(""));
        check(AlertPolicy.hasRefreshError("fetch"));
        check(AlertPolicy.hasRefreshError(42));
        check(AlertPolicy.hasRefreshError(false));
        AlertPolicy.requireSchema(1);
        AlertPolicy.requireSchema(1L);
        for (Object invalid : new Object[]{null, true, "1", 1.0, 1.5, 0, 2, Long.MAX_VALUE}) {
            rejected(() -> AlertPolicy.requireSchema(invalid));
        }
        check(AlertPolicy.requiredText("fixture").equals("fixture"));
        for (Object invalid : new Object[]{null, true, 1, 1.0, java.util.List.of(), java.util.Map.of()}) {
            rejected(() -> AlertPolicy.requiredText(invalid));
        }
        System.out.println("Alert cache policy: " + checks + " checks passed");
    }
}
