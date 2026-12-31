package org.orion.radar;

import android.content.SharedPreferences;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** Bounded device-local evidence of completed radar checks, including failures.
 * This is independent of the hosted collection clock and accepted title receipt.
 * It neither schedules work nor participates in notification eligibility.
 */
final class RadarAttempt {
    static final String LAST = "radar_attempt_last";
    static final String PREVIOUS = "radar_attempt_previous";
    static final String RESULT = "radar_attempt_result";

    enum Outcome {
        ACCEPTED("contenu accepté"),
        NO_CONTENT("aucun contenu accepté"),
        UPSTREAM_FAILURE("transport ou contrôle en échec"),
        CONTENT_FAILURE("contenu refusé");

        final String label;
        Outcome(String label) { this.label = label; }
    }

    private RadarAttempt() {}

    private static Instant parse(Object value) {
        if (!(value instanceof String text)) return null;
        try { return Instant.parse(text); }
        catch (RuntimeException invalid) { return null; }
    }

    static synchronized void record(SharedPreferences store, Instant now, Outcome outcome,
                                    BooleanSupplier current) {
        if (!current.getAsBoolean()) return;
        Map<String, ?> snapshot = store.getAll();
        Instant last = parse(snapshot.get(LAST));
        Instant previous = parse(snapshot.get(PREVIOUS));
        SharedPreferences.Editor edit = store.edit().putString(LAST, now.toString())
                .putString(RESULT, outcome.name());
        if (last != null && last.isBefore(now)) {
            edit.putString(PREVIOUS, last.toString());
        } else if (now.equals(last) && previous != null && previous.isBefore(now)) {
            // Same clock tick: retain the last distinct completed check.
            edit.putString(PREVIOUS, previous.toString());
        } else {
            // Missing, malformed or backwards device clock: no interval evidence.
            edit.remove(PREVIOUS);
        }
        if (current.getAsBoolean()) edit.commit();
    }

    static String summary(Map<String, ?> snapshot, Instant now) {
        Instant last = parse(snapshot.get(LAST));
        Object raw = snapshot.get(RESULT);
        if (last == null || last.isAfter(now) || !(raw instanceof String result))
            return "Contrôle local terminé : inconnu";
        try {
            Outcome outcome = Outcome.valueOf(result);
            String summary = "Contrôle local terminé : " + last + " · " + outcome.label;
            Instant previous = parse(snapshot.get(PREVIOUS));
            if (previous != null && previous.isBefore(last))
                summary += " · intervalle observé : " + Duration.between(previous, last).getSeconds() + " s";
            return summary;
        } catch (RuntimeException invalid) {
            return "Contrôle local terminé : inconnu";
        }
    }
}
