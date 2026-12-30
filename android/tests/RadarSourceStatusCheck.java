package org.orion.radar;

import java.time.Instant;

final class RadarSourceStatusCheck {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        Instant now = Instant.parse("2026-12-14T20:00:00Z");
        Instant checked = now.minusSeconds(60);
        String old = now.minusSeconds(10801).toString();
        check(RadarSourceStatus.lastSuccess(true, old, checked).equals(checked.toString()));
        check(RadarSourceStatus.lastSuccess(false, old, checked).equals(old));
        check(RadarSourceStatus.lastSuccess(false, now.toString(), checked).isEmpty());
        check(RadarSourceStatus.lastSuccess(false, "invalid", checked).isEmpty());
        check(RadarSourceStatus.line("A", false, old, checked, now).contains("en échec au contrôle"));
        check(RadarSourceStatus.line("A", false, old, checked, now).contains("périmée"));
        check(!RadarSourceStatus.line("B", true, old, checked, now).contains("périmée"));
        check(RadarSourceStatus.line("C", true, "", now.minusSeconds(10800), now).endsWith("Z"));
        check(RadarSourceStatus.line("C", true, "", now.minusSeconds(10801), now).contains("périmée"));
        check(RadarSourceStatus.line("D", false, "", checked, now).contains("inconnue"));
        check(RadarSourceStatus.line("D", true, "", now.plusSeconds(301), now).contains("invalide"));
        check(RadarSourceStatus.line("A\nB", true, "", checked, now).startsWith("A B"));
        check(RadarSourceStatus.line("\n", true, "", checked, now).startsWith("Source sans nom"));
        check(RadarSourceStatus.line("a".repeat(119) + "😀b", true, "", checked, now).startsWith("a".repeat(119) + "…"));
        check(RadarSourceStatus.cacheIssue(null, null).contains("indisponible"));
        check(RadarSourceStatus.cacheIssue("", checked.toString()).contains("indisponible"));
        check(RadarSourceStatus.cacheIssue(42, checked.toString()).contains("illisible"));
        check(RadarSourceStatus.cacheIssue(true, null).contains("illisible"));
        check(RadarSourceStatus.cacheIssue("[]", 42L).contains("illisible"));
        check(RadarSourceStatus.cacheIssue("[]", null).contains("illisible"));
        check(RadarSourceStatus.cacheIssue("[]", checked.toString()) == null);
        Instant priorCheck = checked.minusSeconds(3600);
        String prior = priorCheck.minusSeconds(60).toString();
        check(RadarSourceStatus.lastSuccess(false, "", checked, prior, priorCheck).equals(prior));
        check(RadarSourceStatus.lastSuccess(false, old, checked, prior, priorCheck).equals(prior));
        check(RadarSourceStatus.lastSuccess(false, checked.toString(), checked, prior, priorCheck).equals(prior));
        // A failing source cannot advertise a success at the same check instant.
        check(RadarSourceStatus.lastSuccess(false, checked.toString(), checked, null, null).isEmpty());
        check(RadarSourceStatus.lastSuccess(false, "2026-12-14T20:59:00+01:00", checked, null, null).isEmpty());
        check(RadarSourceStatus.lastSuccess(false, checked.toString(), checked, checked.toString(), checked).equals(checked.toString()));
        check(RadarSourceStatus.lastSuccess(false, checked.toString(), checked, checked.toString(), priorCheck).isEmpty());
        check(RadarSourceStatus.lastSuccess(false, checked.toString(), checked, checked.toString(), checked.plusSeconds(1)).isEmpty());
        check(RadarSourceStatus.lastSuccess(false, checked.toString(), checked, "invalid", checked).isEmpty());
        check(RadarSourceStatus.lastSuccess(false, "", checked, checked.toString(), checked).equals(checked.toString()));
        check(RadarSourceStatus.lastSuccess(false, prior, checked, null, null).equals(prior));
        check(RadarSourceStatus.lastSuccess(true, old, checked, prior, priorCheck).equals(checked.toString()));
        check(RadarSourceStatus.lastSuccess(false, "invalid", checked, prior, priorCheck).equals(prior));
        check(RadarSourceStatus.lastSuccess(false, "", checked, "invalid", priorCheck).isEmpty());
        check(RadarSourceStatus.lastSuccess(false, old, checked, checked.toString(), priorCheck).equals(old));
        check(RadarSourceStatus.lastSuccess(false, old, checked, prior, checked.plusSeconds(1)).equals(old));
        check(RadarSourceStatus.lastSuccess(false, old, checked, prior, null).equals(old));
        check(RadarSourceStatus.validCachedLast(true, checked.toString(), checked));
        check(RadarSourceStatus.validCachedLast(true, "2026-12-14T20:59:00+01:00", checked));
        check(RadarSourceStatus.validCachedLast(false, "", checked));
        check(RadarSourceStatus.validCachedLast(false, checked.toString(), checked));
        check(RadarSourceStatus.validCachedLast(false, checked.minusSeconds(1).toString(), checked));
        check(!RadarSourceStatus.validCachedLast(true, checked.minusSeconds(1).toString(), checked));
        for (Object bad : new Object[]{null, 42, true, "invalid", checked.plusSeconds(1).toString()}) {
            check(!RadarSourceStatus.validCachedLast(true, bad, checked));
            check(!RadarSourceStatus.validCachedLast(false, bad, checked));
        }
        check(!RadarSourceStatus.validCachedLast(true, "", checked));
        check(!RadarSourceStatus.validCachedLast(false, "", null));
        check(RadarSourceStatus.entryCount(true, 0) == 0);
        check(RadarSourceStatus.entryCount(true, 40L) == 40);
        check(RadarSourceStatus.entryCount(true, -1) == null);
        check(RadarSourceStatus.entryCount(true, 2147483648L) == null);
        check(RadarSourceStatus.entryCount(true, 0.0) == null);
        check(RadarSourceStatus.entryCount(true, "0") == null);
        check(RadarSourceStatus.entryCount(true, true) == null);
        check(RadarSourceStatus.entryCount(true, null) == null);
        check(RadarSourceStatus.entryCount(false, 40) == null);
        check(RadarSourceStatus.entryCountSuffix(false, 40).isEmpty());
        check(RadarSourceStatus.entryCountSuffix(true, 0).endsWith(": 0"));
        check(RadarSourceStatus.entryCountSuffix(true, null).contains("non renseign"));
        Instant control = Instant.parse("2026-12-21T22:00:00Z");
        String future = "2026-12-21T22:29:48.208261+00:00";
        String canonical = "2026-12-21T22:29:48.208261Z";
        check(RadarSourceStatus.retryAfter(false, future, control).equals(canonical));
        check(RadarSourceStatus.retrySuffix(false, future, control, control).endsWith("(en cours)"));
        check(RadarSourceStatus.retrySuffix(false, future, control, Instant.parse(canonical)).endsWith("(\u00e9chu)"));
        check(RadarSourceStatus.retrySuffix(false, future, control, Instant.parse(canonical).plusSeconds(1)).contains("reprise non confirm\u00e9e"));
        for (Object bad : new Object[]{null, true, 123, "invalid", "", "x".repeat(65), control.toString(), control.minusSeconds(1).toString()}) {
            check(RadarSourceStatus.retryAfter(false, bad, control).isEmpty());
            check(RadarSourceStatus.retrySuffix(false, bad, control, control).isEmpty());
        }
        check(RadarSourceStatus.retryAfter(true, future, control).isEmpty());
        check(RadarSourceStatus.retrySuffix(true, future, control, control).isEmpty());
        check(RadarSourceStatus.retryAfter(false, future, null).isEmpty());
        check(RadarSourceStatus.retrySuffix(false, future, control, null).isEmpty());
        for (String equivalent : new String[]{canonical, future,
                "2026-12-22T00:29:48.208261+02:00", "2026-12-21T17:29:48.208261-05:00"}) {
            check(RadarSourceStatus.parsePublishedInstant(equivalent).toString().equals(canonical));
            check(RadarSourceStatus.retryAfter(false, equivalent, control).equals(canonical));
            check(RadarSourceStatus.lastSuccess(false, equivalent, Instant.parse(canonical)).equals(canonical));
        }
        for (String invalid : new String[]{null, "", "2026-12-21T22:29:48", "2026-12-21T22:29Z",
                "2026-02-30T22:29:48Z", "2026-12-21T24:00:00Z", "2026-12-21T22:29:60Z",
                "2026-12-21T22:29:48+19:00", "2026-12-21T22:29:48+0000",
                "2026-12-21T22:29:48.1234567890Z", "2026-12-21T22:29:48Z ", "x".repeat(65)}) {
            boolean rejected = false;
            try { RadarSourceStatus.parsePublishedInstant(invalid); }
            catch (RuntimeException expected) { rejected = true; }
            check(rejected);
            check(RadarSourceStatus.retryAfter(false, invalid, control).isEmpty());
            check(RadarSourceStatus.lastSuccess(false, invalid, control).isEmpty());
        }
        check(RadarSourceStatus.retryAfter(false, "2026-12-22T00:00:00+02:00", control).isEmpty());
        System.out.println("Radar source health checks passed (including failed-control clock cases)");
    }
}
