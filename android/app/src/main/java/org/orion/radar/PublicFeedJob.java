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
        // One acceptance budget for the request, body and decoding; not a hard
        // wall-clock cancellation guarantee for a blocked platform network call.
        final long deadline = android.os.SystemClock.elapsedRealtime() + 15000;
        try {
            PublicFeedRead.checkDeadline(() -> active(run), android.os.SystemClock::elapsedRealtime, deadline);
            if (c.getResponseCode() != 200) throw new IllegalStateException("HTTP");
            PublicFeedRead.checkDeadline(() -> active(run), android.os.SystemClock::elapsedRealtime, deadline);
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
                JSONObject data = PublicFeedJson.parse(json);
                PublicFeedRead.checkDeadline(() -> active(run), android.os.SystemClock::elapsedRealtime, deadline);
                return data;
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
            final long deadline = android.os.SystemClock.elapsedRealtime() + 15000;
            PublicFeedRead.checkDeadline(() -> active(run), android.os.SystemClock::elapsedRealtime, deadline);
            if (c.getResponseCode() != 200) throw new IllegalStateException("HTTP");
            PublicFeedRead.checkDeadline(() -> active(run), android.os.SystemClock::elapsedRealtime, deadline);
            try (InputStream bounded = new PublicFeedRead(c.getInputStream(), () -> active(run),
                    android.os.SystemClock::elapsedRealtime, deadline)) {
                LocalDate today = LocalDate.now(ZoneId.of("Europe/Paris"));
                EcbRates rates = EcbRates.parse(bounded, today);
                Object old = prefs().getAll().get("fx_date");
                if (!EcbRates.acceptsFixing(rates.date, old, today))
                    throw new IllegalArgumentException("Older or unsuitable fixing");
                PublicFeedRead.checkDeadline(() -> active(run), android.os.SystemClock::elapsedRealtime, deadline);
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
        refreshRadarAndWatch(this, prefs(), () -> read("radar.json", run), Instant::now, () -> active(run));
    }

    private record RadarObservation(JSONObject data, Instant observedAt) {}

    // Only a successful content acceptance in this cycle may drive a private notice.
    // In particular a failed read or an unconfirmed cache write cannot replay a retained bulletin.
    static void refreshRadarAndWatch(android.content.Context context, SharedPreferences store,
                                     PublicFeedCycle.CheckedRead<JSONObject> source,
                                     java.util.function.Supplier<Instant> clock,
                                     java.util.function.BooleanSupplier current) {
        if (refreshRadar(store, source, clock, current) && current.getAsBoolean())
            RadarWatch.afterRefresh(context, store, clock.get(), current);
    }

    // Shared by the real job and deterministic offline recovery tests.
    static boolean refreshRadar(SharedPreferences store, PublicFeedCycle.CheckedRead<JSONObject> source,
                                java.util.function.Supplier<Instant> clock,
                                java.util.function.BooleanSupplier current) {
        final boolean[] accepted = {false};
        final RadarAttempt.Outcome[] outcome = {RadarAttempt.Outcome.NO_CONTENT};
        PublicFeedCycle.radar(current, () -> {
            JSONObject data = source.read();
            Instant now = clock.get();
            RadarHealth.accept(store, data, now, current);
            return new RadarObservation(data, now);
        }, observation -> {
                    accepted[0] = RadarHeadlines.accept(store, observation.data(), observation.observedAt(), current);
                    if (accepted[0]) outcome[0] = RadarAttempt.Outcome.ACCEPTED;
                }, stage -> {
                    if (!current.getAsBoolean()) return;
                    outcome[0] = stage == 0 ? RadarAttempt.Outcome.UPSTREAM_FAILURE : RadarAttempt.Outcome.CONTENT_FAILURE;
                    SharedPreferences.Editor editor = store.edit().putString(RadarHeadlines.ERROR, "fetch");
                    if (stage == 0) editor.putString("radar_error", "fetch");
                    if (current.getAsBoolean()) editor.apply();
                });
        // A completed device check is not a new hosted collection or receipt.
        // Diagnostics never grant notification eligibility or interrupt other stages.
        if (current.getAsBoolean()) {
            try { RadarAttempt.record(store, clock.get(), outcome[0], current); }
            catch (RuntimeException unavailable) { /* Best effort; no private data logged. */ }
        }
        return accepted[0] && current.getAsBoolean();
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
