package org.orion.radar;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Iterator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

public class PublicFeedJob extends JobService {
    private static final String BASE = "https://raw.githubusercontent.com/Zanymonkey/Orion/main/data/";
    private ExecutorService worker;
    private volatile long generation;

    @Override public boolean onStartJob(JobParameters params) {
        final long run = ++generation;
        worker = Executors.newSingleThreadExecutor();
        worker.execute(() -> {
            try {
                fetchRadar(run);
                fetchAlerts(run);
                fetchRates(run);
                TwseArchiveRefresh.refresh(this, TwseQuoteActivity::fetch, java.time.Clock.systemUTC(),
                        () -> generation == run && !Thread.currentThread().isInterrupted());
            } finally {
                if (generation == run) {
                    OrionWidget.renderAll(this);
                    jobFinished(params, false);
                }
            }
        });
        worker.shutdown();
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        generation++;
        if (worker != null) worker.shutdownNow();
        return true;
    }

    @Override public void onDestroy() {
        generation++;
        if (worker != null) worker.shutdownNow();
        super.onDestroy();
    }

    private JSONObject read(String file) throws Exception {
        HttpsURLConnection c = (HttpsURLConnection) new URL(BASE + file).openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(5000);
        c.setReadTimeout(5000);
        c.setUseCaches(false);
        c.setRequestProperty("Accept", "application/json");
        try {
            if (c.getResponseCode() != 200) throw new IllegalStateException("HTTP");
            long deadline = android.os.SystemClock.elapsedRealtime() + 15000;
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] b = new byte[4096];
                int n;
                while ((n = in.read(b)) != -1) {
                    if (Thread.currentThread().isInterrupted() || android.os.SystemClock.elapsedRealtime() > deadline
                            || out.size() + n > 524288) throw new IllegalStateException("Limit");
                    out.write(b, 0, n);
                }
                String json = StandardCharsets.UTF_8.newDecoder()
                    .decode(java.nio.ByteBuffer.wrap(out.toByteArray())).toString();
                return new JSONObject(json);
            }
        } finally { c.disconnect(); }
    }

    private void fetchRates(long run) {
        if (generation != run) return;
        HttpsURLConnection c = null;
        try {
            c = (HttpsURLConnection) new URL(EcbRates.URL).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(5000);
            c.setReadTimeout(5000);
            c.setRequestProperty("Accept", "application/xml, text/xml");
            if (c.getResponseCode() != 200) throw new IllegalStateException("HTTP");
            final long deadline = android.os.SystemClock.elapsedRealtime() + 15000;
            try (InputStream raw = c.getInputStream();
                 InputStream bounded = new java.io.FilterInputStream(raw) {
                     @Override public int read(byte[] b, int off, int len) throws java.io.IOException {
                         if (android.os.SystemClock.elapsedRealtime() > deadline)
                             throw new java.io.IOException("Deadline");
                         return super.read(b, off, len);
                     }
                 }) {
                LocalDate today = LocalDate.now(ZoneId.of("Europe/Paris"));
                EcbRates rates = EcbRates.parse(bounded, today);
                Object old = prefs().getAll().get("fx_date");
                if (!EcbRates.acceptsFixing(rates.date, old, today))
                    throw new IllegalArgumentException("Older or unsuitable fixing");
                if (generation == run) prefs().edit().putString("fx_date", rates.date.toString())
                    .putString("fx_summary", rates.summary()).remove("fx_error").apply();
            }
        } catch (Exception e) {
            if (generation == run) prefs().edit().putString("fx_error", "fetch").apply();
        } finally { if (c != null) c.disconnect(); }
    }

    private SharedPreferences prefs() { return getSharedPreferences(OrionWidget.CACHE, MODE_PRIVATE); }
    private String validDate(String s) {
        Instant date = Instant.parse(s);
        if (date.isAfter(Instant.now().plusSeconds(300))) throw new IllegalArgumentException("Future date");
        return date.toString();
    }

    private void fetchRadar(long run) {
        try {
            JSONObject data = read("radar.json");
            String date = validDate(data.getString("checked_at"));
            java.util.Map<String, ?> cached = prefs().getAll();
            Object cachedDate = cached.get("radar_date");
            if (!AlertPolicy.notOlder(Instant.parse(date), cachedDate instanceof String value ? value : ""))
                throw new IllegalArgumentException("Older radar");
            JSONObject sources = data.getJSONObject("sources");
            int total = sources.length(), ok = 0;
            if (total == 0 || total > 100) throw new IllegalArgumentException("Sources");
            Instant checkedAt = Instant.parse(date);
            String sourceSnapshot = RadarHealth.snapshot(sources, checkedAt, cached.get("radar_sources"), cachedDate);
            Object previousSuccess = cached.get("radar_success");
            if (!cached.containsKey("radar_success") && cached.get("radar_ok") instanceof Integer count && count > 0)
                previousSuccess = cachedDate; // Legacy cache without a separate success date.
            String latestSuccess = WidgetStatus.cachedRadarSuccess(previousSuccess, cachedDate);
            for (Iterator<String> it = sources.keys(); it.hasNext();) {
                JSONObject source = sources.getJSONObject(it.next());
                boolean success = source.getBoolean("ok");
                if (success) ok++;
                latestSuccess = WidgetStatus.radarLastSuccess(latestSuccess,
                        source.optString("last_ok_at", ""), success, checkedAt);
            }
            if (generation == run) prefs().edit().putString("radar_date", date)
                .putString("radar_success", latestSuccess).putString("radar_sources", sourceSnapshot)
                .putInt("radar_ok", ok).putInt("radar_total", total).remove("radar_error").apply();
        } catch (Exception e) {
            if (generation == run) prefs().edit().putString("radar_error", "fetch").apply();
        }
    }

    private void fetchAlerts(long run) {
        if (generation != run) return;
        try {
            JSONObject data = read("alerts.json");
            if (generation == run) PublicAlertInbox.accept(this, data, Instant.now());
        } catch (Exception e) {
            if (generation == run) PublicAlertInbox.refreshFailed(this);
        }
    }
}
