package org.orion.radar;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Reader for the existing private registry format; no network, disk copy or persisted URI. */
record LocalAssetRegistry(LocalAssetIndex index, String source, String updated) {
    private static final int MAX_BYTES = 5_000_000;

    // The most recently selected company registry may annotate cards while its search
    // screen lives. No Context, Intent extra, preference, file or widget state is kept.
    private static Object companyOwner;
    private static LocalAssetRegistry companySession;

    static synchronized void installCompanySession(Object owner, LocalAssetRegistry registry) {
        if (owner == null || registry == null) throw new IllegalArgumentException("Session de registre invalide");
        if (!TwseCompanyRegistry.marketFor(registry.source()).isEmpty()) {
            companyOwner = owner;
            companySession = registry;
        } else {
            companyOwner = null;
            companySession = null;
        }
    }

    static synchronized void forgetCompanySession(Object owner) {
        if (companyOwner == owner) {
            companyOwner = null;
            companySession = null;
        }
    }

    static synchronized LocalAssetIndex.Entry companyFor(String symbol) {
        if (companySession == null || symbol == null) return null;
        String market = TwseCompanyRegistry.marketFor(companySession.source());
        if (market.isEmpty() || !symbol.startsWith(market + ":")) return null;
        var entry = companySession.index().exactEntry(symbol);
        return entry != null && entry.reportDate() != null ? entry : null;
    }

    static LocalAssetRegistry read(InputStream input) throws IOException, JSONException {
        if (input == null) throw new IOException("Registre indisponible");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n; (n = input.read(buffer)) != -1;) {
            if (Thread.currentThread().isInterrupted() || n > MAX_BYTES - bytes.size())
                throw new IOException("Registre interrompu ou trop volumineux");
            bytes.write(buffer, 0, n);
        }
        String json = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
        if (json.startsWith("\uFEFF")) json = json.substring(1);
        var today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Taipei"));
        if (json.trim().startsWith("[")) return TwseCompanyRegistry.readJson(json, today);
        if (!json.trim().startsWith("{")) return TwseCompanyRegistry.read(json, today);
        JSONObject root = new JSONObject(json);
        JSONArray assets = root.getJSONArray("assets");
        if (assets.length() == 0 || assets.length() > LocalAssetIndex.MAX_ENTRIES)
            throw new IllegalArgumentException("Taille du registre invalide");
        List<LocalAssetIndex.Entry> rows = new ArrayList<>(assets.length());
        for (int i = 0; i < assets.length(); i++) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("Import interrompu");
            JSONObject row = assets.getJSONObject(i);
            Object cik = row.opt("cik");
            String issuer = "";
            if (cik != null && cik != JSONObject.NULL) {
                if (!(cik instanceof String) && !(cik instanceof Number))
                    throw new IllegalArgumentException("CIK invalide");
                issuer = cik.toString();
                if (!issuer.matches("[0-9]{1,10}") || Long.parseLong(issuer) == 0)
                    throw new IllegalArgumentException("CIK invalide");
            }
            rows.add(new LocalAssetIndex.Entry(required(row, "name"), required(row, "ticker"),
                    required(row, "market"), optional(row, "isin"), issuer));
        }
        String source = optional(root, "source");
        String updated = optional(root, "updated_at");
        if (!source.isEmpty()) source = LocalAssetIndex.clean(source, 500);
        if (!updated.isEmpty()) updated = normalizeUpdatedAt(LocalAssetIndex.clean(updated, 64));
        return new LocalAssetRegistry(new LocalAssetIndex(rows), source, updated);
    }

    // Android API 26 Instant.parse accepts Z but rejects the Python exporter's +00:00.
    // Validate the explicit offset and parse the same wall time with Z, then subtract
    // the offset. This preserves fractional seconds and the original instant.
    private static String normalizeUpdatedAt(String value) {
        if (value.matches(".*[+-][0-9]{2}:[0-9]{2}")) {
            int boundary = value.length() - 6;
            ZoneOffset offset = ZoneOffset.of(value.substring(boundary));
            return Instant.parse(value.substring(0, boundary) + "Z")
                    .minusSeconds(offset.getTotalSeconds()).toString();
        }
        return Instant.parse(value).toString();
    }

    private static String required(JSONObject row, String key) throws JSONException {
        if (row.opt(key) instanceof String value && !value.isEmpty()) return value;
        throw new JSONException("Champ obligatoire invalide");
    }

    private static String optional(JSONObject row, String key) throws JSONException {
        Object value = row.opt(key);
        if (value == null || value == JSONObject.NULL) return "";
        if (value instanceof String text) return text;
        throw new JSONException("Champ facultatif invalide");
    }

    String classification(LocalAssetIndex.Entry entry, java.time.LocalDate today) {
        if (entry.reportDate() == null || !entry.market().equals(TwseCompanyRegistry.marketFor(source))
                || index.analysisKey(entry).isEmpty()) return "";
        return TwseCompanyRegistry.describe(entry, today);
    }

    String description() {
        return index.size() + " identités importées en mémoire"
                + "\nSource déclarée : " + (source.isEmpty() ? "non renseignée" : source)
                + "\nDate déclarée : " + (updated.isEmpty() ? "inconnue" : updated)
                + "\nCotation active et correspondance non vérifiées."
                + (TwseCompanyRegistry.attributionFor(source).isEmpty() ? "" : "\n" + TwseCompanyRegistry.attributionFor(source));
    }
}
