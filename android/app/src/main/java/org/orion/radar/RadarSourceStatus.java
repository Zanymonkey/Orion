package org.orion.radar;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;

/** Public feed health only; never renders article titles or portfolio data. */
final class RadarSourceStatus {
    private static final Duration MAX_AGE = Duration.ofHours(3);
    private RadarSourceStatus() {}

    // Android API 26 Instant.parse accepts Z but not the offset emitted by Python.
    // Require a complete timestamp with explicit offset, never local time.
    static Instant parsePublishedInstant(String value) {
        if (value == null || value.length() > 64
                || !value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]{1,9})?(Z|[+-][0-9]{2}:[0-9]{2})"))
            throw new IllegalArgumentException("Invalid radar timestamp");
        return OffsetDateTime.parse(value).toInstant();
    }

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
            Instant date = parsePublishedInstant(previous);
            return date.isAfter(checkedAt) ? "" : date.toString();
        } catch (RuntimeException e) { return ""; }
    }

    // A failed check must not erase a newer, previously observed success for the same source.
    static String lastSuccess(boolean ok, String declared, Instant checkedAt,
                              String cached, Instant cachedCheckedAt) {
        String current = lastSuccess(ok, declared, checkedAt);
        if (ok) return current;
        // A failed control may carry an older success, but cannot establish a
        // success at its own timestamp. Only an already cached observation
        // can retain that timestamp during a replay of the same control.
        if (current.equals(checkedAt.toString())) current = "";
        if (cachedCheckedAt == null || cachedCheckedAt.isAfter(checkedAt)) return current;
        String prior = lastSuccess(false, cached, cachedCheckedAt);
        if (prior.isEmpty()) return current;
        return current.isEmpty() || Instant.parse(prior).isAfter(Instant.parse(current)) ? prior : current;
    }

    // A cached row must carry its own validated success date, not just an OK flag.
    static boolean validCachedLast(boolean ok, Object raw, Instant checked) {
        if (!(raw instanceof String stamp) || checked == null) return false;
        if (stamp.isEmpty()) return !ok;
        try {
            Instant date = parsePublishedInstant(stamp);
            return ok ? date.equals(checked) : !date.isAfter(checked);
        } catch (RuntimeException invalid) { return false; }
    }

    static Integer entryCount(boolean ok, Object raw) {
        if (!ok || !(raw instanceof Integer || raw instanceof Long)) return null;
        long value = ((Number) raw).longValue();
        return value >= 0 && value <= Integer.MAX_VALUE ? (int) value : null;
    }

    static String entryCountSuffix(boolean ok, Object raw) {
        if (!ok) return "";
        Integer count = entryCount(ok, raw);
        return count == null ? " ; nombre d\u2019entr\u00e9es non renseign\u00e9"
                : " ; entr\u00e9es renvoy\u00e9es au contr\u00f4le : " + count;
    }

    static String retryAfter(boolean ok, Object raw, Instant checkedAt) {
        if (ok || checkedAt == null || !(raw instanceof String value) || value.length() > 64) return "";
        try {
            Instant retry = parsePublishedInstant(value);
            return retry.isAfter(checkedAt) ? retry.toString() : "";
        } catch (RuntimeException invalid) { return ""; }
    }

    static String retrySuffix(boolean ok, Object raw, Instant checkedAt, Instant now) {
        String retry = retryAfter(ok, raw, checkedAt);
        if (retry.isEmpty() || now == null) return "";
        return " ; reprise non confirm\u00e9e, d\u00e9lai publi\u00e9 jusqu\u2019au " + retry
                + (Instant.parse(retry).isAfter(now) ? " (en cours)" : " (\u00e9chu)");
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
