package org.orion.radar;

import android.Manifest;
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
import android.content.pm.PackageManager;
import android.os.Build;
import java.time.Instant;
import java.util.List;
import java.util.function.BooleanSupplier;

final class LocalAlertNotifications {
    static final String LABEL = "Notifications des alertes publiques prioritaires";
    private static final String CHANNEL = "orion_public_alerts";
    private static final String SETTINGS = "public_alert_notifications";
    private static final String SINCE = "enabled_since";
    private static final String SEEN = "seen_publication";
    private static final String POST_FAILED = "last_platform_post_failed";
    static final String POST_FAILURE_LABEL = "Dernière tentative d’envoi en échec ; pas de rejeu automatique.";
    private static final int NOTICE_ID = 1043;
    private static final int PERIODIC_JOB_ID = 1044;
    private static final long HOUR = 60 * 60 * 1000L;
    private LocalAlertNotifications() {}

    static SharedPreferences settings(Context c) {
        return c.getSharedPreferences(SETTINGS, Context.MODE_PRIVATE);
    }

    private static AlertPolicy.Cursor cursor(SharedPreferences p, Instant now) {
        var values = p.getAll();
        return AlertPolicy.cursor(values.get(SINCE), values.get(SEEN), now);
    }

    static synchronized boolean enabled(Context c) { return settings(c).contains(SINCE); }

    static boolean allowed(Context c) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        return m != null && m.areNotificationsEnabled()
                && (Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        == PackageManager.PERMISSION_GRANTED);
    }

    private static boolean channelAllowed(NotificationManager manager) {
        NotificationChannel channel = manager == null ? null : manager.getNotificationChannel(CHANNEL);
        return channel != null && channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    /** Local consent is not evidence that Android can deliver notifications. */
    static synchronized String status(Context c) {
        boolean optedIn = enabled(c);
        if (optedIn && cursor(settings(c), Instant.now()) == null)
            return "État local invalide : vérifier l’horloge, puis désactiver et réactiver l’option";
        boolean systemAllowed = optedIn && allowed(c);
        NotificationManager manager = c.getSystemService(NotificationManager.class);
        boolean channel = systemAllowed && channelAllowed(manager);
        JobScheduler scheduler = c.getSystemService(JobScheduler.class);
        boolean scheduled = scheduler != null && scheduler.getPendingJob(PERIODIC_JOB_ID) != null;
        String status = AlertPolicy.deliveryStatus(optedIn, systemAllowed, channel, scheduled);
        if (optedIn && settings(c).contains(POST_FAILED)) status += "\n" + POST_FAILURE_LABEL;
        return status;
    }

    static boolean enable(Context c) {
        return enable(c, () -> ensureSchedule(c));
    }

    // Inject only scheduling in the offline platform test.
    static synchronized boolean enable(Context c, BooleanSupplier schedule) {
        if (!allowed(c)) return false;
        boolean existingConsent = enabled(c);
        if (existingConsent && cursor(settings(c), Instant.now()) == null) return false;
        NotificationManager m = c.getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel(CHANNEL, LABEL, NotificationManager.IMPORTANCE_DEFAULT));
        if (!channelAllowed(m)) return false;
        if (!existingConsent) {
            String baseline = Instant.now().toString();
            if (!settings(c).edit().putString(SINCE, baseline).putString(SEEN, baseline).commit()) return false;
        }
        if (schedule.getAsBoolean()) return true;
        // A failed first opt-in is rolled back; a failed retry must not erase
        // earlier consent, its publication cursor or its diagnostic.
        if (!existingConsent) disable(c);
        return false;
    }

    // Only restore an already consented schedule. A denied or failed retry must
    // neither manufacture consent nor discard the deduplication cursor.
    static synchronized boolean restoreSchedule(Context c) {
        try {
            if (!enabled(c) || cursor(settings(c), Instant.now()) == null
                    || !allowed(c) || !channelAllowed(c.getSystemService(NotificationManager.class))) return false;
            return ensureSchedule(c);
        } catch (IllegalStateException | SecurityException unavailable) {
            return false;
        }
    }

    private static boolean ensureSchedule(Context c) {
        try {
            JobScheduler scheduler = c.getSystemService(JobScheduler.class);
            if (scheduler != null && (scheduler.getPendingJob(PERIODIC_JOB_ID) != null
                    || scheduler.schedule(new JobInfo.Builder(PERIODIC_JOB_ID, new ComponentName(c, PublicAlertRefresh.class))
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPeriodic(HOUR).setPersisted(true).build()) == JobScheduler.RESULT_SUCCESS)) return true;
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ignored) { /* retry on next wake */ }
        return false;
    }

    static synchronized void disable(Context c) {
        settings(c).edit().remove(SINCE).remove(SEEN).remove(POST_FAILED).apply();
        JobScheduler scheduler = c.getSystemService(JobScheduler.class);
        if (scheduler != null) scheduler.cancel(PERIODIC_JOB_ID);
        NotificationManager m = c.getSystemService(NotificationManager.class);
        if (m != null) m.cancel(NOTICE_ID);
    }

    static void afterFeed(Context c, Instant date, List<AlertPolicy.PriorityAlert> alerts) {
        afterFeed(c, date, alerts, () -> true);
    }

    static void afterFeed(Context c, Instant date, List<AlertPolicy.PriorityAlert> alerts,
                          BooleanSupplier current) {
        afterFeed(c, date, alerts, current, (manager, notice) -> manager.notify(NOTICE_ID, notice));
    }

    // Replace only the final platform call in offline instrumented tests.
    static synchronized void afterFeed(Context c, Instant date, List<AlertPolicy.PriorityAlert> alerts,
                                       BooleanSupplier current,
                                       java.util.function.BiConsumer<NotificationManager, Notification> post) {
        // The caller may have waited for this monitor while its refresh was stopped.
        if (!current.getAsBoolean() || alerts.isEmpty() || !enabled(c)) return;
        SharedPreferences p = settings(c);
        Instant now = Instant.now();
        AlertPolicy.Batch batch = AlertPolicy.batch(cursor(p, now), date, alerts, now);
        if (batch == null) return;
        // Persist before delivery; a stopped run cannot post after a completed
        // commit, and a committed cursor is never rolled back to replay the batch.
        if (!AlertPolicy.persistForDelivery(current,
                () -> p.edit().putString(SEEN, batch.newest().toString()).commit()) || !allowed(c)) return;
        NotificationManager m = c.getSystemService(NotificationManager.class);
        // Keep the existing no-replay policy if the system or channel blocks delivery.
        if (!channelAllowed(m)) return;
        Intent open = new Intent(c, PublicAlertsActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap = PendingIntent.getActivity(c, NOTICE_ID, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String firstTitle = batch.titles().get(0);
        Notification.Builder notice = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentText(firstTitle)
                .setContentIntent(tap)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setAutoCancel(true);
        if (batch.count() == 1) {
            notice.setContentTitle("ORION · Alerte publique prioritaire")
                    .setStyle(new Notification.BigTextStyle().bigText(firstTitle));
        } else {
            var digest = new Notification.InboxStyle().setSummaryText("Voir le bulletin");
            for (String line : batch.titles()) digest.addLine(line);
            notice.setContentTitle("ORION · " + batch.count() + " alertes prioritaires").setStyle(digest);
        }
        Notification prepared = notice.build();
        // Building the notification and reading platform settings may take time.
        if (!current.getAsBoolean()) return;
        try {
            post.accept(m, prepared);
        } catch (RuntimeException unavailable) {
            // No rollback or immediate retry: the publication is already consumed.
            // Store only a fixed private diagnostic, never the alert or exception.
            p.edit().putBoolean(POST_FAILED, true).apply();
            android.util.Log.w("ORION", "Public notification platform post failed");
            return;
        }
        // A successful submission is not proof of display or delivery to the user.
        // No-op or blocked refreshes do not erase the last observed post failure.
        if (p.contains(POST_FAILED)) p.edit().remove(POST_FAILED).apply();
    }
}
