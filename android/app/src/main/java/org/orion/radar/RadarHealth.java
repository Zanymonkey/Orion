package org.orion.radar;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Keeps only public source health metadata, separately from any article content. */
final class RadarHealth {
    private RadarHealth() {}
    static String snapshot(JSONObject sources, Instant checkedAt) throws JSONException {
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
                    .put("last", RadarSourceStatus.lastSuccess(ok, source.optString("last_ok_at", ""), checkedAt)));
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
