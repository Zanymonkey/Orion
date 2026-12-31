package org.orion.radar;

import android.content.SharedPreferences;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Bounded, local-only copy of titles already present in the public radar. */
final class RadarHeadlines {
    static final String KEY = "radar_headlines_v1";
    static final String ERROR = "radar_headlines_error";
    static final String RECEIVED = "radar_headlines_received_at";
    // Matches collector.py MAX_ITEMS; rendering remains capped separately at 50.
    static final int LIMIT = 500;
    private static final int WIRE_LIMIT = LIMIT;
    private static final int MAX_CACHE_CHARS = 524288;

    record Headline(String id, String title, String source, Instant published, AlertSourceLink link) {}
    record Bulletin(Instant checked, List<Headline> headlines) {}
    private RadarHeadlines() {}

    private static String string(JSONObject row, String key) throws JSONException {
        if (!(row.get(key) instanceof String value)) throw new IllegalArgumentException("Invalid radar field");
        return value;
    }

    private static Instant publication(JSONObject row) throws JSONException {
        Object value = row.get("published");
        if (value == JSONObject.NULL) return null;
        if (!(value instanceof String text)) throw new IllegalArgumentException("Invalid radar date");
        return RadarSourceStatus.parsePublishedInstant(text);
    }

    static String publicationLabel(Instant published) {
        return published == null ? "Date de publication inconnue" : "Publié : " + published;
    }

    private static Bulletin parse(JSONObject data, int max) throws JSONException {
        Instant checked = RadarSourceStatus.parsePublishedInstant(string(data, "checked_at"));
        JSONArray rows = data.getJSONArray("items");
        if (rows.length() > max) throw new IllegalArgumentException("Too many radar headlines");
        List<Headline> ordered = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            String id = string(row, "id");
            String title = WidgetStatus.clean(string(row, "title"), 200);
            String source = WidgetStatus.clean(string(row, "source"), 100);
            Instant published = publication(row);
            if (id.isEmpty() || id.length() > 160 || title.isEmpty() || source.isEmpty()
                    || (published != null && published.isAfter(checked)))
                throw new IllegalArgumentException("Invalid radar headline");
            ordered.add(new Headline(id, title, source, published, AlertSourceLink.parse(row.opt("url"))));
        }
        ordered.sort(Comparator.comparing(Headline::published, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Headline::id));
        return new Bulletin(checked, unique(ordered));
    }

    // The producer uses unique link identities. Identical normalized copies are
    // harmless; conflicting copies cannot establish an article's provenance.
    private static List<Headline> unique(List<Headline> ordered) {
        Map<String, Headline> seen = new HashMap<>();
        List<Headline> unique = new ArrayList<>();
        for (Headline row : ordered) {
            Headline previous = seen.putIfAbsent(row.id(), row);
            if (previous != null && !previous.equals(row))
                throw new IllegalArgumentException("Conflicting radar headline identity");
            if (previous == null && unique.size() < LIMIT) unique.add(row);
        }
        return Collections.unmodifiableList(unique);
    }

    private static String encode(Bulletin bulletin) throws JSONException {
        JSONArray rows = new JSONArray();
        JSONObject envelope = new JSONObject().put("checked_at", bulletin.checked().toString()).put("items", rows);
        int length = envelope.toString().length();
        for (Headline row : bulletin.headlines()) {
            JSONObject item = new JSONObject().put("id", row.id()).put("title", row.title())
                    .put("source", row.source()).put("published", row.published() == null ? JSONObject.NULL : row.published().toString());
            if (row.link() != null) item.put("url", row.link().url());
            // Retain the newest prefix that fits the existing cache ceiling.
            int extra = item.toString().length() + (rows.length() == 0 ? 0 : 1);
            if (extra > MAX_CACHE_CHARS - length) break;
            rows.put(item);
            length += extra;
        }
        String encoded = envelope.toString();
        if (encoded.length() > MAX_CACHE_CHARS) throw new IllegalArgumentException("Radar cache too large");
        return encoded;
    }

    private static Bulletin decode(Object raw) {
        if (!(raw instanceof String value) || value.length() > MAX_CACHE_CHARS) return null;
        try { return parse(new JSONObject(value), LIMIT); }
        catch (JSONException | RuntimeException invalid) { return null; }
    }

    static Bulletin cached(Map<String, ?> snapshot, Instant now) {
        Bulletin value = decode(snapshot.get(KEY));
        return value == null || value.checked().isAfter(now.plusSeconds(300)) ? null : value;
    }

    // Receipt is committed with the accepted headline cache, independently of
    // source-health receipt. An older installation has no evidence of receipt.
    static String reception(Map<String, ?> snapshot, Instant now) {
        Bulletin bulletin = cached(snapshot, now);
        Object raw = snapshot.get(RECEIVED);
        if (bulletin == null || !(raw instanceof String stamp))
            return "Réception locale des titres : inconnue";
        try {
            Instant received = Instant.parse(stamp);
            if (received.isAfter(now) || bulletin.checked().isAfter(received.plusSeconds(300)))
                return "Réception locale des titres : inconnue";
            String result = "Titres reçus sur cet appareil : " + WidgetStatus.freshness(received.toString(), now, 3);
            if (WidgetStatus.radarControlFresh(received, now)
                    && !WidgetStatus.radarControlFresh(bulletin.checked(), now))
                result += " · copie périmée malgré réception";
            return result;
        } catch (RuntimeException invalid) {
            return "Réception locale des titres : inconnue";
        }
    }

    // The widget must distinguish the cached titles from the independent source-health control.
    // No article body, URL, private search, or position is included.
    static String widgetSummary(Map<String, ?> snapshot, Instant now) {
        String failure = AlertPolicy.hasRefreshError(snapshot.get(ERROR))
                ? " · actualisation en échec" : "";
        Bulletin bulletin = cached(snapshot, now);
        if (bulletin == null) return "Titres : copie absente ou illisible" + failure;
        Map<String, Boolean> sources = RadarHealth.headlineSources(snapshot, bulletin.checked(), now);
        String comparison = WidgetStatus.radarHeadlineCoverageNotice(bulletin.checked(), snapshot, now, !sources.isEmpty());
        String qualifier = comparison.isEmpty() ? ""
                : comparison.startsWith("Titres conservés") ? " · copie antérieure" : " · couverture non confirmée";
        String summary = "Titres en cache : " + bulletin.headlines().size() + qualifier + failure
                + "\nCopie : " + WidgetStatus.freshness(bulletin.checked().toString(), now, 3);
        if (bulletin.headlines().isEmpty()) return summary;
        Headline first = bulletin.headlines().get(0);
        String sourceWarning = Boolean.TRUE.equals(sources.get(first.source())) ? ""
                : "\n" + RadarHealth.headlineSourceNotice(sources, first.source());
        return summary + sourceWarning + "\n" + WidgetStatus.clean(first.source(), 32) + " · "
                + WidgetStatus.clean(first.title(), 72)
                + "\n" + publicationLabel(first.published());
    }

    /** Health is accepted first; a bad headline list must not invalidate that independent observation. */
    static boolean accept(SharedPreferences store, JSONObject data, Instant now, BooleanSupplier current)
            throws JSONException {
        if (!current.getAsBoolean()) return false;
        Map<String, ?> snapshot = store.getAll();
        Instant checked = RadarSourceStatus.parsePublishedInstant(string(data, "checked_at"));
        if (!checked.toString().equals(snapshot.get("radar_date"))
                || checked.isAfter(now.plusSeconds(300)))
            throw new IllegalArgumentException("Radar health not accepted");
        // Preserve the last successful content on total outage, even if the remote file has retained items.
        if (!(snapshot.get("radar_ok") instanceof Integer ok) || ok <= 0) return false;
        Bulletin candidate = parse(data, WIRE_LIMIT);
        Bulletin previous = decode(snapshot.get(KEY));
        if (previous != null && candidate.checked().isBefore(previous.checked()))
            throw new IllegalArgumentException("Older radar content");
        SharedPreferences.Editor pending = store.edit().putString(KEY, encode(candidate))
                .putString(RECEIVED, now.toString()).remove(ERROR);
        if (!current.getAsBoolean()) return false;
        if (!pending.commit()) throw new IllegalStateException("Radar cache not confirmed");
        return true;
    }
}
