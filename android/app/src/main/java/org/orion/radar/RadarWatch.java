package org.orion.radar;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** One explicit private watch. No dependency on editorial alerts or price data. */
final class RadarWatch {
    static final int JOB = 1052;
    private static final int NOTICE = 1053;
    private static final String CHANNEL = "orion_local_radar";
    private RadarWatch() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("private_radar_watch", Context.MODE_PRIVATE);
    }
    static synchronized String query(Context c) {
        Object raw = prefs(c).getAll().get("query");
        return raw instanceof String q && q.length() <= RadarHeadlineSearch.MAX_QUERY ? q : "";
    }
    private static boolean allowed(Context c) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        NotificationChannel channel = m == null ? null : m.getNotificationChannel(CHANNEL);
        return channel != null && channel.getImportance() != NotificationManager.IMPORTANCE_NONE
                && LocalAlertNotifications.allowed(c);
    }
    private static boolean schedule(Context c) {
        JobScheduler jobs = c.getSystemService(JobScheduler.class);
        if (jobs == null) return false;
        JobInfo existing = jobs.getPendingJob(JOB);
        if (existing != null && existing.isPeriodic() && existing.isPersisted()
                && existing.getIntervalMillis() == 3600000L
                && existing.getNetworkType() == JobInfo.NETWORK_TYPE_ANY
                && existing.getService().equals(new ComponentName(c, PublicAlertRefresh.class))) return true;
        return jobs.schedule(new JobInfo.Builder(JOB, new ComponentName(c, PublicAlertRefresh.class))
                    .setPeriodic(3600000L).setPersisted(true)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build()) == JobScheduler.RESULT_SUCCESS;
    }
    static synchronized boolean restore(Context c) {
        try {
            // Restoring a missing job never resets the filter or the replay guard.
            String q = query(c);
            if (!new RadarHeadlineSearch(q).active() || !allowed(c)) return false;
            Instant since = Instant.parse(prefs(c).getString("since", ""));
            return !since.isAfter(Instant.now()) && schedule(c);
        } catch (RuntimeException unavailable) { return false; }
    }
    static synchronized boolean enable(Context c, String q) {
        try {
            if (q == null || !new RadarHeadlineSearch(q).active() || !LocalAlertNotifications.allowed(c)
                    || !query(c).isEmpty()) return false;
            NotificationManager m = c.getSystemService(NotificationManager.class);
            if (m == null) return false;
            m.createNotificationChannel(new NotificationChannel(CHANNEL,
                    "Veille locale du radar", NotificationManager.IMPORTANCE_DEFAULT));
            if (!allowed(c) || !schedule(c)) return false;
            if (prefs(c).edit().clear().putString("query", q)
                    .putString("since", Instant.now().toString()).commit()) return true;
            disable(c);
        } catch (RuntimeException unavailable) { return false; }
        return false;
    }
    static synchronized void disable(Context c) {
        prefs(c).edit().clear().apply();
        try {
            JobScheduler jobs = c.getSystemService(JobScheduler.class);
            if (jobs != null) jobs.cancel(JOB);
        } catch (RuntimeException ignored) { /* Job also checks consent. */ }
        try {
            NotificationManager m = c.getSystemService(NotificationManager.class);
            if (m != null) m.cancel(NOTICE);
        } catch (RuntimeException ignored) { /* Local consent is already revoked. */ }
    }

    static synchronized void afterRefresh(Context c, SharedPreferences cache, Instant now, BooleanSupplier current) {
        String q = query(c);
        if (q.isEmpty() || !current.getAsBoolean() || !allowed(c)) return;
        Map<String, ?> data = cache.getAll();
        if (data.containsKey("radar_error") || data.containsKey(RadarHeadlines.ERROR)) return;
        RadarHeadlines.Bulletin bulletin = RadarHeadlines.cached(data, now);
        if (bulletin == null) return;
        Map<String, Boolean> healthy = RadarHealth.headlineSources(data, bulletin.checked(), now);
        if (healthy.isEmpty()) return;
        SharedPreferences p = prefs(c);
        Instant since = Instant.parse(p.getString("since", ""));
        var seen = new HashSet<>(p.getStringSet("seen", java.util.Collections.emptySet()));
        var stories = new ArrayList<RadarWatchPolicy.Story>();
        for (var item : bulletin.headlines())
            stories.add(new RadarWatchPolicy.Story(item.id(), item.published(), item.title(), item.source()));
        var hits = RadarWatchPolicy.hits(q, since, bulletin.checked(), now, healthy, stories, seen);
        if (hits.isEmpty() || !current.getAsBoolean()) return;
        seen.addAll(hits);
        // Keep a bounded replay guard. At rollover the accepted check is the new lower bound.
        var edit = p.edit();
        if (seen.size() > 1500) {
            edit.putString("since", bulletin.checked().toString());
            seen.clear();
        }
        if (!edit.putStringSet("seen", seen).commit() || !current.getAsBoolean() || !allowed(c)) return;
        PendingIntent open = PendingIntent.getActivity(c, NOTICE,
                new Intent(c, PublicRadarActivity.class).putExtra("show_private_watch", true),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notice = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("ORION · Veille du radar")
                .setContentText(hits.size() == 1 ? "Un nouveau titre correspond au filtre local."
                        : hits.size() + " nouveaux titres correspondent au filtre local.")
                .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true)
                .setContentIntent(open).build();
        NotificationManager m = c.getSystemService(NotificationManager.class);
        if (android.os.Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(
                android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return;
        if (m != null && current.getAsBoolean()) m.notify(NOTICE, notice);
    }
}
