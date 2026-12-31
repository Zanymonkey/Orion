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
            FedDirect.refresh(p, source, () -> NOW.plusSeconds(3599), () -> true);
            check(reads.get() == 1, "Cadence survives next invocation");
            FedDirect.refresh(p, () -> { throw new java.io.IOException("offline"); }, () -> NOW.plusSeconds(3600), () -> true);
            check(FedDirect.cached(p.getAll(), NOW.plusSeconds(3600)).size() == 1
                    && FedDirect.summary(p.getAll(), NOW.plusSeconds(3600)).contains("non confirmé"), "Offline keeps copy");
            FedDirect.refresh(p, source, () -> NOW.plusSeconds(7200), () -> true);
            check(reads.get() == 2 && FedDirect.cached(p.getAll(), NOW.plusSeconds(7200)).size() == 1
                    && !p.contains(FedDirect.ERROR), "Recovery without duplicates");
            FedDirect.refresh(p, () -> { FedDirect.setConsent(p, false); return rows; },
                    () -> NOW.plusSeconds(10800), () -> true);
            check(!p.contains(FedDirect.DATA) && !FedDirect.enabled(p.getAll()), "Revocation cancels in-flight acceptance");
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
            check(!p.contains(FedDirect.DATA), "Revoked source cannot restore cache");
        } finally { p.edit().clear().commit(); }
    }
}
