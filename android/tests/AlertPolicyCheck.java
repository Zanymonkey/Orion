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
        check(AlertPolicy.deliveryStatus(true, true, true, false).equals(
                "Actualisation non planifiée : réessayer la planification des notifications"),
                "A missing schedule directs existing consent to retry, not opt out");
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
        var items = java.util.List.of(
                new AlertPolicy.PriorityAlert("b", published, "B"),
                new AlertPolicy.PriorityAlert("older", published.minusSeconds(1), "Older"),
                new AlertPolicy.PriorityAlert("a", published, "A"),
                new AlertPolicy.PriorityAlert("seen", since, "Seen"),
                new AlertPolicy.PriorityAlert("future", feed.plusSeconds(1), "Not in this edition"));
        var batch = AlertPolicy.batch(new AlertPolicy.Cursor(since, since), feed, items, now);
        check(batch != null && batch.count() == 3 && batch.newest().equals(published)
                && batch.titles().equals(java.util.List.of("A", "B", "Older")), "One stable digest of all new eligible entries");
        check(AlertPolicy.batch(new AlertPolicy.Cursor(since, published), feed, items, now) == null, "Replayed edition and equal dates do not notify");
        check(AlertPolicy.batch(null, feed, items, now) == null, "Invalid cursor fails closed");
        check(AlertPolicy.batch(new AlertPolicy.Cursor(since, since), now.plusSeconds(1), items, now) == null, "Future feed fails closed");
        check(AlertPolicy.batch(new AlertPolicy.Cursor(old.minusSeconds(1), old.minusSeconds(1)), old,
                java.util.List.of(new AlertPolicy.PriorityAlert("stale", old, "Stale")), now) == null, "Stale feed fails closed");
        check(AlertPolicy.batch(new AlertPolicy.Cursor(since, since), feed, java.util.List.of(), now) == null, "Empty priority lot");
        var repeatedTitle = new java.util.ArrayList<>(items);
        repeatedTitle.add(new AlertPolicy.PriorityAlert("aa", published, "A"));
        repeatedTitle.add(new AlertPolicy.PriorityAlert("fourth", published.minusSeconds(2), "Fourth line"));
        batch = AlertPolicy.batch(new AlertPolicy.Cursor(since, since), feed, repeatedTitle, now);
        check(batch.count() == 5 && batch.titles().size() == 3
                        && batch.titles().equals(java.util.List.of("A", "B", "Older")),
                "Different events retain their count; display at most three distinct titles");
        java.util.Collections.reverse(repeatedTitle);
        check(batch.equals(AlertPolicy.batch(new AlertPolicy.Cursor(since, since), feed, repeatedTitle, now)),
                "Wire reordering cannot change the digest");
        var a = new AlertPolicy.PriorityAlert("a", published, "A");
        var b = new AlertPolicy.PriorityAlert("b", published, "B");
        var older = new AlertPolicy.PriorityAlert("a", published.minusSeconds(1), "Old");
        check(AlertPolicy.uniqueNewest(java.util.List.of(b, a, a, older), AlertPolicy.PriorityAlert::id,
                AlertPolicy.PriorityAlert::published, 50).equals(java.util.List.of(a, b)), "Identical copies and older revisions");
        check(AlertPolicy.uniqueNewest(java.util.List.of(older, a, b, a), AlertPolicy.PriorityAlert::id,
                AlertPolicy.PriorityAlert::published, 50).equals(java.util.List.of(a, b)), "Stable wire reordering");
        check(AlertPolicy.uniqueNewest(java.util.List.of(b, a, older), AlertPolicy.PriorityAlert::id,
                AlertPolicy.PriorityAlert::published, 1).equals(java.util.List.of(a)), "Bounded retention");
        check(AlertPolicy.uniqueNewest(java.util.List.<AlertPolicy.PriorityAlert>of(), AlertPolicy.PriorityAlert::id,
                AlertPolicy.PriorityAlert::published, 50).isEmpty(), "Empty bulletin");
        var conflicting = new AlertPolicy.PriorityAlert("a", published, "Different");
        for (var pair : java.util.List.of(java.util.List.of(a, conflicting), java.util.List.of(conflicting, a),
                java.util.List.of(a, b, older, new AlertPolicy.PriorityAlert("a", older.published(), "Different old")))) {
            boolean rejected = false;
            try { AlertPolicy.uniqueNewest(pair, AlertPolicy.PriorityAlert::id, AlertPolicy.PriorityAlert::published, 1); }
            catch (IllegalArgumentException expected) { rejected = true; }
            check(rejected, "Ambiguous publication rejected even outside the retained window");
        }
        var active = new java.util.concurrent.atomic.AtomicBoolean(false);
        var writes = new java.util.concurrent.atomic.AtomicInteger();
        check(!AlertPolicy.persistForDelivery(active::get, () -> { writes.incrementAndGet(); return true; })
                && writes.get() == 0, "Cancel before persistence");
        active.set(true);
        check(!AlertPolicy.persistForDelivery(active::get, () -> { writes.incrementAndGet(); return false; })
                && writes.get() == 1, "Failed persistence");
        check(!AlertPolicy.persistForDelivery(active::get, () -> {
            writes.incrementAndGet(); active.set(false); return true;
        }) && writes.get() == 2, "Cancel during persistence");
        active.set(true);
        check(AlertPolicy.persistForDelivery(active::get, () -> { writes.incrementAndGet(); return true; })
                && writes.get() == 3, "Successful persistence");
        System.out.println("47 existing public-alert checks, 7 publication identity scenarios and 4 delivery checks passed");
    }
}
