package org.orion.radar;

import android.content.SharedPreferences;
import java.time.Instant;
import java.util.function.BooleanSupplier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Keeps only public source health metadata, separately from any article content. */
final class RadarHealth {
    private RadarHealth() {}

    private static boolean sourceOk(JSONObject source) throws JSONException {
        if (!(source.get("ok") instanceof Boolean value))
            throw new IllegalArgumentException("Invalid source status");
        return value;
    }

    /** Validate and prepare the entire public health snapshot before changing the cache. */
    static void accept(SharedPreferences store, JSONObject data, Instant now, BooleanSupplier current)
            throws JSONException {
        if (!current.getAsBoolean()) return;
        Instant checkedAt = RadarSourceStatus.parsePublishedInstant(data.getString("checked_at"));
        if (checkedAt.isAfter(now.plusSeconds(300))) throw new IllegalArgumentException("Future radar");
        Map<String, ?> cached = store.getAll();
        Object cachedDate = cached.get("radar_date");
        if (!AlertPolicy.notOlder(checkedAt, cachedDate, null))
            throw new IllegalArgumentException("Older radar");
        JSONObject sources = data.getJSONObject("sources");
        String sourceSnapshot = snapshot(sources, checkedAt, cached.get("radar_sources"), cachedDate);
        Object previousSuccess = cached.get("radar_success");
        if (!cached.containsKey("radar_success") && cached.get("radar_ok") instanceof Integer count && count > 0)
            previousSuccess = cachedDate;
        String latestSuccess = WidgetStatus.cachedRadarSuccess(previousSuccess, cachedDate);
        JSONArray rows = new JSONArray(sourceSnapshot);
        int ok = 0;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject source = rows.getJSONObject(i);
            boolean success = sourceOk(source);
            if (success) ok++;
            // Use reconciled dates, not the failed bulletin's potentially missing dates.
            latestSuccess = WidgetStatus.radarLastSuccess(latestSuccess,
                    source.getString("last"), success, checkedAt);
        }
        if (current.getAsBoolean()) store.edit().putString("radar_date", checkedAt.toString())
                .putString("radar_success", latestSuccess).putString("radar_sources", sourceSnapshot)
                .putInt("radar_ok", ok).putInt("radar_total", rows.length()).remove("radar_error").apply();
    }
    static String snapshot(JSONObject sources, Instant checkedAt) throws JSONException {
        return snapshot(sources, checkedAt, null, null);
    }

    static String snapshot(JSONObject sources, Instant checkedAt, Object cached, Object cachedDate)
            throws JSONException {
        Map<String, String> previous = Collections.emptyMap();
        Instant previousCheck = null;
        if (cached instanceof String raw && cachedDate instanceof String stamp && raw.length() <= 524288) {
            try {
                Instant candidate = Instant.parse(stamp);
                if (candidate.isAfter(checkedAt)) throw new IllegalArgumentException("Future cache");
                JSONArray list = new JSONArray(raw);
                if (list.length() == 0 || list.length() > 100)
                    throw new IllegalArgumentException("Sources");
                Map<String, String> parsed = new HashMap<>();
                for (int i = 0; i < list.length(); i++) {
                    JSONObject row = list.getJSONObject(i);
                    if (!(row.get("name") instanceof String name) || !(row.get("last") instanceof String last)
                            || !(row.get("ok") instanceof Boolean) || parsed.put(name, last) != null)
                        throw new IllegalArgumentException("Invalid cached source");
                }
                previous = parsed;
                previousCheck = candidate;
            } catch (JSONException | RuntimeException ignored) {
                // A corrupt old detail must not prevent a valid new bulletin from being accepted.
            }
        }
        if (sources.length() == 0 || sources.length() > 100)
            throw new IllegalArgumentException("Sources");
        ArrayList<String> names = new ArrayList<>();
        for (Iterator<String> it = sources.keys(); it.hasNext();) names.add(it.next());
        Collections.sort(names);
        JSONArray result = new JSONArray();
        for (String name : names) {
            JSONObject source = sources.getJSONObject(name);
            boolean ok = sourceOk(source);
            JSONObject row = new JSONObject().put("name", name).put("ok", ok)
                    .put("last", RadarSourceStatus.lastSuccess(ok, source.optString("last_ok_at", ""), checkedAt,
                            previous.get(name), previousCheck));
            Integer count = RadarSourceStatus.entryCount(ok, source.opt("entries"));
            if (count != null) row.put("entries", count);
            String retry = RadarSourceStatus.retryAfter(ok, source.opt("retry_after"), checkedAt);
            if (!retry.isEmpty()) row.put("retry_after", retry);
            result.put(row);
        }
        return result.toString();
    }

    // The title declares its source; the last dated control only measures source
    // availability, not whether an individual article is new or independently verified.
    static Map<String, Boolean> headlineSources(Map<String, ?> cache, Instant now) {
        if (!(cache.get("radar_sources") instanceof String raw) || raw.length() > 524288
                || !(cache.get("radar_date") instanceof String stamp)
                || !(cache.get("radar_ok") instanceof Integer expectedOk)
                || !(cache.get("radar_total") instanceof Integer expectedTotal)
                || expectedTotal < 1 || expectedTotal > 100 || expectedOk < 0 || expectedOk > expectedTotal)
            return Collections.emptyMap();
        try {
            Instant checked = Instant.parse(stamp);
            if (checked.isAfter(now.plusSeconds(300))) return Collections.emptyMap();
            JSONArray rows = new JSONArray(raw);
            if (rows.length() != expectedTotal) return Collections.emptyMap();
            Map<String, Boolean> sources = new HashMap<>();
            int okCount = 0;
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                if (!(row.get("name") instanceof String name)) return Collections.emptyMap();
                String key = WidgetStatus.clean(name, 100);
                boolean ok = sourceOk(row);
                if (key.isEmpty() || sources.put(key, ok) != null) return Collections.emptyMap();
                if (ok) okCount++;
            }
            return okCount == expectedOk ? Collections.unmodifiableMap(sources) : Collections.emptyMap();
        } catch (JSONException | RuntimeException invalid) {
            return Collections.emptyMap();
        }
    }

    static String headlineSourceNotice(Map<String, Boolean> sources, String source) {
        Boolean available = sources.get(source);
        if (available == null) return "État de la source non confirmé";
        return available ? "Source accessible au dernier contrôle" : "Source en échec au dernier contrôle";
    }

    static String details(Object cachedValue, Object checkedValue, Instant now) {
        String heading = "État détaillé des sources du radar";
        String issue = RadarSourceStatus.cacheIssue(cachedValue, checkedValue);
        if (issue != null) return heading + "\n" + issue;
        String cached = (String) cachedValue;
        String checked = (String) checkedValue;
        try {
            Instant date = Instant.parse(checked);
            if (date.isAfter(now.plusSeconds(300))) throw new IllegalArgumentException("Future");
            JSONArray list = new JSONArray(cached);
            if (list.length() == 0 || list.length() > 100) throw new IllegalArgumentException("Sources");
            StringBuilder result = new StringBuilder(heading).append("\nDernier contrôle : ")
                    .append(WidgetStatus.freshness(checked, now, 3));
            for (int i = 0; i < list.length(); i++) {
                JSONObject source = list.getJSONObject(i);
                boolean ok = sourceOk(source);
                result.append("\n").append(RadarSourceStatus.line(source.getString("name"),
                        ok, source.getString("last"), date, now))
                        .append(RadarSourceStatus.entryCountSuffix(ok, source.opt("entries")))
                        .append(RadarSourceStatus.retrySuffix(ok, source.opt("retry_after"), date, now));
            }
            return result.toString();
        } catch (JSONException | RuntimeException e) {
            return heading + "\nDétail illisible : actualiser le radar.";
        }
    }
}
