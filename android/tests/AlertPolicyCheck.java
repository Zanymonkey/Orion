package org.orion.radar;

import java.time.Instant;

public final class AlertPolicyCheck {
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
    public static void main(String[] args) {
        Instant now = Instant.parse("2026-12-14T12:00:00Z");
        Instant since = now.minusSeconds(600);
        Instant published = now.minusSeconds(60);
        Instant feed = now.minusSeconds(20);
        check(AlertPolicy.shouldNotify(since, since, feed, published, now), "New priority");
        check(!AlertPolicy.shouldNotify(null, since, feed, published, now), "Default off");
        check(!AlertPolicy.shouldNotify(since, published, feed, published, now), "No repeat");
        check(!AlertPolicy.shouldNotify(since, since, feed, since, now), "No initial backlog");
        check(!AlertPolicy.shouldNotify(since, since, now.plusSeconds(5), published, now), "Future snapshot");
        check(!AlertPolicy.shouldNotify(since, since, feed, now, now), "Publication after snapshot");
        Instant old = now.minusSeconds(180_000);
        check(!AlertPolicy.shouldNotify(old.minusSeconds(1), old.minusSeconds(1), old, old, now), "Stale snapshot");
        check(!AlertPolicy.shouldNotify(old.minusSeconds(1), old.minusSeconds(1), feed, old, now), "Stale publication");
        check(!AlertPolicy.notOlder(old, feed.toString()), "Reject cache rollback");
        check(AlertPolicy.notOlder(feed, feed.toString()), "Same timestamp allowed for correction");
        check(AlertPolicy.notOlder(feed, "invalid"), "Replace invalid cache");
        for (int mask = 0; mask < 16; mask++) {
            boolean optIn = (mask & 1) != 0, system = (mask & 2) != 0;
            boolean channel = (mask & 4) != 0, scheduled = (mask & 8) != 0;
            String result = AlertPolicy.deliveryStatus(optIn, system, channel, scheduled);
            String prefix = !optIn ? "Désactivées" : !system ? "Bloquées" : !channel ? "Canal" : !scheduled ? "Actualisation non" : "Activées";
            check(result.startsWith(prefix), "Delivery state " + mask);
        }
        var cursor = AlertPolicy.cursor(since.toString(), published.toString(), now);
        check(cursor != null && cursor.since().equals(since) && cursor.seen().equals(published), "Preserve valid cursor");
        check(AlertPolicy.cursor(now.toString(), now.toString(), now) != null, "Initial cursor equality");
        check(AlertPolicy.cursor(null, published.toString(), now) == null, "Missing consent");
        check(AlertPolicy.cursor(since.toString(), null, now) == null, "Missing seen cursor");
        check(AlertPolicy.cursor(since.toString(), 7, now) == null, "Wrong preference type");
        check(AlertPolicy.cursor("invalid", published.toString(), now) == null, "Malformed consent");
        check(AlertPolicy.cursor(since.toString(), "invalid", now) == null, "Malformed seen cursor");
        check(AlertPolicy.cursor(published.toString(), since.toString(), now) == null, "Reversed cursor");
        check(AlertPolicy.cursor(since.toString(), now.plusSeconds(1).toString(), now) == null, "Clock rollback");
        check(!AlertPolicy.shouldNotify(since, since, null, published, now), "Missing bulletin date");
        check(!AlertPolicy.shouldNotify(since, since, feed, published, null), "Missing clock");
        check(!AlertPolicy.shouldNotify(published, since, feed, feed, now), "Reversed cursor cannot notify");
        System.out.println("39 public-alert policy checks passed");
    }
}
