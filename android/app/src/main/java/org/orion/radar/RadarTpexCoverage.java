package org.orion.radar;

import android.content.SharedPreferences;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import org.json.JSONObject;

/** Descriptive TPEx coverage only, independent of RSS totals and price/alert logic. */
final class RadarTpexCoverage {
    private static final String KEY = "radar_tpex_coverage";
    private static final String CATALOG = "https://data.gov.tw/en/datasets/18418";
    private static final String LICENSE = "https://data.gov.tw/en/license";
    private static final String HEADING = "TPEx · couverture descriptive (jeu 18418, FSC Taïwan, 2015)";
    private static final ZoneId TAIPEI = ZoneId.of("Asia/Taipei");
    private RadarTpexCoverage() {}

    private record Edition(LocalDate date, Instant last, int count) {}

    private static Edition edition(Object date, Object last, Object count, Instant checked) {
        if (!(date instanceof String day) || !day.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")
                || !(last instanceof String stamp) || !(count instanceof Integer || count instanceof Long))
            return null;
        try {
            LocalDate d = LocalDate.parse(day);
            Instant t = RadarSourceStatus.parsePublishedInstant(stamp);
            long n = ((Number) count).longValue();
            if (d.getYear() < 1 || t.isAfter(checked) || d.isAfter(t.atZone(TAIPEI).toLocalDate())
                    || n < 1 || n > 5000) return null;
            return new Edition(d, t, (int) n);
        } catch (RuntimeException invalid) { return null; }
    }

    private static Edition edition(JSONObject row, Instant checked) {
        return edition(row.opt("edition_date"), row.opt("last_ok_at"), row.opt("distinct_issuer_codes"), checked);
    }

    private static JSONObject cached(Map<String, ?> cache) {
        if (!(cache.get(KEY) instanceof String raw) || raw.length() > 1024) return new JSONObject();
        try { return new JSONObject(raw); }
        catch (org.json.JSONException invalid) { return new JSONObject(); }
    }

    private static Instant control(Map<String, ?> cache) {
        if (!(cache.get("radar_date") instanceof String stamp)) return null;
        try { return Instant.parse(stamp); }
        catch (RuntimeException invalid) { return null; }
    }

    static void update(SharedPreferences.Editor editor, Map<String, ?> cache, JSONObject bulletin,
                       Instant checked) throws org.json.JSONException {
        Instant priorControl = control(cache);
        Edition prior = priorControl == null || priorControl.isAfter(checked)
                ? null : edition(cached(cache), priorControl);
        Edition keep = prior;
        String state = "missing";
        if (bulletin.has("tpex_coverage")) {
            state = "invalid";
            if (bulletin.opt("tpex_coverage") instanceof JSONObject row
                    && CATALOG.equals(row.opt("url")) && LICENSE.equals(row.opt("license"))
                    && row.opt("ok") instanceof Boolean ok) {
                Edition candidate = edition(row, checked);
                boolean hasEdition = row.has("edition_date") || row.has("last_ok_at")
                        || row.has("distinct_issuer_codes");
                boolean nonRegressing = candidate != null && (prior == null ||
                        (!candidate.date().isBefore(prior.date()) && !candidate.last().isBefore(prior.last())
                        && (!candidate.last().equals(prior.last()) || candidate.equals(prior))));
                if (ok && nonRegressing && candidate.last().equals(checked)) {
                    keep = candidate;
                    state = "ok";
                } else if (!ok) {
                    // A failed control cannot establish a new success at its own timestamp.
                    // An identical edition already observed locally may survive a replay.
                    boolean historical = nonRegressing && (candidate.last().isBefore(checked)
                            || candidate.equals(prior));
                    if (!hasEdition || historical) {
                        if (historical) keep = candidate;
                        state = "unavailable";
                    }
                }
            }
        }
        JSONObject normalized = new JSONObject().put("state", state);
        if (keep != null) normalized.put("edition_date", keep.date().toString())
                .put("last_ok_at", keep.last().toString()).put("distinct_issuer_codes", keep.count());
        editor.putString(KEY, normalized.toString());
    }

    // The full attribution and limits are available in the Radar destination.
    static String compact(Map<String, ?> cache, Instant now) {
        if (!cache.containsKey(KEY)) return "";
        JSONObject row = cached(cache);
        Instant checked = control(cache);
        if (checked == null || checked.isAfter(now.plusSeconds(300)))
            return "TPEx : couverture non confirmée";
        Edition last = edition(row, checked);
        String state = row.optString("state", "");
        boolean current = "ok".equals(state) && last != null && last.last().equals(checked);
        if (last == null && "missing".equals(state)) return "";
        String status = current ? "accessible au contrôle" : switch (state) {
            case "unavailable" -> "collecte indisponible";
            case "invalid" -> "métadonnées invalides";
            default -> "non confirmée";
        };
        return "TPEx : " + status + (last == null ? "" :
                "\n" + last.count() + " codes distincts · édition " + last.date()
                + "\n" + WidgetStatus.freshness(last.last().toString(), now, 3));
    }

    static String text(Map<String, ?> cache, Instant now) {
        JSONObject row = cached(cache);
        Instant checked = control(cache);
        if (checked == null || checked.isAfter(now.plusSeconds(300))) return HEADING + "\nDonnées indisponibles.";
        Edition last = edition(row, checked);
        String state = row.optString("state", "");
        boolean current = "ok".equals(state) && last != null && last.last().equals(checked);
        String status = current ? "Accessible au dernier contrôle" : switch (state) {
            case "unavailable" -> "Collecte indisponible au dernier contrôle";
            case "invalid" -> "Métadonnées invalides au dernier contrôle";
            default -> "Couverture non confirmée au dernier contrôle";
        };
        String detail = last == null ? "\nAucune édition validée en cache."
                : "\n" + (current ? "Édition du " : "Dernière édition validée du ") + last.date()
                + " : " + last.count() + " codes émetteurs distincts\n"
                + WidgetStatus.freshness(last.last().toString(), now, 3);
        return HEADING + "\n" + status + detail
                + "\nCe décompte ne représente ni toutes les sociétés cotées ni un signal financier."
                + "\nSource : " + CATALOG + "\nOpen Government Data License 1.0 : " + LICENSE;
    }
}
