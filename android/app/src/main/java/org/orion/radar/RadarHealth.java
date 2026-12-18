package org.orion.radar;

import java.time.Instant;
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
            boolean ok = source.getBoolean("ok");
            result.put(new JSONObject().put("name", name).put("ok", ok)
                    .put("last", RadarSourceStatus.lastSuccess(ok, source.optString("last_ok_at", ""), checkedAt,
                            previous.get(name), previousCheck)));
        }
        return result.toString();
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
                result.append("\n").append(RadarSourceStatus.line(source.getString("name"),
                        source.getBoolean("ok"), source.getString("last"), date, now));
            }
            return result.toString();
        } catch (JSONException | RuntimeException e) {
            return heading + "\nDétail illisible : actualiser le radar.";
        }
    }
}
