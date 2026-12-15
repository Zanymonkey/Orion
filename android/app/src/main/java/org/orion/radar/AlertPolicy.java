package org.orion.radar;

import java.time.Duration;
import java.time.Instant;

final class AlertPolicy {
    private static final Duration MAX_AGE = Duration.ofHours(48);
    private AlertPolicy() {}

    record Cursor(Instant since, Instant seen) {}

    // Invalid local consent state must not cause replay or invalidate a good bulletin.
    static Cursor cursor(Object sinceValue, Object seenValue, Instant now) {
        if (!(sinceValue instanceof String sinceText) || !(seenValue instanceof String seenText) || now == null) return null;
        try {
            Instant since = Instant.parse(sinceText), seen = Instant.parse(seenText);
            return seen.isBefore(since) || seen.isAfter(now) ? null : new Cursor(since, seen);
        } catch (RuntimeException e) { return null; }
    }

    static boolean notOlder(Instant incoming, String cached) {
        if (cached == null || cached.isEmpty()) return true;
        try { return !incoming.isBefore(Instant.parse(cached)); }
        catch (RuntimeException e) { return true; }
    }

    static String deliveryStatus(boolean optedIn, boolean systemAllowed, boolean channelAllowed, boolean scheduled) {
        if (!optedIn) return "Désactivées dans ORION";
        if (!systemAllowed) return "Bloquées par les réglages Android";
        if (!channelAllowed) return "Canal de notification désactivé ou absent";
        if (!scheduled) return "Actualisation non planifiée : désactiver puis réactiver l’option";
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
