package org.orion.radar;
import java.time.Instant;
public class WidgetStatusCheck {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        Instant now = Instant.parse("2026-12-13T10:00:00Z");
        check(WidgetStatus.page(-1) == 6 && WidgetStatus.page(7) == 0);
        check(WidgetStatus.freshness("2026-12-13T07:00:00Z", now, 3).startsWith("Daté"));
        check(WidgetStatus.freshness("2026-12-13T06:59:59Z", now, 3).startsWith("Périmé"));
        check(WidgetStatus.freshness("2026-12-13T10:10:00Z", now, 3).contains("invalide"));
        check(WidgetStatus.freshness("bad", now, 3).equals("Date inconnue"));
        check(WidgetStatus.clean("a\nb", 3).equals("a b"));
        check(WidgetStatus.clean("abcdef", 3).equals("abc…"));
        check(WidgetStatus.clean("a😀b", 2).equals("a…"));
        String prior = "2026-12-13T04:00:00Z";
        check(WidgetStatus.radarLastSuccess("", prior, false, now).equals(prior));
        check(WidgetStatus.radarLastSuccess(prior, "2026-12-13T11:00:00Z", false, now).equals(prior));
        check(WidgetStatus.radarLastSuccess(prior, "unknown", true, now).equals(now.toString()));
        check(WidgetStatus.radarSummary(0, 4, prior, now).contains("Aucune source"));
        check(WidgetStatus.radarSummary(0, 4, prior, now).contains("Périmé"));
        check(WidgetStatus.radarSummary(0, 4, "", now).contains("inconnue"));
        check(WidgetStatus.radarSummary(2, 4, now.toString(), now).contains("2/4"));
        for (int total = 1; total <= 100; total++) {
            for (int ok = 0; ok <= total; ok++) {
                String status = WidgetStatus.radarSummary(ok, total, now.toString(), now);
                check(status.contains("contrôle partiel") == (ok > 0 && ok < total));
                check(status.contains(now.toString()));
                if (ok > 0) check(status.startsWith(ok + "/" + total + " sources accessibles"));
                else check(status.startsWith("Aucune source"));
            }
        }
        String cachedControl = "2026-12-13T05:00:00Z";
        String remembered = WidgetStatus.cachedRadarSuccess(prior, cachedControl);
        check(remembered.equals(prior));
        check(WidgetStatus.cachedRadarSuccess(cachedControl, cachedControl).equals(cachedControl));
        check(WidgetStatus.cachedRadarSuccess("bad", cachedControl).isEmpty());
        check(WidgetStatus.cachedRadarSuccess(prior, "bad").isEmpty());
        check(WidgetStatus.cachedRadarSuccess(42, cachedControl).isEmpty());
        check(WidgetStatus.cachedRadarSuccess(prior, 42).isEmpty());
        check(WidgetStatus.cachedRadarSuccess(null, cachedControl).isEmpty());
        check(WidgetStatus.cachedRadarSuccess(prior, null).isEmpty());
        check(WidgetStatus.cachedRadarSuccess(now.toString(), cachedControl).isEmpty());
        String outage = WidgetStatus.radarLastSuccess(remembered, "", false, now);
        check(outage.equals(prior));
        check(WidgetStatus.radarLastSuccess(outage, "2026-12-13T03:00:00Z", false, now).equals(prior));
        check(WidgetStatus.radarLastSuccess(outage, "2026-12-13T06:00:00Z", false, now).equals("2026-12-13T06:00:00Z"));
        check(WidgetStatus.radarLastSuccess(outage, "", true, now).equals(now.toString()));
        check(WidgetStatus.radarSummary(0, 4, outage, now).contains("Périmé"));
        java.util.Map<String, Object> cache = new java.util.HashMap<>();
        check(WidgetStatus.radarCachedSummary(cache, now).equals("Radar non synchronisé"));
        cache.put("radar_date", cachedControl);
        cache.put("radar_ok", 2);
        cache.put("radar_total", 4);
        check(WidgetStatus.radarCachedSummary(cache, now).startsWith("Contrôle périmé"));
        check(WidgetStatus.radarCachedSummary(cache, now).contains("2/4"));
        check(WidgetStatus.radarCachedSummary(cache, now).contains(cachedControl));
        cache.put("radar_success", now.toString());
        check(WidgetStatus.radarCachedSummary(cache, now).contains("réussie : inconnue"));
        cache.put("radar_success", prior);
        check(WidgetStatus.radarCachedSummary(cache, now).contains(prior));
        cache.put("radar_date", "2026-12-13T07:00:00Z");
        check(!WidgetStatus.radarCachedSummary(cache, now).startsWith("Contrôle périmé"));
        cache.put("radar_date", now.plusSeconds(301).toString());
        check(WidgetStatus.radarCachedSummary(cache, now).contains("invalide"));
        check(!WidgetStatus.radarCachedSummary(cache, now).contains("2/4"));
        cache.put("radar_date", 42);
        check(WidgetStatus.radarCachedSummary(cache, now).contains("illisible"));
        cache.put("radar_date", "bad");
        check(WidgetStatus.radarCachedSummary(cache, now).contains("invalide"));
        cache.put("radar_date", now.toString());
        cache.put("radar_ok", 5);
        check(WidgetStatus.radarCachedSummary(cache, now).contains("illisible"));
        cache.put("radar_ok", -1);
        check(WidgetStatus.radarCachedSummary(cache, now).contains("illisible"));
        cache.remove("radar_ok");
        check(WidgetStatus.radarCachedSummary(cache, now).contains("illisible"));
        cache.put("radar_ok", 0);
        cache.put("radar_total", 101);
        check(WidgetStatus.radarCachedSummary(cache, now).contains("illisible"));
        cache.put("radar_total", 4);
        check(WidgetStatus.radarCachedSummary(cache, now).contains("Aucune source"));
        cache.put("radar_success", 42);
        check(WidgetStatus.radarCachedSummary(cache, now).contains("réussie : inconnue"));
        // A recent control can report total outage even when the last success is old or unknown.
        String recentControl = now.minusSeconds(60).toString();
        cache.put("radar_date", recentControl);
        cache.put("radar_success", prior);
        String recentOutage = WidgetStatus.radarCachedSummary(cache, now);
        check(recentOutage.startsWith("Contrôle du " + recentControl));
        check(recentOutage.contains("Aucune source") && recentOutage.contains(prior)
                && recentOutage.contains("Périmé"));
        cache.put("radar_success", "");
        check(WidgetStatus.radarCachedSummary(cache, now).contains(recentControl));
        check(WidgetStatus.radarCachedSummary(cache, now).contains("réussie : inconnue"));
        cache.put("radar_ok", 2);
        cache.put("radar_success", recentControl);
        String recovery = WidgetStatus.radarCachedSummary(cache, now);
        check(recovery.startsWith("2/4 sources"));
        check(recovery.contains(recentControl));
        cache.put("radar_success", 42);
        check(WidgetStatus.radarCachedSummary(cache, now).startsWith("Contrôle du " + recentControl));
        check(WidgetStatus.radarHeadlineNotice(now.minusSeconds(60), now.toString(), now).contains("contrôle antérieur"));
        check(WidgetStatus.radarHeadlineNotice(now, now.toString(), now).isEmpty());
        check(WidgetStatus.radarHeadlineNotice(now, "2026-12-13T10:00:00+00:00", now).isEmpty());
        check(WidgetStatus.radarHeadlineNotice(now, recentControl, now).contains("couverture non confirmée"));
        check(WidgetStatus.radarHeadlineNotice(now, null, now).contains("indisponible"));
        check(WidgetStatus.radarHeadlineNotice(now, 42, now).contains("indisponible"));
        check(WidgetStatus.radarHeadlineNotice(now, "bad", now).contains("indisponible"));
        check(WidgetStatus.radarHeadlineNotice(now, now.plusSeconds(301).toString(), now).contains("indisponible"));
        var headlineHealth = new java.util.HashMap<String, Object>();
        headlineHealth.put("radar_date", now.toString());
        headlineHealth.put("radar_ok", 1);
        headlineHealth.put("radar_total", 2);
        check(WidgetStatus.radarHeadlineCoverageNotice(now, headlineHealth, now).isEmpty());
        check(WidgetStatus.radarHeadlineCoverageNotice(now, headlineHealth, now, true).isEmpty());
        check(WidgetStatus.radarHeadlineCoverageNotice(now, headlineHealth, now, false).contains("détail des sources"));
        check(WidgetStatus.radarHeadlineCoverageNotice(now, headlineHealth, now.plusSeconds(10801), false).contains("contrôle périmé"));
        check(WidgetStatus.radarHeadlineCoverageNotice(now.minusSeconds(1), headlineHealth, now, false).contains("contrôle antérieur"));
        check(WidgetStatus.radarControlFresh(now.minusSeconds(10800), now));
        check(!WidgetStatus.radarControlFresh(now.minusSeconds(10801), now));
        check(WidgetStatus.radarControlFresh(now.plusSeconds(300), now));
        check(!WidgetStatus.radarControlFresh(now.plusSeconds(301), now));
        check(!WidgetStatus.radarControlFresh(null, now));
        check(!WidgetStatus.radarControlFresh(now, null));
        check(WidgetStatus.radarControlMatches(now, now, now));
        check(!WidgetStatus.radarControlMatches(now.minusSeconds(1), now, now));
        check(!WidgetStatus.radarControlMatches(now, now.minusSeconds(1), now));
        check(WidgetStatus.radarControlMatches(now, now, now.plusSeconds(10800)));
        check(!WidgetStatus.radarControlMatches(now, now, now.plusSeconds(10801)));
        check(WidgetStatus.radarControlMatches(now, now, now.minusSeconds(300)));
        check(!WidgetStatus.radarControlMatches(now, now, now.minusSeconds(301)));
        check(!WidgetStatus.radarControlMatches(null, now, now));
        check(!WidgetStatus.radarControlMatches(now, null, now));
        check(!WidgetStatus.radarControlMatches(now, now, null));
        check(WidgetStatus.radarHeadlineCoverageNotice(now, headlineHealth, now.plusSeconds(10800)).isEmpty());
        check(WidgetStatus.radarHeadlineCoverageNotice(now, headlineHealth, now.plusSeconds(10801)).contains("contrôle périmé"));
        check(WidgetStatus.radarHeadlineCoverageNotice(now, headlineHealth, now.plusSeconds(301)).isEmpty());
        headlineHealth.put("radar_ok", 0);
        check(WidgetStatus.radarHeadlineCoverageNotice(now, headlineHealth, now, false).contains("aucune source disponible"));
        check(WidgetStatus.radarHeadlineCoverageNotice(now, headlineHealth, now).contains("non confirmée"));
        check(WidgetStatus.radarHeadlineCoverageNotice(now.minusSeconds(1), headlineHealth, now).contains("contrôle antérieur"));
        headlineHealth.put("radar_ok", 3);
        check(WidgetStatus.radarHeadlineCoverageNotice(now, headlineHealth, now, false).contains("contrôle illisible"));
        check(WidgetStatus.radarHeadlineCoverageNotice(now, headlineHealth, now).contains("illisible"));
        headlineHealth.put("radar_ok", "1");
        check(WidgetStatus.radarHeadlineCoverageNotice(now, headlineHealth, now).contains("illisible"));
        headlineHealth.put("radar_ok", 1);
        headlineHealth.remove("radar_total");
        check(WidgetStatus.radarHeadlineCoverageNotice(now, headlineHealth, now).contains("illisible"));
        headlineHealth.put("radar_total", 2);
        headlineHealth.put("radar_date", now.minusSeconds(1).toString());
        check(WidgetStatus.radarHeadlineCoverageNotice(now, headlineHealth, now).contains("non confirmée"));
        headlineHealth.put("radar_date", "invalid");
        check(WidgetStatus.radarHeadlineCoverageNotice(now, headlineHealth, now).contains("indisponible"));
        check(WidgetStatus.refreshFailureSuffix(null).isEmpty());
        check(WidgetStatus.refreshFailureSuffix("").isEmpty());
        check(WidgetStatus.refreshFailureSuffix("fetch").contains("en échec"));
        check(WidgetStatus.refreshFailureSuffix("schedule").contains("Planification"));
        check(WidgetStatus.refreshFailureSuffix("schedule").contains("en échec"));
        check(WidgetStatus.refreshFailureSuffix("fetch").contains("Dernière actualisation en échec"));
        var refreshCalls = new java.util.concurrent.atomic.AtomicInteger();
        check(WidgetStatus.refreshAccepted(() -> { refreshCalls.incrementAndGet(); return true; }));
        check(refreshCalls.get() == 1);
        check(!WidgetStatus.refreshAccepted(() -> { refreshCalls.incrementAndGet(); return false; }));
        check(refreshCalls.get() == 2);
        check(!WidgetStatus.refreshAccepted(() -> { throw new SecurityException("fixture"); }));
        check(!WidgetStatus.refreshAccepted(() -> { throw new IllegalStateException("fixture"); }));
        check(WidgetStatus.refreshAccepted(() -> true));
        check(WidgetStatus.refreshFailureSuffix(42).contains("état illisible"));
        check(WidgetStatus.refreshFailureSuffix(false).contains("état illisible"));
        check(!WidgetStatus.refreshFailureSuffix("private marker").contains("private marker"));
        // A failed launcher update or diagnostic must not block other instances.
        var attempted = new java.util.ArrayList<Integer>();
        var rendered = new java.util.ArrayList<Integer>();
        var renderFailures = new java.util.concurrent.atomic.AtomicInteger();
        WidgetStatus.renderEach(new int[]{10, 20, 30, 40}, id -> {
            attempted.add(id);
            if (id == 10 || id == 30) throw new IllegalStateException("synthetic launcher failure");
            rendered.add(id);
        }, () -> {
            renderFailures.incrementAndGet();
            throw new IllegalStateException("synthetic diagnostic failure");
        });
        check(attempted.equals(java.util.List.of(10, 20, 30, 40)));
        check(rendered.equals(java.util.List.of(20, 40)));
        check(renderFailures.get() == 2);
        WidgetStatus.renderEach(new int[0], id -> { throw new AssertionError("Unexpected render"); },
                () -> { throw new AssertionError("Unexpected diagnostic"); });
        WidgetStatus.renderEach(new int[]{50}, rendered::add, renderFailures::incrementAndGet);
        check(rendered.equals(java.util.List.of(20, 40, 50)) && renderFailures.get() == 2);
        // Exhaustively check every nonempty page configuration and starting page.
        for (int mask = 1; mask <= WidgetStatus.ALL_PAGES; mask++) {
            for (int page = -6; page <= 12; page++) {
                int current = WidgetStatus.selectedPage(page, mask);
                int next = WidgetStatus.nextPage(page, mask);
                check((mask & (1 << current)) != 0);
                check((mask & (1 << next)) != 0);
                if ((mask & (1 << WidgetStatus.page(page))) != 0)
                    check(current == WidgetStatus.page(page));
                int visited = 0, pos = current;
                do {
                    check((visited & (1 << pos)) == 0);
                    visited |= 1 << pos;
                    pos = WidgetStatus.nextPage(pos, mask);
                } while (pos != current);
                check(visited == mask);
            }
        }
        check(WidgetStatus.mask(0) == WidgetStatus.DEFAULT_PAGES);
        check(WidgetStatus.mask(128) == WidgetStatus.DEFAULT_PAGES);
        check(WidgetStatus.mask(64) == 64);
        check(WidgetStatus.nextPage(5, 1) == 0);
        System.out.println("WidgetStatus checks passed (all 127 nonempty page configurations)");
    }
}
