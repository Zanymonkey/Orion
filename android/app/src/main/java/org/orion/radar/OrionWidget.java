package org.orion.radar;

import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;
import java.time.Instant;

public class OrionWidget extends AppWidgetProvider {
    static final String[] PAGES = {"Radar mondial", "Portefeuille", "Stratégies", "Alertes", "Assistant", "Devises BCE", "Collecte TWSE"};
    static final String CACHE = "public_feed";
    private static final String NEXT = "org.orion.radar.NEXT";
    static final int JOB_ID = 1042;

    static String body(Context c, int page) {
        // Read status and payload from one preference snapshot, including on a failed refresh.
        return body(c, page, c.getSharedPreferences(CACHE, Context.MODE_PRIVATE).getAll(), Instant.now());
    }

    static String body(Context c, int page, java.util.Map<String, ?> snapshot, Instant now) {
        try {
            return pageBody(c, WidgetStatus.page(page), snapshot, now);
        } catch (ClassCastException corruptCache) {
            return "Données locales illisibles. Actualiser dans ORION.";
        }
    }

    private static String pageBody(Context c, int page, java.util.Map<String, ?> snapshot, Instant now) {
        Object error = switch (page) {
            case 0 -> snapshot.get("radar_error");
            case 3 -> snapshot.get("alerts_error");
            case 5 -> snapshot.get("fx_error");
            default -> null;
        };
        String suffix = WidgetStatus.refreshFailureSuffix(error);
        switch (page) {
            case 0:
                String tpex = RadarTpexCoverage.compact(snapshot, now);
                String fed = FedDirect.summary(snapshot, now);
                return WidgetStatus.radarCachedSummary(snapshot, now) + suffix
                        + "\n" + WidgetStatus.radarReception(snapshot, now)
                        + "\n" + RadarHeadlines.widgetSummary(snapshot, now)
                        + (tpex.isEmpty() ? "" : "\n" + tpex)
                        + (fed.isEmpty() ? "" : "\n" + fed);
            case 1:
                if (!WidgetSettings.consent(c.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).getAll(), PORTFOLIO_VISIBLE))
                    return "Ouvrir les positions locales dans ORION.";
                return new PositionBook(c).widgetSummary(now);
            case 2: return StrategyWidgetSummary.render(WidgetSettings.snapshot(
                    c.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).getAll(), StrategyWidgetSummary.KEY),
                    now.atZone(java.time.ZoneOffset.UTC).toLocalDate());
            case 3:
                if (!snapshot.containsKey(PublicAlertInbox.KEY)) return "Alertes non synchronisées" + suffix;
                PublicAlertInbox.Bulletin bulletin = PublicAlertInbox.cachedSnapshot(snapshot, now);
                if (bulletin == null) return "Bulletin local illisible ou date invalide" + suffix;
                var entries = bulletin.entries();
                PublicAlertInbox.Entry latest = entries.isEmpty() ? null : entries.get(0);
                return WidgetStatus.alertSummary(bulletin.date(), entries.size(),
                        latest == null ? "" : latest.title(), latest == null ? null : latest.date(),
                        now, suffix);
            case 5:
                if (!snapshot.containsKey("fx_date")) return EcbRates.SOURCE + "\nDonnées indisponibles" + suffix;
                return EcbRates.cachedText(snapshot.get("fx_date"), snapshot.get("fx_summary"),
                        now.atZone(java.time.ZoneId.of("Europe/Paris")).toLocalDate()) + suffix;
            case WidgetStatus.TWSE_PAGE:
                if ((WidgetSettings.enabled(c.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).getAll(), PAGE_MASK)
                        & (1 << WidgetStatus.TWSE_PAGE)) == 0) return "Volet de collecte masqué.";
                return TwseQuoteActivity.archiveSummary(c, now);
            default: return "Assistant local non intégré.";
        }
    }

    static void requestRefresh(Context c) {
        requestRefresh(c, () -> {
            JobScheduler scheduler = c.getSystemService(JobScheduler.class);
            if (scheduler == null) return false;
            if (scheduler.getPendingJob(JOB_ID) != null) return true;
            JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(c, PublicFeedJob.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setBackoffCriteria(30_000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                    .build();
            return scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS;
        });
    }

    static void requestRefresh(Context c, java.util.function.BooleanSupplier request) {
        if (WidgetStatus.refreshAccepted(request)) return;
        c.getSharedPreferences(CACHE, Context.MODE_PRIVATE).edit()
                .putString("radar_error", "schedule").putString("alerts_error", "schedule")
                .putString("fx_error", "schedule").apply();
        // Keep the diagnostic even if the widget service is also unavailable.
        try { renderAll(c); }
        catch (RuntimeException unavailable) {
            android.util.Log.w("ORION", "Widget refresh diagnostic render failed");
        }
    }

    static final String SETTINGS = "widget";
    static final String PAGE_MASK = "enabled_pages";
    static final String PORTFOLIO_VISIBLE = "portfolio_summary_visible";

    // Construct the exact RemoteViews used by the launcher; also exercised on emulator.
    static RemoteViews views(Context c, int id, int value) {
        return views(c, id, value, c.getSharedPreferences(CACHE, Context.MODE_PRIVATE).getAll(), Instant.now());
    }

    // One public cache and clock per rendering batch. Private sharing consent is still read live.
    static RemoteViews views(Context c, int id, int value, java.util.Map<String, ?> snapshot, Instant now) {
        int page = WidgetStatus.page(value);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.title, "ORION · " + PAGES[page]);
        v.setTextViewText(R.id.body, body(c, page, snapshot, now));
        Intent next = new Intent(c, OrionWidget.class).setAction(NEXT).putExtra("id", id);
        v.setOnClickPendingIntent(R.id.next, PendingIntent.getBroadcast(c, id, next,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        v.setOnClickPendingIntent(R.id.body, PendingIntent.getActivity(c, id, openIntent(c, page),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return v;
    }

    // Explicit, in-app destinations; opening the bulletin never grants notification consent.
    static Intent openIntent(Context c, int page) {
        Class<?> activity = switch (WidgetStatus.page(page)) {
            case 0 -> PublicRadarActivity.class;
            case 1 -> PositionsActivity.class;
            case 2 -> ResearchActivity.class;
            case 3 -> PublicAlertsActivity.class;
            case WidgetStatus.TWSE_PAGE -> TwseQuoteActivity.class;
            default -> MainActivity.class;
        };
        return new Intent(c, activity);
    }

    private static void render(Context c, AppWidgetManager manager, int id, int value) {
        manager.updateAppWidget(id, views(c, id, value));
    }

    // Serialize background cache rendering with navigation. Otherwise a batch
    // holding an old selection can overwrite the newer page after a real tap.
    static synchronized void renderAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, OrionWidget.class));
        SharedPreferences p = c.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE);
        var settings = p.getAll();
        int enabled = WidgetSettings.enabled(settings, PAGE_MASK);
        if (ids.length == 0) return;
        var publicSnapshot = c.getSharedPreferences(CACHE, Context.MODE_PRIVATE).getAll();
        Instant now = Instant.now();
        WidgetStatus.renderEach(ids, id -> {
            int page = WidgetStatus.selectedPage(WidgetSettings.selected(settings, "p" + id), enabled);
            m.updateAppWidget(id, views(c, id, page, publicSnapshot, now));
        }, () -> android.util.Log.w("ORION", "Widget instance render failed"));
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        PublicFeedCycle.widgetUpdate(() -> LocalAlertNotifications.restoreSchedule(c),
                () -> renderAll(c), () -> requestRefresh(c),
                stage -> android.util.Log.w("ORION", "Widget update stage failed: " + stage));
    }

    @Override public void onDeleted(Context c, int[] ids) {
        SharedPreferences.Editor e = c.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).edit();
        for (int id : ids) e.remove("p" + id);
        e.apply();
    }

    // A changed device clock can invalidate a previously fresh cached candidate.
    // Re-render only: do not schedule network work, update consent or replay alerts.
    static boolean handleClockChange(String action, Runnable redraw) {
        if (!Intent.ACTION_TIME_CHANGED.equals(action)) return false;
        redraw.run();
        return true;
    }

    @Override public void onReceive(Context c, Intent i) {
        if (handleClockChange(i.getAction(), () -> {
            try { renderAll(c); }
            catch (RuntimeException unavailable) {
                android.util.Log.w("ORION", "Widget clock redraw failed");
            }
        })) return;
        super.onReceive(c, i);
        if (!NEXT.equals(i.getAction())) return;
        advance(c, i.getIntExtra("id", -1));
    }

    private static synchronized void advance(Context c, int id) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        boolean valid = false;
        for (int actual : m.getAppWidgetIds(new ComponentName(c, OrionWidget.class))) {
            if (actual == id) { valid = true; break; }
        }
        if (!valid) return;
        SharedPreferences p = c.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE);
        var settings = p.getAll();
        int next = WidgetStatus.nextPage(WidgetSettings.selected(settings, "p" + id), WidgetSettings.enabled(settings, PAGE_MASK));
        p.edit().putInt("p" + id, next).apply();
        render(c, m, id, next);
    }
}
