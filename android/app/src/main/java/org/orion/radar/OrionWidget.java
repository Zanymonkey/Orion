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
        try {
            return pageBody(c, WidgetStatus.page(page));
        } catch (ClassCastException corruptCache) {
            return "Données locales illisibles. Actualiser dans ORION.";
        }
    }

    private static String pageBody(Context c, int page) {
        SharedPreferences p = c.getSharedPreferences(CACHE, Context.MODE_PRIVATE);
        // Read status and payload from one preference snapshot, including on a failed refresh.
        var snapshot = p.getAll();
        Object error = switch (page) {
            case 0 -> snapshot.get("radar_error");
            case 3 -> snapshot.get("alerts_error");
            case 5 -> snapshot.get("fx_error");
            default -> null;
        };
        String suffix = WidgetStatus.refreshFailureSuffix(error);
        Instant now = Instant.now();
        switch (page) {
            case 0:
                return WidgetStatus.radarCachedSummary(snapshot, now) + suffix;
            case 1:
                if (!WidgetSettings.consent(c.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).getAll(), PORTFOLIO_VISIBLE))
                    return "Ouvrir les positions locales dans ORION.";
                return new PositionBook(c).widgetSummary(now);
            case 2: return StrategyWidgetSummary.render(WidgetSettings.snapshot(
                    c.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).getAll(), StrategyWidgetSummary.KEY),
                    java.time.LocalDate.now(java.time.ZoneOffset.UTC));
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
                try {
                    java.time.LocalDate date = EcbRates.parseDate((String) snapshot.get("fx_date"));
                    java.time.LocalDate today = java.time.LocalDate.now(java.time.ZoneId.of("Europe/Paris"));
                    if (date.isAfter(today)) return EcbRates.SOURCE + "\nDate invalide" + suffix;
                    Object summary = snapshot.get("fx_summary");
                    if (!EcbRates.validCachedSummary(summary))
                        return EcbRates.SOURCE + "\nFixing local incomplet ou illisible · " + date + suffix;
                    return EcbRates.SOURCE + "\n" + summary + "\n"
                        + (EcbRates.stale(date, today) ? "Périmé · " : "Fixing du ") + date + suffix;
                } catch (RuntimeException e) { return EcbRates.SOURCE + "\nDate inconnue" + suffix; }
            case WidgetStatus.TWSE_PAGE:
                if ((WidgetSettings.enabled(c.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).getAll(), PAGE_MASK)
                        & (1 << WidgetStatus.TWSE_PAGE)) == 0) return "Volet de collecte masqué.";
                try {
                    var archive = TwseQuoteActivity.cachePrefs(c).getAll();
                    var today = TwseDailyQuote.marketDate(now);
                    return TwseArchiveRefresh.state(c, today).compact()
                            + "\nTSMC : " + TwseQuoteCache.widgetHistory(archive.get(TwseQuoteActivity.historyKey("2330")), "2330", today)
                            + "\nHon Hai : " + TwseQuoteCache.widgetHistory(archive.get(TwseQuoteActivity.historyKey("2317")), "2317", today)
                            + "\nSeuil " + TwseQuoteCache.MIN_HISTORY + " · descriptif";
                } catch (RuntimeException unavailable) { return "Archives locales indisponibles."; }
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
        int page = WidgetStatus.page(value);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.title, "ORION · " + PAGES[page]);
        v.setTextViewText(R.id.body, body(c, page));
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
            default -> MainActivity.class;
        };
        return new Intent(c, activity);
    }

    private static void render(Context c, AppWidgetManager manager, int id, int value) {
        manager.updateAppWidget(id, views(c, id, value));
    }

    static void renderAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, OrionWidget.class));
        SharedPreferences p = c.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE);
        var settings = p.getAll();
        int enabled = WidgetSettings.enabled(settings, PAGE_MASK);
        for (int id : ids) render(c, m, id, WidgetStatus.selectedPage(WidgetSettings.selected(settings, "p" + id), enabled));
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        LocalAlertNotifications.restoreSchedule(c);
        renderAll(c);
        requestRefresh(c);
    }

    @Override public void onDeleted(Context c, int[] ids) {
        SharedPreferences.Editor e = c.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE).edit();
        for (int id : ids) e.remove("p" + id);
        e.apply();
    }

    @Override public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        if (!NEXT.equals(i.getAction())) return;
        int id = i.getIntExtra("id", -1);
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
