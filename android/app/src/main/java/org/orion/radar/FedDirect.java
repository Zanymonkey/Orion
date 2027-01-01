package org.orion.radar;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import java.io.InputStream;
import java.net.URL;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;

/** Explicit opt-in; separate cache and cadence from hosted bulletins. */
final class FedDirect {
    static final int JOB = 1071;
    private static final long HOUR = 3600_000L;
    static final String ENABLED = "radar_fed_enabled", ATTEMPT = "radar_fed_attempt",
            DATA = "radar_fed_items", RECEIVED = "radar_fed_received", ERROR = "radar_fed_error",
            COMPLETED = "radar_fed_completed", PREVIOUS_COMPLETED = "radar_fed_previous_completed",
            OUTCOME = "radar_fed_outcome";
    private static volatile long revision;
    private FedDirect() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(OrionWidget.CACHE, Context.MODE_PRIVATE);
    }
    static boolean enabled(Map<String, ?> map) { return Boolean.TRUE.equals(map.get(ENABLED)); }
    static synchronized boolean setConsent(SharedPreferences p, boolean enabled) {
        revision++;
        var edit = p.edit().putBoolean(ENABLED, enabled);
        if (!enabled) edit.remove(DATA).remove(RECEIVED).remove(ERROR)
                .remove(COMPLETED).remove(PREVIOUS_COMPLETED).remove(OUTCOME);
        // Keep the reservation even after revocation, to prevent extra requests.
        return edit.commit();
    }
    static synchronized boolean setEnabled(Context c, boolean enable) {
        if (!setConsent(prefs(c), enable)) return false;
        if (enable) return restore(c);
        JobScheduler scheduler = c.getSystemService(JobScheduler.class);
        if (scheduler != null) scheduler.cancel(JOB);
        return true;
    }
    static synchronized boolean restore(Context c) {
        try {
            if (!enabled(prefs(c).getAll())) return false;
            JobScheduler scheduler = c.getSystemService(JobScheduler.class);
            if (scheduler == null) return false;
            JobInfo previous = scheduler.getPendingJob(JOB);
            ComponentName service = new ComponentName(c, FedDirectJob.class);
            if (previous != null && previous.isPeriodic() && previous.isPersisted()
                    && previous.getIntervalMillis() == HOUR && previous.getNetworkType() == JobInfo.NETWORK_TYPE_ANY
                    && service.equals(previous.getService())) return true;
            return scheduler.schedule(new JobInfo.Builder(JOB, service).setPeriodic(HOUR)
                    .setPersisted(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build()) == JobScheduler.RESULT_SUCCESS;
        } catch (RuntimeException unavailable) { return false; }
    }

    private static Instant stamp(Object raw) {
        if (!(raw instanceof String s)) return null;
        try { return Instant.parse(s); } catch (RuntimeException invalid) { return null; }
    }
    static boolean due(Map<String, ?> map, Instant now) {
        if (!enabled(map)) return false;
        if (!map.containsKey(ATTEMPT)) return true;
        Instant previous = stamp(map.get(ATTEMPT));
        return previous != null && !previous.isAfter(now) && !previous.plusSeconds(3600).isAfter(now);
    }

    static List<FedRss.Entry> cached(Map<String, ?> map, Instant now) {
        if (!enabled(map)) return java.util.Collections.emptyList();
        Instant received = stamp(map.get(RECEIVED));
        Object raw = map.get(DATA);
        if (received == null || received.isAfter(now) || !(raw instanceof String s) || s.length() > 65536)
            return java.util.Collections.emptyList();
        try {
            JSONArray a = new JSONArray(s);
            if (a.length() > FedRss.LIMIT) throw new IllegalArgumentException("Cache limit");
            List<FedRss.Entry> rows = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                rows.add(FedRss.entry(o.getString("title"), o.getString("url"), Instant.parse(o.getString("published")), received));
            }
            return FedRss.normalize(rows);
        } catch (Exception invalid) { return java.util.Collections.emptyList(); }
    }

    // A reserved request is not a completed check. Record the latter in the
    // same transaction as the outcome, independently of hosted radar clocks.
    private static void completion(SharedPreferences.Editor edit, Map<String, ?> map,
                                   Instant now, boolean accepted) {
        Instant last = stamp(map.get(COMPLETED)), previous = stamp(map.get(PREVIOUS_COMPLETED));
        edit.putString(COMPLETED, now.toString()).putString(OUTCOME, accepted ? "accepted" : "failed");
        if (last != null && last.isBefore(now)) edit.putString(PREVIOUS_COMPLETED, last.toString());
        else if (now.equals(last) && previous != null && previous.isBefore(now))
            edit.putString(PREVIOUS_COMPLETED, previous.toString());
        else edit.remove(PREVIOUS_COMPLETED);
    }

    static String completionSummary(Map<String, ?> map, Instant now) {
        if (!enabled(map)) return "";
        Instant last = stamp(map.get(COMPLETED)), previous = stamp(map.get(PREVIOUS_COMPLETED));
        Object outcome = map.get(OUTCOME);
        if (last == null || last.isAfter(now) || !("accepted".equals(outcome) || "failed".equals(outcome)))
            return "Contrôle Fed local terminé : inconnu";
        String result = "Contrôle Fed local terminé : " + last
                + ("accepted".equals(outcome) ? " · copie acceptée" : " · échec");
        if (previous != null && previous.isBefore(last))
            result += " · intervalle observé : " + java.time.Duration.between(previous, last).getSeconds() + " s";
        return result;
    }

    static String summary(Map<String, ?> map, Instant now) {
        if (!enabled(map)) return "";
        var rows = cached(map, now);
        String error = map.containsKey(ERROR) ? " · dernier contrôle non confirmé" : "";
        if (rows.isEmpty()) return "Fed directe : aucune copie validée" + error + "\n" + completionSummary(map, now);
        Instant receipt = stamp(map.get(RECEIVED));
        String state = receipt.plusSeconds(10800).isBefore(now) ? " · copie ancienne" : "";
        return "Fed directe : " + rows.size() + " titres" + error + state
                + "\nRéception : " + receipt + "\nDernière publication : " + rows.get(0).published()
                + "\n" + completionSummary(map, now);
    }

    interface CancellableRead {
        List<FedRss.Entry> read(BooleanSupplier allowed) throws Exception;
    }

    static void refresh(SharedPreferences p, PublicFeedCycle.CheckedRead<List<FedRss.Entry>> source,
                        Supplier<Instant> clock, BooleanSupplier current) {
        refresh(p, allowed -> source.read(), clock, current);
    }

    static void refresh(SharedPreferences p, CancellableRead source,
                        Supplier<Instant> clock, BooleanSupplier current) {
        final long lease;
        final Instant started;
        synchronized (FedDirect.class) {
            started = clock.get();
            if (!current.getAsBoolean() || !due(p.getAll(), started)
                    || !p.edit().putString(ATTEMPT, started.toString()).putString(ERROR, "pending").commit()) return;
            lease = revision;
        }
        // A newer reservation may supersede this request (for example after a clock
        // change or a service restart). The old result must not replace its outcome.
        BooleanSupplier allowed = () -> {
            var snapshot = p.getAll();
            return lease == revision && current.getAsBoolean() && enabled(snapshot)
                    && started.toString().equals(snapshot.get(ATTEMPT));
        };
        try {
            if (!allowed.getAsBoolean()) return;
            var rows = source.read(allowed);
            synchronized (FedDirect.class) {
                Instant now = clock.get();
                if (!allowed.getAsBoolean() || now.isBefore(started)) return;
                List<FedRss.Entry> validated = new ArrayList<>();
                for (var row : rows) validated.add(FedRss.entry(row.title(), row.url(), row.published(), now));
                var normalized = FedRss.normalize(validated);
                var old = cached(p.getAll(), now);
                if (!old.isEmpty() && normalized.get(0).published().isBefore(old.get(0).published()))
                    throw new IllegalArgumentException("Older publication");
                JSONArray a = new JSONArray();
                for (var row : normalized) a.put(new JSONObject().put("title", row.title())
                        .put("url", row.url()).put("published", row.published().toString()));
                if (allowed.getAsBoolean()) {
                    var edit = p.edit().putString(DATA, a.toString()).putString(RECEIVED, now.toString())
                            .remove(ERROR);
                    completion(edit, p.getAll(), now, true);
                    if (allowed.getAsBoolean()) edit.commit();
                }
            }
        } catch (Exception unavailable) {
            synchronized (FedDirect.class) {
                if (allowed.getAsBoolean()) {
                    Instant now = clock.get();
                    var edit = p.edit().putString(ERROR, "fetch");
                    if (!now.isBefore(started)) completion(edit, p.getAll(), now, false);
                    if (allowed.getAsBoolean()) edit.commit();
                }
            }
        }
    }

    static List<FedRss.Entry> fetch(BooleanSupplier current) throws Exception {
        HttpsURLConnection c = (HttpsURLConnection) new URL(FedRss.URL).openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(5000);
        c.setReadTimeout(5000);
        c.setUseCaches(false);
        c.setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml");
        long deadline = android.os.SystemClock.elapsedRealtime() + 15000;
        try {
            PublicFeedRead.checkDeadline(current, android.os.SystemClock::elapsedRealtime, deadline);
            if (c.getResponseCode() != 200) throw new IllegalStateException("HTTP");
            PublicFeedRead.checkDeadline(current, android.os.SystemClock::elapsedRealtime, deadline);
            try (InputStream input = new PublicFeedRead(c.getInputStream(), current,
                    android.os.SystemClock::elapsedRealtime, deadline)) {
                var rows = FedRss.parse(input, Instant.now());
                PublicFeedRead.checkDeadline(current, android.os.SystemClock::elapsedRealtime, deadline);
                return rows;
            }
        } finally { c.disconnect(); }
    }
}
