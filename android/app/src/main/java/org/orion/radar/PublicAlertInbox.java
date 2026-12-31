package org.orion.radar;

import android.content.Context;
import android.content.SharedPreferences;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** One bounded, dated copy of the last valid public bulletin. Not an alert queue. */
final class PublicAlertInbox {
    static final String KEY = "alerts_inbox_v1";
    static final String ERROR = "alerts_error";
    static final int CACHE_LIMIT = WidgetStatus.ALERT_CACHE_LIMIT;
    // The existing transport byte ceiling still applies before JSON parsing.
    private static final int WIRE_LIMIT = 256;

    // Optional editorial context is never consumed by notifications, prices or position logic.
    record Brief(String kind, String sector, String region, String horizon, String upside,
                 String downside, String risks) {
        private static String value(JSONObject item, String name, int size) {
            Object value = item.opt(name);
            if (!(value instanceof String text) || text.length() > 4096) return "";
            return WidgetStatus.clean(text, size);
        }
        static Brief read(JSONObject item) {
            return new Brief(value(item, "asset_type", 34), value(item, "sector", 46),
                    value(item, "region", 50), value(item, "horizon", 64),
                    value(item, "upside", 160), value(item, "downside", 160), value(item, "risks", 600));
        }
        void write(JSONObject item) throws JSONException {
            item.put("asset_type", kind).put("sector", sector).put("region", region).put("horizon", horizon)
                    .put("upside", upside).put("downside", downside).put("risks", risks);
        }
        String tags() {
            List<String> tags = new ArrayList<>();
            for (String value : new String[]{kind, sector, region}) if (!value.isEmpty()) tags.add(value);
            return String.join("  /  ", tags);
        }
    }

    record Entry(String id, Instant date, String priority, String title, String summary,
                 List<String> hints, List<AlertSourceLink> sources, Brief brief) {}
    record Bulletin(Instant date, List<Entry> entries) {}
    private PublicAlertInbox() {}

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(OrionWidget.CACHE, Context.MODE_PRIVATE);
    }

    private static Bulletin parse(JSONObject data, Instant now, int recordLimit) throws JSONException {
        AlertPolicy.requireSchema(data.get("schema_version"));
        Instant date = RadarSourceStatus.parsePublishedInstant(AlertPolicy.requiredText(data.get("updated_at")));
        // Accept no future publications. A bad refresh cannot overwrite the last good bulletin.
        if (date.isAfter(now)) throw new IllegalArgumentException("Date du flux future.");
        JSONArray list = data.getJSONArray("alerts");
        if (list.length() > recordLimit) throw new IllegalArgumentException("Trop d’alertes.");
        List<Entry> ordered = new ArrayList<>();
        for (int i = 0; i < list.length(); i++) {
            JSONObject item = list.getJSONObject(i);
            String id = AlertPolicy.requiredText(item.get("id"));
            String title = WidgetStatus.clean(AlertPolicy.requiredText(item.get("title")), 160);
            Instant published = RadarSourceStatus.parsePublishedInstant(
                    AlertPolicy.requiredText(item.get("published_at")));
            if (id.isEmpty() || id.length() > 160 || title.isEmpty() || published.isAfter(date))
                throw new IllegalArgumentException("Alerte publique invalide.");
            String priority = item.optString("priority", "");
            if (!priority.equals("high") && !priority.equals("medium") && !priority.equals("low")) priority = "";
            ordered.add(new Entry(id, published, priority, title,
                    WidgetStatus.clean(item.optString("summary", ""), 600),
                    AlertSecurityHints.parse(item.opt("ticker")), sources(item.optJSONArray("sources")), Brief.read(item)));
        }
        return new Bulletin(date, AlertPolicy.uniqueNewest(ordered, Entry::id, Entry::date, CACHE_LIMIT));
    }

    private static List<AlertSourceLink> sources(JSONArray values) {
        if (values == null) return Collections.emptyList();
        List<AlertSourceLink> links = new ArrayList<>();
        Set<URI> seen = new HashSet<>();
        for (int i = 0; i < Math.min(values.length(), AlertSourceLink.MAX_FIELDS_TO_CHECK)
                && links.size() < AlertSourceLink.MAX_LINKS; i++) {
            AlertSourceLink source = AlertSourceLink.parse(values.opt(i));
            if (source != null && seen.add(URI.create(source.url()))) links.add(source);
        }
        return Collections.unmodifiableList(links);
    }

    private static String encode(Bulletin bulletin) throws JSONException {
        JSONArray alerts = new JSONArray();
        for (Entry e : bulletin.entries()) {
            JSONObject item = new JSONObject().put("id", e.id())
                    .put("published_at", e.date().toString()).put("priority", e.priority())
                    .put("title", e.title()).put("summary", e.summary());
            e.brief().write(item);
            if (!e.hints().isEmpty()) item.put("ticker", String.join(", ", e.hints()));
            if (!e.sources().isEmpty()) {
                JSONArray sources = new JSONArray();
                for (AlertSourceLink source : e.sources()) sources.put(source.url());
                item.put("sources", sources);
            }
            alerts.put(item);
        }
        return new JSONObject().put("schema_version", 1).put("updated_at", bulletin.date().toString())
                .put("alerts", alerts).toString();
    }

    static Bulletin cached(Context context, Instant now) {
        return cachedSnapshot(prefs(context).getAll(), now);
    }

    static Bulletin cachedSnapshot(java.util.Map<String, ?> snapshot, Instant now) {
        return parseCached(snapshot.get(KEY), now);
    }

    private static Bulletin parseCached(Object value, Instant now) {
        if (!(value instanceof String stored) || stored.isEmpty()) return null;
        try { return parse(new JSONObject(stored), now, CACHE_LIMIT); }
        catch (JSONException | RuntimeException ignored) { return null; }
    }

    static void accept(Context context, JSONObject data, Instant now) throws JSONException {
        accept(context, data, now, () -> true);
    }

    static void accept(Context context, JSONObject data, Instant now, BooleanSupplier current)
            throws JSONException {
        accept(context, data, now, current, LocalAlertNotifications::afterFeed);
    }

    @FunctionalInterface interface Delivery {
        void post(Context context, Instant date, List<AlertPolicy.PriorityAlert> alerts, BooleanSupplier current);
    }

    // Package-private delivery seam for deterministic offline failure tests.
    static synchronized void accept(Context context, JSONObject data, Instant now, BooleanSupplier current,
                                    Delivery delivery) throws JSONException {
        if (!current.getAsBoolean()) return;
        SharedPreferences store = prefs(context);
        Bulletin bulletin = parse(data, now, WIRE_LIMIT);
        var previous = store.getAll();
        // Keep the embedded date as a rollback bound even after a clock correction.
        // This does not make a future bulletin visible or eligible for notifications.
        Bulletin retained = parseCached(previous.get(KEY), Instant.MAX);
        if (!AlertPolicy.notOlder(bulletin.date(), previous.get("alerts_date"),
                retained == null ? null : retained.date()))
            throw new IllegalArgumentException("Flux plus ancien que le cache.");
        List<Entry> entries = bulletin.entries();
        Entry latest = entries.isEmpty() ? null : entries.get(0);
        SharedPreferences.Editor pending = store.edit().putString(KEY, encode(bulletin))
                .putString("alerts_date", bulletin.date().toString())
                .putInt("alerts_count", entries.size())
                .putString("alert_title", latest == null ? "" : WidgetStatus.clean(latest.title(), 100))
                .putString("alert_published", latest == null ? "" : latest.date().toString())
                .remove(ERROR);
        // A stopped refresh must not replace the cache after validation.
        if (!current.getAsBoolean()) return;
        if (!pending.commit()) throw new IllegalStateException("Cache des alertes non confirmé.");
        // A network bulletin is considered once, after validation, deduplication
        // and cache persistence. The cache-only path never builds notifications.
        List<AlertPolicy.PriorityAlert> priority = new ArrayList<>();
        for (Entry entry : entries) if ("high".equals(entry.priority())) {
            priority.add(new AlertPolicy.PriorityAlert(entry.id(), entry.date(),
                    WidgetStatus.clean(entry.title(), 100)));
        }
        // A commit already in progress may finish after cancellation. Keep that valid
        // cache, but leave the notification cursor untouched if cancellation is observed.
        // The bulletin has committed. A platform delivery exception is not a
        // network/cache failure, and must not relabel this valid copy as failed.
        // Never roll back the notification cursor or retry a platform post here.
        PublicFeedCycle.run(current, stage -> android.util.Log.w("ORION", "Public alert delivery failed"),
                () -> delivery.post(context, bulletin.date(), priority, current));
    }

    static void refreshFailed(Context context) {
        prefs(context).edit().putString(ERROR, "fetch").apply();
    }
}
