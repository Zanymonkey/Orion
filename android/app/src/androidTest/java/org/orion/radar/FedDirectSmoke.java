package org.orion.radar;

import android.content.Context;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

/** Only synthetic RSS; no requests, credentials, prices, or private inputs. */
final class FedDirectSmoke {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    private static final Instant NOW = Instant.parse("2026-12-30T20:00:00Z");
    private static final String ITEM = "<item><title>Test monetary release</title>"
            + "<link>https://www.federalreserve.gov/newsevents/pressreleases/monetary20261230a.htm</link>"
            + "<pubDate>Wed, 30 Dec 2026 19:00:00 GMT</pubDate><description>Never retain body</description></item>";
    private static java.util.List<FedRss.Entry> parse(String xml) throws Exception {
        return FedRss.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), NOW);
    }
    static void run(Context c) throws Exception {
        String start = "<rss version='2.0'><channel>", end = "</channel></rss>";
        var rows = parse(start + ITEM + ITEM + end);
        check(rows.size() == 1, "Duplicate official URL collapses");
        for (String invalid : new String[]{start + end,
                "<rss><channel/><other>" + ITEM + "</other></rss>",
                "<rss><channel/>" + ITEM + "</rss>",
                "<rss><channel/><channel>" + ITEM + "</channel></rss>",
                "<!DOCTYPE rss SYSTEM 'https://example.invalid/x'>" + start + ITEM + end,
                start + ITEM.replace("www.federalreserve.gov", "example.invalid") + end,
                start + ITEM.replace("19:00:00", "21:00:00") + end,
                start + ITEM + ITEM.replace("Test monetary release", "Conflicting title") + end}) {
            boolean rejected = false;
            try { parse(invalid); } catch (Exception expected) { rejected = true; }
            check(rejected, "Unsafe or conflicting feed rejected");
        }
        var p = c.getSharedPreferences("fed_direct_synthetic_smoke", Context.MODE_PRIVATE);
        p.edit().clear().commit();
        try {
            AtomicInteger reads = new AtomicInteger();
            PublicFeedCycle.CheckedRead<java.util.List<FedRss.Entry>> source = () -> { reads.incrementAndGet(); return rows; };
            FedDirect.refresh(p, source, () -> NOW, () -> true);
            check(reads.get() == 0, "No consent, no network");
            check(FedDirect.setConsent(p, true), "Consent saved");
            FedDirect.refresh(p, source, () -> NOW, () -> true);
            check(reads.get() == 1 && FedDirect.cached(p.getAll(), NOW).size() == 1, "Accepted direct copy");
            check(!p.getAll().toString().contains("Never retain body"), "No article body");
            check("accepted".equals(p.getAll().get(FedDirect.OUTCOME))
                    && NOW.toString().equals(p.getAll().get(FedDirect.COMPLETED))
                    && !p.contains(FedDirect.PREVIOUS_COMPLETED), "First completed check is not an interval");
            FedDirect.refresh(p, source, () -> NOW.plusSeconds(3599), () -> true);
            check(reads.get() == 1, "Cadence survives next invocation");
            check(NOW.toString().equals(p.getAll().get(FedDirect.COMPLETED)), "Suppressed request is not a check");
            FedDirect.refresh(p, () -> { throw new java.io.IOException("offline"); }, () -> NOW.plusSeconds(3600), () -> true);
            check(FedDirect.cached(p.getAll(), NOW.plusSeconds(3600)).size() == 1
                    && FedDirect.summary(p.getAll(), NOW.plusSeconds(3600)).contains("non confirmé"), "Offline keeps copy");
            check("failed".equals(p.getAll().get(FedDirect.OUTCOME))
                    && FedDirect.summary(p.getAll(), NOW.plusSeconds(3600)).contains("3600 s")
                    && NOW.toString().equals(p.getAll().get(FedDirect.RECEIVED)), "Failure measures cadence but not receipt");
            FedDirect.refresh(p, source, () -> NOW.plusSeconds(7200), () -> true);
            check(reads.get() == 2 && FedDirect.cached(p.getAll(), NOW.plusSeconds(7200)).size() == 1
                    && !p.contains(FedDirect.ERROR), "Recovery without duplicates");
            check("accepted".equals(p.getAll().get(FedDirect.OUTCOME))
                    && NOW.plusSeconds(3600).toString().equals(p.getAll().get(FedDirect.PREVIOUS_COMPLETED))
                    && FedDirect.cached(p.getAll(), NOW.plusSeconds(7200)).get(0).published().equals(rows.get(0).published())
                    && !p.contains(RadarAttempt.LAST), "Local direct cadence is separate from publication and hosted radar");
            var invalid = new java.util.HashMap<String, Object>(p.getAll());
            invalid.put(FedDirect.PREVIOUS_COMPLETED, "invalid");
            check(!FedDirect.completionSummary(invalid, NOW.plusSeconds(7200)).contains("3600 s")
                    && FedDirect.completionSummary(p.getAll(), NOW).contains("inconnu"), "Invalid or future cadence is not confirmed");
            FedDirect.refresh(p, () -> { FedDirect.setConsent(p, false); return rows; },
                    () -> NOW.plusSeconds(10800), () -> true);
            check(!p.contains(FedDirect.DATA) && !FedDirect.enabled(p.getAll())
                    && !p.contains(FedDirect.COMPLETED) && !p.contains(FedDirect.PREVIOUS_COMPLETED)
                    && !p.contains(FedDirect.OUTCOME), "Revocation cancels in-flight acceptance and removes diagnostics");
            FedDirect.setConsent(p, true);
            FedDirect.refresh(p, source, () -> NOW.plusSeconds(10801), () -> true);
            check(reads.get() == 2 && !p.contains(FedDirect.DATA), "Re-enable cannot evade reservation");
            FedDirect.refresh(p, source, () -> NOW.plusSeconds(14400), () -> false);
            check(reads.get() == 2, "Cancelled job never starts request");
            FedDirect.refresh(p, allowed -> {
                check(allowed.getAsBoolean(), "Valid consent permits source");
                FedDirect.setConsent(p, false);
                FedDirect.setConsent(p, true);
                check(!allowed.getAsBoolean(), "Revocation invalidates source even after re-enable");
                return rows;
            }, () -> NOW.plusSeconds(14400), () -> true);
            check(!p.contains(FedDirect.DATA) && !p.contains(FedDirect.COMPLETED),
                    "Revoked source cannot restore cache or completed check");
            java.util.concurrent.atomic.AtomicBoolean current = new java.util.concurrent.atomic.AtomicBoolean(true);
            FedDirect.refresh(p, allowed -> { current.set(false); return rows; },
                    () -> NOW.plusSeconds(18000), current::get);
            check(!p.contains(FedDirect.COMPLETED) && !p.contains(FedDirect.DATA),
                    "Interrupted check leaves reservation only");
            FedDirect.refresh(p, source, () -> NOW.plusSeconds(21600), () -> true);
            check(p.contains(FedDirect.COMPLETED) && !p.contains(FedDirect.PREVIOUS_COMPLETED)
                    && FedDirect.cached(p.getAll(), NOW.plusSeconds(21600)).size() == 1,
                    "Next scheduled check recovers without inventing a previous completion");
            // Model a delayed old worker and a new worker after the existing
            // hourly reservation window. No real network or clock changes.
            var oldClock = new java.util.concurrent.atomic.AtomicReference<>(NOW.plusSeconds(25200));
            Instant newer = NOW.plusSeconds(28800);
            FedDirect.refresh(p, allowed -> {
                check(allowed.getAsBoolean(), "First worker owns its reservation");
                FedDirect.refresh(p, source, () -> newer, () -> true);
                check(!allowed.getAsBoolean(), "New reservation invalidates delayed worker");
                oldClock.set(newer.plusSeconds(1));
                return rows;
            }, oldClock::get, () -> true);
            check(newer.toString().equals(p.getAll().get(FedDirect.RECEIVED))
                    && newer.toString().equals(p.getAll().get(FedDirect.COMPLETED))
                    && newer.toString().equals(p.getAll().get(FedDirect.ATTEMPT))
                    && "accepted".equals(p.getAll().get(FedDirect.OUTCOME))
                    && !p.contains(FedDirect.ERROR), "Superseded success cannot replace newer result");
            Instant latest = NOW.plusSeconds(36000);
            oldClock.set(NOW.plusSeconds(32400));
            FedDirect.refresh(p, allowed -> {
                FedDirect.refresh(p, source, () -> latest, () -> true);
                check(!allowed.getAsBoolean(), "Superseded transport loses permission");
                oldClock.set(latest.plusSeconds(1));
                throw new java.io.IOException("delayed failure");
            }, oldClock::get, () -> true);
            check(latest.toString().equals(p.getAll().get(FedDirect.RECEIVED))
                    && latest.toString().equals(p.getAll().get(FedDirect.COMPLETED))
                    && newer.toString().equals(p.getAll().get(FedDirect.PREVIOUS_COMPLETED))
                    && "accepted".equals(p.getAll().get(FedDirect.OUTCOME))
                    && !p.contains(FedDirect.ERROR), "Superseded failure cannot hide newer success");
        } finally { p.edit().clear().commit(); }
    }
}
