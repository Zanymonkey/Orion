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

    static boolean shouldNotify(Instant since, Instant seen, Instant feedDate,
                                Instant published, Instant now) {
        return since != null && seen != null && published != null
                && published.isAfter(since) && published.isAfter(seen)
                && !published.isAfter(now) && !published.isAfter(feedDate)
                && !published.isBefore(now.minus(MAX_AGE))
                && !feedDate.isAfter(now) && !feedDate.isBefore(now.minus(MAX_AGE));
    }
}
