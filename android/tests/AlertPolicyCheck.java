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
        System.out.println("11 public-alert policy checks passed");
    }
}
