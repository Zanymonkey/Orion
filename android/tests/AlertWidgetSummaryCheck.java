package org.orion.radar;

import java.time.Instant;

public class AlertWidgetSummaryCheck {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        Instant now = Instant.parse("2026-12-16T18:00:00Z");
        Instant old = now.minusSeconds(49 * 3600);
        String failure = "\nDernière actualisation en échec";
        String stale = WidgetStatus.alertSummary(old, 1, "Titre fictif", old, now, failure);
        check(stale.startsWith("Flux : Périmé"));
        check(stale.contains("Titre fictif") && stale.contains(failure));
        check(stale.contains("1 alerte en cache"));
        check(stale.contains("Publié : Périmé"));
        check(WidgetStatus.alertSummary(now.minusSeconds(48 * 3600), 0, "", null, now, "")
                .startsWith("Flux : Daté du"));
        String empty = WidgetStatus.alertSummary(now, 0, "Titre orphelin", old, now, "");
        check(empty.contains("0 alertes") && !empty.contains("orphelin") && !empty.contains("Publié :"));
        String future = WidgetStatus.alertSummary(now.plusSeconds(1), 1, "Titre futur", now, now, "");
        check(future.contains("invalide") && !future.contains("Titre futur"));
        check(WidgetStatus.alertSummary(now, 1, "Titre futur", now.plusSeconds(1), now, "")
                .contains("invalide"));
        check(WidgetStatus.alertSummary(null, 1, "Titre", now, now, failure).endsWith(failure));
        check(WidgetStatus.alertSummary(now, -1, "Titre", now, now, "").contains("invalide"));
        check(WidgetStatus.alertSummary(now, 1, " ", now, now, "").contains("invalide"));
        check(WidgetStatus.alertSummary(now, 1, "Titre", null, now, "").contains("invalide"));
        check(WidgetStatus.alertSummary(now, 1, "a\nb", now, now, "").contains("\na b\n"));
        check(WidgetStatus.alertSummary(now, 1, "x".repeat(80), now, now, "")
                .contains("\n" + "x".repeat(72) + "…\n"));
        String full = WidgetStatus.alertSummary(now, WidgetStatus.ALERT_CACHE_LIMIT, "Titre", now, now, "");
        check(full.contains("50 alertes en cache") && full.contains("plafond atteint"));
        check(!WidgetStatus.alertSummary(now, 49, "Titre", now, now, "").contains("plafond atteint"));
        check(WidgetStatus.alertSummary(now, 51, "Titre", now, now, "").contains("invalide"));
        check(empty.contains("0 alertes en cache") && !empty.contains("plafond atteint"));
        System.out.println("AlertWidgetSummary: 18 checks passed");
    }
}
