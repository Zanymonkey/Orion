package org.orion.radar;

import java.time.Duration;
import java.time.Instant;

final class AlertPolicy {
    private static final Duration MAX_AGE = Duration.ofHours(48);
    private AlertPolicy() {}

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
        return since != null && seen != null && published != null
                && published.isAfter(since) && published.isAfter(seen)
                && !published.isAfter(now) && !published.isAfter(feedDate)
                && !published.isBefore(now.minus(MAX_AGE))
                && !feedDate.isAfter(now) && !feedDate.isBefore(now.minus(MAX_AGE));
    }
}
