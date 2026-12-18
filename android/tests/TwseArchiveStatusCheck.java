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
        for (Object day : new Object[]{"2026-12-19", "2026-02-30", "bad", 20261217}) {
            var state = TwseArchiveStatus.read(Map.of("enabled", true, "attempt", day, "result", "2"), today);
            check(state.invalid() && state.compact().equals("Auto : état illisible"));
        }
        check(TwseArchiveStatus.read(null, today).invalid());
        check(TwseArchiveStatus.read(Map.of("enabled", true), null).invalid());
        System.out.println("TWSE archive status checks passed");
    }
}
