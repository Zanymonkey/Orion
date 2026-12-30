package org.orion.radar;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.StringReader;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.function.BooleanSupplier;
import static org.orion.radar.TwseArchiveStatus.ENABLED;
import static org.orion.radar.TwseArchiveStatus.ATTEMPT;
import static org.orion.radar.TwseArchiveStatus.RESULT;

/** Opt-in, bounded descriptive collection on the existing public refresh job. */
final class TwseArchiveRefresh {
    static final String LABEL = "Conserver automatiquement les séances TWSE (TSMC et Hon Hai)";
    private static final ZoneId TAIPEI = ZoneId.of("Asia/Taipei");
    private static final LocalTime AFTER = LocalTime.of(15, 37);
    // Guarded by TwseQuoteActivity.class, also used by manual archive writes and erase.
    private static long revision;

    private TwseArchiveRefresh() {}

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("twse_archive_refresh_v1", Context.MODE_PRIVATE);
    }

    static boolean enabled(Context context) {
        try { return Boolean.TRUE.equals(prefs(context).getAll().get(ENABLED)); }
        catch (RuntimeException unavailable) { return false; }
    }

    static boolean setEnabled(Context context, boolean enabled) {
        synchronized (TwseQuoteActivity.class) {
            revision++;
            try { return prefs(context).edit().putBoolean(ENABLED, enabled).commit(); }
            catch (RuntimeException unavailable) { return false; }
        }
    }

    static TwseArchiveStatus.State state(Context context, LocalDate today) {
        try { return TwseArchiveStatus.read(prefs(context).getAll(), today); }
        catch (RuntimeException unavailable) { return TwseArchiveStatus.unavailable(); }
    }

    static String status(Context context) {
        return state(context, TwseDailyQuote.marketDate(java.time.Instant.now())).detail();
    }

    static void refresh(Context context, TwseQuoteActivity.QuoteReader reader, Clock clock,
                        BooleanSupplier active) {
        refresh(context, reader, clock, active, PositionSessionNotice::afterArchive);
    }

    @FunctionalInterface interface SessionObserver {
        void accepted(Context context, TwseDailyQuote quote, java.time.Instant now, BooleanSupplier active);
    }

    static void refresh(Context context, TwseQuoteActivity.QuoteReader reader, Clock clock,
                        BooleanSupplier active, SessionObserver observer) {
        try {
            var now = clock.instant().atZone(TAIPEI);
            LocalDate day = now.toLocalDate();
            if (now.toLocalTime().isBefore(AFTER) || now.getDayOfWeek() == DayOfWeek.SATURDAY
                    || now.getDayOfWeek() == DayOfWeek.SUNDAY) return;
            final long lease;
            synchronized (TwseQuoteActivity.class) {
                if (!active.getAsBoolean()) return;
                var store = prefs(context);
                // Use the same typed, civil-date validation as the visible status.
                if (!TwseArchiveStatus.canAttempt(store.getAll(), day)) return;
                // Persist the attempt BEFORE networking; no retries on this Taipei day,
                // including a process restart, denial, interruption or HTTP error.
                var reservation = store.edit().putString(ATTEMPT, day.toString()).putString(RESULT, "pending");
                if (!active.getAsBoolean() || !reservation.commit()) return;
                lease = revision;
            }
            TwseQuoteActivity.Csv csv = null;
            try {
                if (active.getAsBoolean()) csv = reader.get(TwseDailyQuote.URL, true);
            } catch (Exception unavailable) { /* no retry or fallback */ }
            synchronized (TwseQuoteActivity.class) {
                if (lease != revision || !active.getAsBoolean() || !enabled(context)
                        || !day.equals(TwseDailyQuote.marketDate(clock.instant()))) return;
                int confirmed = 0;
                TwseDailyQuote acceptedPositionSession = null;
                if (csv != null && csv.hash() != null && csv.hash().matches("[0-9a-f]{64}")) {
                    for (String code : new String[]{"2330", "2317"}) {
                        if (!active.getAsBoolean()) return;
                        try {
                            var quote = TwseDailyQuote.lookup(new StringReader(csv.text()), code, day);
                            // Do not make an older daily extract look like a new session.
                            if (!day.equals(quote.session())) continue;
                            var incoming = new TwseQuoteCache.Entry(quote, csv.hash());
                            var cache = TwseQuoteActivity.cachePrefs(context);
                            String key = "history:" + code;
                            String history = TwseQuoteCache.appendHistory(cache.getAll().get(key), incoming, day);
                            var pending = cache.edit().putString(key, history);
                            // Parsing and archive construction may outlive the job.
                            if (!active.getAsBoolean()) return;
                            if (pending.commit()) {
                                confirmed++;
                                if ("2330".equals(code)) acceptedPositionSession = quote;
                            }
                        } catch (Exception invalid) { /* one pilot does not hide the other */ }
                    }
                }
                if (active.getAsBoolean() && prefs(context).edit().putString(RESULT, Integer.toString(confirmed)).commit()
                        && acceptedPositionSession != null && PositionSessionNotice.enabled(context))
                    observer.accepted(context, acceptedPositionSession, clock.instant(), active);
            }
        } catch (RuntimeException invalid) {
            // Fail closed on malformed preferences, clock or unavailable storage.
            // Other public feed results must remain independent.
        }
    }
}
