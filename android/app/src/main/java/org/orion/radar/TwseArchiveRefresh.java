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

/** Opt-in, bounded descriptive collection on the existing public refresh job. */
final class TwseArchiveRefresh {
    static final String LABEL = "Conserver automatiquement les séances TWSE (TSMC et Hon Hai)";
    private static final String ENABLED = "enabled";
    private static final String ATTEMPT = "attempt";
    private static final String RESULT = "result";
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

    static String status(Context context) {
        if (!enabled(context)) return "Collecte descriptive automatique désactivée.";
        try {
            var values = prefs(context).getAll();
            if (!values.containsKey(ATTEMPT)) return "Aucune tentative automatique enregistrée.";
            Object raw = values.get(ATTEMPT);
            if (!(raw instanceof String value)) throw new IllegalArgumentException();
            LocalDate day = LocalDate.parse(value);
            if (day.isAfter(TwseDailyQuote.marketDate(java.time.Instant.now()))) throw new IllegalArgumentException();
            Object outcome = values.get(RESULT);
            String message = "Résultat non confirmé";
            if ("0".equals(outcome)) message = "Aucun historique confirmé (flux indisponible, ancien ou invalide)";
            if ("1".equals(outcome)) message = "Un historique confirmé pour cette séance";
            if ("2".equals(outcome)) message = "Deux historiques confirmés pour cette séance";
            return "Dernière tentative automatique : " + day + " (Taïwan). " + message + ".";
        } catch (RuntimeException invalid) { return "État de collecte illisible : vérifier l’horloge et les données locales."; }
    }

    static void refresh(Context context, TwseQuoteActivity.QuoteReader reader, Clock clock,
                        BooleanSupplier active) {
        try {
            var now = clock.instant().atZone(TAIPEI);
            LocalDate day = now.toLocalDate();
            if (now.toLocalTime().isBefore(AFTER) || now.getDayOfWeek() == DayOfWeek.SATURDAY
                    || now.getDayOfWeek() == DayOfWeek.SUNDAY) return;
            final long lease;
            synchronized (TwseQuoteActivity.class) {
                if (!active.getAsBoolean() || !enabled(context)) return;
                var store = prefs(context);
                var state = store.getAll();
                if (state.containsKey(ATTEMPT)) {
                    Object raw = state.get(ATTEMPT);
                    if (!(raw instanceof String value) || !LocalDate.parse(value).isBefore(day)) return;
                }
                // Persist the attempt BEFORE networking; no retries on this Taipei day,
                // including a process restart, denial, interruption or HTTP error.
                if (!store.edit().putString(ATTEMPT, day.toString()).putString(RESULT, "pending").commit()) return;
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
                            if (cache.edit().putString(key, history).commit()) confirmed++;
                        } catch (Exception invalid) { /* one pilot does not hide the other */ }
                    }
                }
                if (active.getAsBoolean()) prefs(context).edit().putString(RESULT, Integer.toString(confirmed)).commit();
            }
        } catch (RuntimeException invalid) {
            // Fail closed on malformed preferences, clock or unavailable storage.
            // Other public feed results must remain independent.
        }
    }
}
