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
                PublicFeedCycle.run(() -> active(run),
                        stage -> android.util.Log.w("ORION", "Public refresh stage failed: " + stage),
                        () -> fetchRadar(run),
                        () -> fetchAlerts(run),
                        () -> fetchRates(run),
                        () -> TwseArchiveRefresh.refresh(this, TwseQuoteActivity::fetch, java.time.Clock.systemUTC(),
                                () -> active(run)));
            } finally {
                try {
                    PublicFeedCycle.finish(() -> generation == run,
                            () -> OrionWidget.renderAll(this), () -> jobFinished(params, false));
                } catch (RuntimeException unavailable) {
                    android.util.Log.w("ORION", "Public refresh completion failed");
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

    private boolean active(long run) {
        return generation == run && !Thread.currentThread().isInterrupted();
    }

    private JSONObject read(String file, long run) throws Exception {
        HttpsURLConnection c = (HttpsURLConnection) new URL(BASE + file).openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(5000);
        c.setReadTimeout(5000);
        c.setUseCaches(false);
        c.setRequestProperty("Accept", "application/json");
        try {
            if (c.getResponseCode() != 200) throw new IllegalStateException("HTTP");
            long deadline = android.os.SystemClock.elapsedRealtime() + 15000;
            try (InputStream in = new PublicFeedRead(c.getInputStream(), () -> active(run),
                    android.os.SystemClock::elapsedRealtime, deadline);
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] b = new byte[4096];
                int n;
                while ((n = in.read(b)) != -1) {
                    if (out.size() + n > 524288) throw new IllegalStateException("Limit");
                    out.write(b, 0, n);
                }
                String json = StandardCharsets.UTF_8.newDecoder()
                    .decode(java.nio.ByteBuffer.wrap(out.toByteArray())).toString();
                return PublicFeedJson.parse(json);
            }
        } finally { c.disconnect(); }
    }

    private void fetchRates(long run) {
        if (!active(run)) return;
        HttpsURLConnection c = null;
        try {
            c = (HttpsURLConnection) new URL(EcbRates.URL).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(5000);
            c.setReadTimeout(5000);
            c.setRequestProperty("Accept", "application/xml, text/xml");
            if (c.getResponseCode() != 200) throw new IllegalStateException("HTTP");
            final long deadline = android.os.SystemClock.elapsedRealtime() + 15000;
            try (InputStream bounded = new PublicFeedRead(c.getInputStream(), () -> active(run),
                    android.os.SystemClock::elapsedRealtime, deadline)) {
                LocalDate today = LocalDate.now(ZoneId.of("Europe/Paris"));
                EcbRates rates = EcbRates.parse(bounded, today);
                Object old = prefs().getAll().get("fx_date");
                if (!EcbRates.acceptsFixing(rates.date, old, today))
                    throw new IllegalArgumentException("Older or unsuitable fixing");
                if (active(run)) prefs().edit().putString("fx_date", rates.date.toString())
                    .putString("fx_summary", rates.summary()).remove("fx_error").apply();
            }
        } catch (Exception e) {
            if (active(run)) prefs().edit().putString("fx_error", "fetch").apply();
        } finally { if (c != null) c.disconnect(); }
    }

    private SharedPreferences prefs() { return getSharedPreferences(OrionWidget.CACHE, MODE_PRIVATE); }
    private void fetchRadar(long run) {
        if (!active(run)) return;
        try {
            JSONObject data = read("radar.json", run);
            Instant now = Instant.now();
            RadarHealth.accept(prefs(), data, now, () -> active(run));
            if (active(run)) {
                try { RadarHeadlines.accept(prefs(), data, now, () -> active(run)); }
                catch (Exception invalidContent) {
                    if (active(run)) {
                        try { prefs().edit().putString(RadarHeadlines.ERROR, "fetch").apply(); }
                        catch (RuntimeException unavailable) {
                            android.util.Log.w("ORION", "Radar headline diagnostic unavailable");
                        }
                    }
                }
            }
        } catch (Exception e) {
            if (active(run)) prefs().edit().putString("radar_error", "fetch").apply();
        }
    }

    private void fetchAlerts(long run) {
        if (!active(run)) return;
        try {
            JSONObject data = read("alerts.json", run);
            PublicAlertInbox.accept(this, data, Instant.now(), () -> active(run));
        } catch (Exception e) {
            if (active(run)) PublicAlertInbox.refreshFailed(this);
        }
    }
}
