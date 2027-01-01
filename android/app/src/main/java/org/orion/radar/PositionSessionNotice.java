package org.orion.radar;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.function.BooleanSupplier;

/** A private request to review a newly observed session, never a price or threshold alert. */
final class PositionSessionNotice {
    static final String LABEL = "Me prévenir d’une nouvelle séance TWSE à vérifier";
    private static final String CHANNEL = "orion_position_review";
    private static final int NOTICE = 1055;
    private static final String CURSOR = "consumed_day";
    // Serializes the position snapshot and submission against local position writes.
    // Always acquired after the archive lock, never the other way round.
    static final Object POSITION_LOCK = new Object();
    private PositionSessionNotice() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("private_position_session_notice", Context.MODE_PRIVATE);
    }

    static boolean enabled(Context c) {
        try { return prefs(c).contains(CURSOR); }
        catch (RuntimeException unavailable) { return false; }
    }

    // Consent starts at the current Taipei day; no replay on enable or re-enable.
    static boolean enable(Context c, Instant now) {
        synchronized (TwseQuoteActivity.class) {
            try {
                if (enabled(c)) return false;
                LocalDate day = TwseDailyQuote.marketDate(now);
                if (!TwseDailyQuote.civil(day)) return false;
                NotificationManager manager = c.getSystemService(NotificationManager.class);
                if (manager == null) return false;
                manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                        "Vérifications locales", NotificationManager.IMPORTANCE_DEFAULT));
                return prefs(c).edit().putString(CURSOR, day.toString()).commit();
            } catch (RuntimeException unavailable) { return false; }
        }
    }

    static boolean disable(Context c) {
        synchronized (TwseQuoteActivity.class) {
            try {
                if (!prefs(c).edit().clear().commit()) return false;
                NotificationManager manager = c.getSystemService(NotificationManager.class);
                if (manager != null) manager.cancel(NOTICE);
                return true;
            } catch (RuntimeException unavailable) { return false; }
        }
    }

    // Collection consent is independent from review consent. A withdrawal must
    // remove the visible notification without resetting the deduplication cursor.
    static void cancelForCollectionWithdrawal(Context c) {
        cancelNotice(c);
    }

    private static void cancelNotice(Context c) {
        try {
            NotificationManager manager = c.getSystemService(NotificationManager.class);
            if (manager != null) manager.cancel(NOTICE);
        } catch (RuntimeException unavailable) { /* no further delivery without collection consent */ }
    }

    // Called only after a committed local write, while holding POSITION_LOCK.
    // A deleted/incompatible position or a reconciled session no longer needs
    // this notice. Keep the consent and cursor, even when the notice is removed.
    static void positionChanged(Context c, String key, PositionBook.Position position) {
        if (!"XTAI:2330 TWD".equals(key)) return;
        try {
            if (!PositionBook.eligibleTwseRefresh(position)) {
                cancelNotice(c);
                return;
            }
            var associated = position.quote();
            LocalDate consumed = cursor(c, associated.date());
            if (consumed == null) return;
            var copies = TwseQuoteActivity.cachePrefs(c).getAll();
            if (TwseQuoteCache.reviewSession(copies.get("history:2330"), copies.get("2330"),
                    associated.date(), associated.close(),
                    associated.comparison(), associated.date()) == null) cancelNotice(c);
        } catch (RuntimeException unavailable) { /* do not dismiss a review on ambiguous data */ }
    }

    static String status(Context c) {
        try {
            if (!enabled(c)) return "Vérification de séance : désactivée.";
            LocalDate today = TwseDailyQuote.marketDate(Instant.now());
            if (cursor(c, today) == null)
                return "État local invalide : vérifier l’horloge, puis désactiver et réactiver l’option.";
            if (!TwseArchiveRefresh.enabled(c)) return "En attente du consentement à la collecte TWSE dans les réglages.";
            NotificationManager m = c.getSystemService(NotificationManager.class);
            NotificationChannel channel = m == null ? null : m.getNotificationChannel(CHANNEL);
            if (!LocalAlertNotifications.allowed(c) || channel == null
                    || channel.getImportance() == NotificationManager.IMPORTANCE_NONE)
                return "Notifications bloquées par Android : vérifier ses réglages.";
            return TwseArchiveRefresh.scheduled(c)
                    ? "Vérification locale active lors de la collecte ; aucun signal de seuil automatique."
                    : "Planification autonome non confirmée : rouvrir ORION. Aucun signal de seuil automatique.";
        } catch (RuntimeException unavailable) { return "État local indisponible."; }
    }

    private static LocalDate cursor(Context c, LocalDate today) {
        try {
            Object value = prefs(c).getAll().get(CURSOR);
            if (!(value instanceof String text)) return null;
            LocalDate day = LocalDate.parse(text);
            return TwseDailyQuote.civil(day) && day.toString().equals(text) && !day.isAfter(today) ? day : null;
        } catch (RuntimeException unavailable) { return null; }
    }

    static void afterArchive(Context c, TwseDailyQuote quote, Instant now, BooleanSupplier current) {
        afterArchive(c, quote, now, current, () -> post(c, now));
    }

    // The test replaces only the final platform submission. No private information is sent.
    static void afterArchive(Context c, TwseDailyQuote quote, Instant now,
                             BooleanSupplier current, Runnable deliver) {
        synchronized (TwseQuoteActivity.class) {
            try {
                if (!enabled(c) || !TwseArchiveRefresh.enabled(c) || !current.getAsBoolean()) return;
                LocalDate today = TwseDailyQuote.marketDate(now);
                LocalDate consumed = cursor(c, today);
                if (consumed == null || quote == null || !"2330".equals(quote.code())
                        || !today.equals(quote.session()) || !today.isAfter(consumed)) return;
                // This source is descriptive. Read the eligible position only; never
                // compare prices or change quantity, associated quote, basis or thresholds.
                synchronized (POSITION_LOCK) {
                    PositionBook.Position position = new PositionBook(c).get("XTAI:2330 TWD");
                    if (!PositionBook.eligibleTwseRefresh(position) || !position.quote().date().isBefore(today)) return;
                    if (!current.getAsBoolean() || !prefs(c).edit().putString(CURSOR, today.toString()).commit()) return;
                    if (current.getAsBoolean()) deliver.run();
                    // Commit before delivery: a killed process or denied notification never replays.
                }
            } catch (Exception unavailable) { /* Fail closed; archive and other sources remain independent. */ }
        }
    }

    // A session notice is not a permanent reminder. Its replacement or removal
    // must not alter the persisted deduplication cursor or the private position.
    static long sessionNoticeLifetime(Instant now) {
        LocalDate day = TwseDailyQuote.marketDate(now);
        if (!TwseDailyQuote.civil(day)) return 0;
        return Duration.between(now, day.plusDays(1).atStartOfDay(ZoneId.of("Asia/Taipei")).toInstant()).toMillis();
    }

    private static void post(Context c, Instant now) {
        long lifetime = sessionNoticeLifetime(now);
        if (lifetime <= 0 || !LocalAlertNotifications.allowed(c)) return;
        NotificationManager m = c.getSystemService(NotificationManager.class);
        NotificationChannel channel = m == null ? null : m.getNotificationChannel(CHANNEL);
        if (channel == null || channel.getImportance() == NotificationManager.IMPORTANCE_NONE) return;
        PendingIntent open = PendingIntent.getActivity(c, NOTICE, new Intent(c, PositionsActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notice = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("ORION")
                .setContentText("Une vérification locale est disponible.")
                .setVisibility(Notification.VISIBILITY_SECRET)
                .setTimeoutAfter(lifetime)
                .setAutoCancel(true).setContentIntent(open).build();
        m.notify(NOTICE, notice);
    }
}
