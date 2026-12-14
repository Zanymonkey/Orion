package org.orion.radar;

import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class WikidataAssets {
    private static final String API = "https://www.wikidata.org/w/api.php";
    private static final int MAX_CHARS = 3_000_000;
    private static final int MAX_RESULTS = 8;

    record Identity(String id, String label, String description) {}
    record Match(Identity identity, Set<String> tickers, Set<String> isins, Set<String> exchanges) {
        boolean hasListingMetadata() {
            return !tickers.isEmpty() || !isins.isEmpty() || !exchanges.isEmpty();
        }
    }

    static List<Match> search(String name) throws IOException, JSONException {
        Uri.Builder search = request("wbsearchentities").appendQueryParameter("search", name)
                .appendQueryParameter("language", "fr").appendQueryParameter("uselang", "fr")
                .appendQueryParameter("limit", String.valueOf(MAX_RESULTS));
        List<Identity> identities = identities(fetch(search));
        if (identities.isEmpty()) return new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (Identity identity : identities) ids.add(identity.id());
        JSONObject entities;
        try {
            entities = fetch(request("wbgetentities").appendQueryParameter("ids", String.join("|", ids))
                    .appendQueryParameter("props", "claims")).getJSONObject("entities");
        } catch (IOException | JSONException e) {
            // Name matches remain usable when the optional listing metadata is unavailable.
            entities = new JSONObject();
        }
        return matches(identities, entities);
    }

    private static Uri.Builder request(String action) {
        return Uri.parse(API).buildUpon().appendQueryParameter("action", action)
                .appendQueryParameter("format", "json").appendQueryParameter("maxlag", "5");
    }

    private static JSONObject fetch(Uri.Builder query) throws IOException, JSONException {
        URL url = new URL(query.build().toString());
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(7000);
        connection.setRequestProperty("User-Agent", "ORION/0.1 (https://github.com/Zanymonkey/Orion)");
        connection.setRequestProperty("Accept", "application/json");
        try {
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                throw new IOException("Wikidata indisponible");
            }
            try (InputStreamReader input = new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8)) {
                StringBuilder body = new StringBuilder();
                char[] buffer = new char[4096];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (count > MAX_CHARS - body.length()) throw new IOException("Réponse Wikidata trop volumineuse");
                    body.append(buffer, 0, count);
                }
                JSONObject response = new JSONObject(body.toString());
                if (response.has("error")) throw new IOException("Erreur Wikidata");
                return response;
            }
        } finally {
            connection.disconnect();
        }
    }

    static List<Identity> identities(JSONObject response) throws JSONException {
        JSONArray rows = response.getJSONArray("search");
        List<Identity> identities = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (int i = 0; i < Math.min(rows.length(), MAX_RESULTS); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) continue;
            String id = row.optString("id");
            String label = row.optString("label");
            if (id.matches("Q[1-9][0-9]{0,15}") && !label.trim().isEmpty() && seen.add(id)) {
                identities.add(new Identity(id, label, row.optString("description")));
            }
        }
        return identities;
    }

    static List<Match> matches(List<Identity> identities, JSONObject entities) {
        List<Match> matches = new ArrayList<>();
        for (Identity identity : identities) {
            JSONObject entity = entities.optJSONObject(identity.id());
            JSONObject claims = entity == null ? null : entity.optJSONObject("claims");
            Set<String> tickers = values(claims, "P249");
            Set<String> exchanges = values(claims, "P414");
            matches.add(new Match(identity, tickers, values(claims, "P946"), exchanges));
        }
        matches.sort(Comparator.comparing(Match::hasListingMetadata).reversed());
        return matches;
    }

    private static Set<String> values(JSONObject claims, String property) {
        Set<String> values = new LinkedHashSet<>();
        JSONArray statements = claims == null ? null : claims.optJSONArray(property);
        if (claims == null) return values;
        for (int i = 0; statements != null && i < statements.length() && values.size() < 5; i++) {
            JSONObject statement = statements.optJSONObject(i);
            if (statement == null || "deprecated".equals(statement.optString("rank"))) continue;
            addValue(values, property, statement.optJSONObject("mainsnak"));
        }
        if ("P249".equals(property)) {
            JSONArray listings = claims.optJSONArray("P414");
            for (int i = 0; listings != null && i < listings.length() && values.size() < 5; i++) {
                JSONObject listing = listings.optJSONObject(i);
                if (listing == null || "deprecated".equals(listing.optString("rank"))) continue;
                JSONObject qualifiers = listing.optJSONObject("qualifiers");
                JSONArray symbols = qualifiers == null ? null : qualifiers.optJSONArray("P249");
                for (int j = 0; symbols != null && j < symbols.length() && values.size() < 5; j++) {
                    addValue(values, property, symbols.optJSONObject(j));
                }
            }
        }
        return values;
    }

    private static void addValue(Set<String> values, String property, JSONObject snak) {
        JSONObject data = snak == null ? null : snak.optJSONObject("datavalue");
        Object value = data == null ? null : data.opt("value");
        if ("P414".equals(property) && value instanceof JSONObject exchange) value = exchange.optString("id");
        if (value instanceof String text && validValue(property, text)) values.add(text);
    }

    private static boolean validValue(String property, String value) {
        return switch (property) {
            case "P414" -> value.matches("Q[1-9][0-9]{0,15}");
            case "P946" -> value.matches("[A-Z]{2}[A-Z0-9]{9}[0-9]");
            default -> !value.trim().isEmpty() && value.length() <= 32
                    && value.chars().noneMatch(Character::isISOControl);
        };
    }
}
