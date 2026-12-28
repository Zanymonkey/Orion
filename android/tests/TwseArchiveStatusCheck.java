package org.orion.radar;

import java.time.LocalDate;
import java.util.Map;

final class TwseArchiveStatusCheck {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("TWSE archive status");
    }
    public static void main(String[] args) {
        LocalDate today = LocalDate.of(2026, 12, 18);
        String previous = "2026-12-17";
        check(TwseArchiveStatus.read(Map.of(), today).compact().equals("Auto : désactivée"));
        check(TwseArchiveStatus.read(Map.of("enabled", false, "attempt", previous, "result", "2"), today)
                .compact().equals("Auto : désactivée"));
        check(TwseArchiveStatus.read(Map.of("enabled", "true"), today).invalid());
        check(TwseArchiveStatus.read(Map.of("enabled", true), today).compact().equals("Auto : sans essai"));
        // An orphaned result is not proof that no request has been attempted today.
        for (Object result : new Object[]{"pending", "0", "1", "2", "", 2, true}) {
            var orphan = Map.of("enabled", true, "result", result);
            check(TwseArchiveStatus.read(orphan, today).invalid());
            check(TwseArchiveStatus.read(orphan, today).compact().equals("Auto : état illisible"));
            check(!TwseArchiveStatus.canAttempt(orphan, today));
        }
        check(!TwseArchiveStatus.canAttempt(Map.of("enabled", false, "result", "pending"), today));
        for (String n : new String[]{"0", "1", "2"}) {
            var state = TwseArchiveStatus.read(Map.of("enabled", true, "attempt", previous, "result", n), today);
            check(!state.invalid() && state.day().equals(today.minusDays(1)));
            check(state.compact().equals("Auto : " + n + "/2 · " + previous));
            check(state.detail().contains(previous));
        }
        for (Object n : new Object[]{"pending", "9", 2, true}) {
            var state = TwseArchiveStatus.read(Map.of("enabled", true, "attempt", previous, "result", n), today);
            check(state.compact().equals("Auto : non confirmé · " + previous));
            check(state.detail().contains("Résultat non confirmé"));
        }
        check(TwseArchiveStatus.read(Map.of("enabled", true, "attempt", previous), today)
                .compact().contains("non confirmé"));
        for (Object day : new Object[]{"2026-12-19", "2026-02-30", "bad", 20261217, "0000-12-31", "-0001-12-31", "+2026-12-17", "+10000-01-01"}) {
            var state = TwseArchiveStatus.read(Map.of("enabled", true, "attempt", day, "result", "2"), today);
            check(state.invalid() && state.compact().equals("Auto : état illisible"));
            check(!TwseArchiveStatus.canAttempt(Map.of("enabled", true, "attempt", day), today));
        }
        check(TwseArchiveStatus.read(null, today).invalid());
        check(TwseArchiveStatus.read(Map.of("enabled", true), null).invalid());
        check(TwseArchiveStatus.canAttempt(Map.of("enabled", true), today));
        check(TwseArchiveStatus.canAttempt(Map.of("enabled", true, "attempt", previous), today));
        check(!TwseArchiveStatus.canAttempt(Map.of("enabled", true, "attempt", today.toString()), today));
        check(!TwseArchiveStatus.canAttempt(Map.of("enabled", false), today));
        check(!TwseArchiveStatus.canAttempt(Map.of("enabled", "true"), today));
        for (int year : new int[]{-1, 0, 10000}) {
            LocalDate invalid = LocalDate.of(year, 1, 1);
            check(TwseArchiveStatus.read(Map.of("enabled", true), invalid).invalid());
            check(!TwseArchiveStatus.canAttempt(Map.of("enabled", true), invalid));
        }
        var clockFixture = Map.of("enabled", true, "attempt", "2026-12-18", "result", "2");
        check(TwseArchiveStatus.read(clockFixture, today).detail().contains("Deux historiques confirmés"));
        check(TwseArchiveStatus.read(clockFixture, today.minusDays(1)).invalid());
        check(TwseArchiveStatus.read(clockFixture, today.minusDays(1)).detail().contains("État de collecte illisible"));
        check(TwseArchiveStatus.read(clockFixture, today).compact().equals("Auto : 2/2 · 2026-12-18"));
        check(Boolean.TRUE.equals(clockFixture.get("enabled")));
        System.out.println("TWSE archive status checks passed");
    }
}
