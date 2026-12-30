package org.orion.radar;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RadarWatchPolicyCheck {
    private static final Instant NOW = Instant.parse("2026-12-30T12:00:00Z");
    private static final Instant START = NOW.minusSeconds(14400);
    private static final String QUERY = "energie sec";
    private static RadarWatchPolicy.Story row(String id, Instant date, String source) {
        return new RadarWatchPolicy.Story(id, date, "Énergie", source);
    }
    private static void check(String q, Instant since, Instant checked, Set<String> seen, String... ids) {
        var a = row("A", NOW.minusSeconds(100), "SEC");
        var rows = List.of(a, a, row("B", NOW.minusSeconds(101), "SEC"),
                row("old", NOW.minusSeconds(10801), "SEC"), row("none", null, "SEC"),
                row("future", NOW.plusSeconds(1), "SEC"), row("failed", NOW.minusSeconds(80), "SEC2"),
                row("unknown", NOW.minusSeconds(80), "SEC3"), row("later", NOW.minusSeconds(1), "SEC"));
        var result = RadarWatchPolicy.hits(q, since, checked, NOW,
                Map.of("SEC", true, "SEC2", false), rows, seen);
        if (!result.equals(List.of(ids))) throw new AssertionError(result);
    }
    public static void main(String[] args) {
        Instant checked = NOW.minusSeconds(10);
        check(QUERY, START, checked, Set.of(), "A", "B");
        check(QUERY, START, checked, Set.of("A"), "B");
        check(QUERY, START, checked, Set.of("A", "B"));
        check(QUERY, NOW.minusSeconds(101), checked, Set.of(), "A");
        check(QUERY, null, checked, Set.of());
        check(QUERY, NOW, checked, Set.of());
        check(QUERY, START, NOW.plusSeconds(1), Set.of());
        check(QUERY, START, NOW.minusSeconds(10801), Set.of());
        check("", START, checked, Set.of());
        check("oil", START, checked, Set.of());
        System.out.println("Radar watch: 10 local checks passed");
    }
}
