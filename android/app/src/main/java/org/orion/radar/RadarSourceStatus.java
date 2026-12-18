package org.orion.radar;

import java.time.Duration;
import java.time.Instant;

/** Public feed health only; never renders article titles or portfolio data. */
final class RadarSourceStatus {
    private static final Duration MAX_AGE = Duration.ofHours(3);
    private RadarSourceStatus() {}

    // Null represents an absent preference; unexpected types are never cast by the UI.
    static String cacheIssue(Object cached, Object checked) {
        if (cached == null || "".equals(cached)) return "Détail indisponible : actualiser le radar.";
        if (!(cached instanceof String) || !(checked instanceof String))
            return "Détail illisible : actualiser le radar.";
        return null; // The JSON and timestamp still require validation.
    }

    static String lastSuccess(boolean ok, String previous, Instant checkedAt) {
        if (ok) return checkedAt.toString();
        try {
            Instant date = Instant.parse(previous);
            return date.isAfter(checkedAt) ? "" : date.toString();
        } catch (RuntimeException e) { return ""; }
    }

    // A failed check must not erase a newer, previously observed success for the same source.
    static String lastSuccess(boolean ok, String declared, Instant checkedAt,
                              String cached, Instant cachedCheckedAt) {
        String current = lastSuccess(ok, declared, checkedAt);
        if (ok || cachedCheckedAt == null || cachedCheckedAt.isAfter(checkedAt)) return current;
        String prior = lastSuccess(false, cached, cachedCheckedAt);
        if (prior.isEmpty()) return current;
        return current.isEmpty() || Instant.parse(prior).isAfter(Instant.parse(current)) ? prior : current;
    }

    static String line(String name, boolean ok, String last, Instant checkedAt, Instant now) {
        String clean = name.replaceAll("[\\p{Cc}\\p{Cf}]", " ").trim();
        if (clean.length() > 120) {
            int end = Character.isHighSurrogate(clean.charAt(119)) ? 119 : 120;
            clean = clean.substring(0, end) + "…";
        }
        if (clean.isEmpty()) clean = "Source sans nom";
        String status = ok ? "accessible au contrôle" : "en échec au contrôle";
        String success = lastSuccess(ok, last, checkedAt);
        if (success.isEmpty()) return clean + " — " + status + " ; dernière réussite inconnue";
        Instant date = Instant.parse(success);
        if (date.isAfter(now.plusSeconds(300))) return clean + " — horodatage invalide";
        return clean + " — " + status + " ; dernière réussite : " + success
                + (Duration.between(date, now).compareTo(MAX_AGE) > 0 ? " (périmée)" : "");
    }
}
