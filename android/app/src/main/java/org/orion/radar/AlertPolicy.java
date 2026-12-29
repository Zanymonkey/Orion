package org.orion.radar;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;

final class AlertPolicy {
    private static final Duration MAX_AGE = Duration.ofHours(48);
    private AlertPolicy() {}

    record Cursor(Instant since, Instant seen) {}
    record PriorityAlert(String id, Instant published, String title) {}
    record Batch(Instant newest, int count, List<String> titles) {}

    private record Publication(String id, Instant date) {}

    // Validate every normalized publication, even outside the retained window.
    // Older versions of one ID remain admissible; tied conflicting copies do not.
    static <T> List<T> uniqueNewest(List<T> entries, java.util.function.Function<T, String> id,
                                     java.util.function.Function<T, Instant> date, int limit) {
        var copies = new java.util.HashMap<Publication, T>();
        for (T entry : entries) {
            T previous = copies.putIfAbsent(new Publication(id.apply(entry), date.apply(entry)), entry);
            if (previous != null && !previous.equals(entry))
                throw new IllegalArgumentException("Conflicting public alert copies");
        }
        var ordered = new ArrayList<>(copies.values());
        ordered.sort(Comparator.comparing(date).reversed().thenComparing(id));
        var seen = new java.util.HashSet<String>();
        var unique = new ArrayList<T>();
        for (T entry : ordered) {
            if (seen.add(id.apply(entry))) unique.add(entry);
            if (unique.size() == limit) break;
        }
        return unique;
    }

    // Android JSONObject getters may coerce numbers and strings. Require the
    // actual wire types for mandatory fields before accepting a bulletin.
    static void requireSchema(Object version) {
        if (!(version instanceof Integer || version instanceof Long)
                || ((Number) version).longValue() != 1L)
            throw new IllegalArgumentException("Schéma d’alertes inconnu.");
    }

    static String requiredText(Object value) {
        if (!(value instanceof String text))
            throw new IllegalArgumentException("Champ d’alerte publique invalide.");
        return text;
    }

    /** Caller passes the unique high-priority items from the bounded, validated bulletin. */
    static Batch batch(Cursor cursor, Instant feedDate, List<PriorityAlert> alerts, Instant now) {
        if (cursor == null || alerts == null || alerts.isEmpty()) return null;
        var eligible = new ArrayList<PriorityAlert>();
        for (PriorityAlert alert : alerts) {
            if (alert.title() != null && !alert.title().isEmpty()
                    && shouldNotify(cursor.since(), cursor.seen(), feedDate, alert.published(), now))
                eligible.add(alert);
        }
        if (eligible.isEmpty()) return null;
        eligible.sort(Comparator.comparing(PriorityAlert::published).reversed().thenComparing(PriorityAlert::id));
        var titles = new LinkedHashSet<String>();
        for (PriorityAlert alert : eligible) {
            titles.add(alert.title());
            if (titles.size() == 3) break;
        }
        return new Batch(eligible.get(0).published(), eligible.size(),
                Collections.unmodifiableList(new ArrayList<>(titles)));
    }

    // Once persisted, a cursor is never rolled back, even if delivery is cancelled.
    static boolean persistForDelivery(java.util.function.BooleanSupplier current,
                                      java.util.function.BooleanSupplier persist) {
        return current.getAsBoolean() && persist.getAsBoolean() && current.getAsBoolean();
    }

    // Invalid local consent state must not cause replay or invalidate a good bulletin.
    static Cursor cursor(Object sinceValue, Object seenValue, Instant now) {
        if (!(sinceValue instanceof String sinceText) || !(seenValue instanceof String seenText) || now == null) return null;
        try {
            Instant since = Instant.parse(sinceText), seen = Instant.parse(seenText);
            return seen.isBefore(since) || seen.isAfter(now) ? null : new Cursor(since, seen);
        } catch (RuntimeException e) { return null; }
    }

    static boolean notOlder(Instant incoming, String cached) {
        return notOlder(incoming, cached, null);
    }

    // Preserve both independently readable dates; a corrupt preference is not a rollback permit.
    static boolean notOlder(Instant incoming, Object cached, Instant bulletinDate) {
        if (incoming == null || (bulletinDate != null && incoming.isBefore(bulletinDate))) return false;
        if (!(cached instanceof String text) || text.isEmpty()) return true;
        try { return !incoming.isBefore(Instant.parse(text)); }
        catch (RuntimeException e) { return true; }
    }

    static boolean hasRefreshError(Object value) {
        return value != null && (!(value instanceof String text) || !text.isEmpty());
    }

    static String deliveryStatus(boolean optedIn, boolean systemAllowed, boolean channelAllowed, boolean scheduled) {
        if (!optedIn) return "Désactivées dans ORION";
        if (!systemAllowed) return "Bloquées par les réglages Android";
        if (!channelAllowed) return "Canal de notification désactivé ou absent";
        if (!scheduled) return "Actualisation non planifiée : réessayer la planification des notifications";
        return "Activées · actualisation planifiée par Android (délai variable)";
    }

    static boolean shouldNotify(Instant since, Instant seen, Instant feedDate,
                                Instant published, Instant now) {
        return since != null && seen != null && published != null && feedDate != null && now != null
                && !seen.isBefore(since) && !seen.isAfter(now)
                && published.isAfter(since) && published.isAfter(seen)
                && !published.isAfter(now) && !published.isAfter(feedDate)
                && !published.isBefore(now.minus(MAX_AGE))
                && !feedDate.isAfter(now) && !feedDate.isBefore(now.minus(MAX_AGE));
    }
}
