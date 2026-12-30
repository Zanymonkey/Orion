package org.orion.radar;

import java.time.Duration;
import java.time.Instant;

final class WidgetStatus {
    private WidgetStatus() {}
    static final int ALERT_CACHE_LIMIT = 50;
    static final int PAGE_COUNT = 7;
    static final int TWSE_PAGE = 6;
    static final int DEFAULT_PAGES = (1 << TWSE_PAGE) - 1;
    static final int ALL_PAGES = (1 << PAGE_COUNT) - 1;
    static int page(int value) { return Math.floorMod(value, PAGE_COUNT); }
    static int mask(int value) {
        int valid = value & ALL_PAGES;
        return valid == 0 ? DEFAULT_PAGES : valid;
    }
    static int selectedPage(int value, int enabled) {
        int allowed = mask(enabled);
        int start = page(value);
        for (int i = 0; i < PAGE_COUNT; i++) {
            int candidate = page(start + i);
            if ((allowed & (1 << candidate)) != 0) return candidate;
        }
        throw new AssertionError("Invalid page mask");
    }
    static int nextPage(int value, int enabled) {
        return selectedPage(selectedPage(value, enabled) + 1, enabled);
    }
    // JobScheduler availability is not guaranteed. A failed request must not be
    // mistaken for a pending or accepted refresh.
    static boolean refreshAccepted(java.util.function.BooleanSupplier attempt) {
        try { return attempt.getAsBoolean(); }
        catch (RuntimeException unavailable) { return false; }
    }

    // A launcher failure for one instance must not prevent updating the others.
    // The diagnostic deliberately receives no widget ID, exception or private content.
    static void renderEach(int[] ids, java.util.function.IntConsumer render, Runnable failed) {
        for (int id : ids) {
            try { render.accept(id); }
            catch (RuntimeException unavailable) {
                try { failed.run(); }
                catch (RuntimeException diagnosticUnavailable) { /* continue with other instances */ }
            }
        }
    }

    static String freshness(String iso, Instant now, long hours) {
        try {
            Instant time = Instant.parse(iso);
            if (time.isAfter(now.plusSeconds(300))) return "Horodatage futur invalide";
            return (Duration.between(time, now).compareTo(Duration.ofHours(hours)) > 0
                    ? "Périmé · " : "Daté du ") + time.toString();
        } catch (RuntimeException e) { return "Date inconnue"; }
    }
    // An aggregate success is historical: retain it across a valid outage bulletin,
    // but never trust a malformed date or one later than its own cached control.
    static String cachedRadarSuccess(Object last, Object checked) {
        if (!(last instanceof String success) || !(checked instanceof String control)) return "";
        try {
            Instant date = Instant.parse(success);
            return date.isAfter(Instant.parse(control)) ? "" : date.toString();
        } catch (RuntimeException e) { return ""; }
    }

    static String radarLastSuccess(String known, String sourceDate, boolean ok, Instant checkedAt) {
        if (ok) return checkedAt.toString();
        try {
            Instant candidate = Instant.parse(sourceDate);
            if (!candidate.isAfter(checkedAt) && (known.isEmpty() || candidate.isAfter(Instant.parse(known))))
                return candidate.toString();
        } catch (RuntimeException ignored) {
            // Previous snapshots and a source that has never worked may have no date.
        }
        return known;
    }

    static String radarSummary(int ok, int total, String lastOk, Instant now) {
        String coverage = ok + "/" + total + " sources accessibles"
                + (ok < total ? " · contrôle partiel" : " au dernier contrôle");
        String date = lastOk.isEmpty() ? "Dernière collecte réussie : inconnue"
                : "Dernière collecte réussie : " + freshness(lastOk, now, 3);
        return (ok == 0 ? "Aucune source disponible au dernier contrôle" : coverage) + "\n" + date;
    }

    // An unreadable error marker must not hide an otherwise valid cached bulletin.
    static String refreshFailureSuffix(Object error) {
        if (error == null || "".equals(error)) return "";
        if ("schedule".equals(error)) return "\nPlanification de l’actualisation en échec";
        return error instanceof String ? "\nDernière actualisation en échec"
                : "\nDernière actualisation : état illisible";
    }

    // Coverage describes a dated control, not the current network state.
    static String radarCachedSummary(java.util.Map<String, ?> cache, Instant now) {
        if (!cache.containsKey("radar_date")) return "Radar non synchronisé";
        Object rawDate = cache.get("radar_date");
        if (!(rawDate instanceof String checked)) return "Contrôle du radar illisible";
        String control = freshness(checked, now, 3);
        if (control.equals("Date inconnue") || control.equals("Horodatage futur invalide"))
            return "Contrôle du radar invalide : " + control;
        if (!(cache.get("radar_ok") instanceof Integer ok)
                || !(cache.get("radar_total") instanceof Integer total)
                || total < 1 || total > 100 || ok < 0 || ok > total)
            return "Couverture du radar illisible";
        Object success = cache.containsKey("radar_success") ? cache.get("radar_success")
                : ok > 0 ? checked : ""; // Legacy cache only.
        String last = cachedRadarSuccess(success, checked);
        // An outage or missing success date must still identify the control that measured coverage.
        String prefix = control.startsWith("Périmé") ? "Contrôle périmé · " + checked + "\n"
                : ok == 0 || !last.equals(Instant.parse(checked).toString()) ? "Contrôle du " + checked + "\n" : "";
        return prefix + radarSummary(ok, total, last, now);
    }

    // The local receipt time is not a new provider control. Re-downloading the
    // same old bulletin can prove local reception, never renew provider freshness.
    // Missing legacy metadata is not inferred from the hosted timestamp.
    static String radarReception(java.util.Map<String, ?> cache, Instant now) {
        Object receipt = cache.get("radar_received_at");
        if (!(receipt instanceof String stamp)
                || !(cache.get("radar_date") instanceof String controlStamp) || now == null)
            return "Réception locale : inconnue";
        try {
            Instant received = Instant.parse(stamp);
            Instant control = Instant.parse(controlStamp);
            if (received.isAfter(now) || control.isAfter(received.plusSeconds(300)))
                return "Réception locale : inconnue";
            String result = "Reçu sur cet appareil : " + freshness(received.toString(), now, 3);
            if (radarControlFresh(received, now) && !radarControlFresh(control, now))
                result += " · bulletin périmé malgré réception";
            return result;
        } catch (RuntimeException invalid) {
            return "Réception locale : inconnue";
        }
    }

    // A dated control can describe past coverage without confirming current availability.
    static boolean radarControlFresh(Instant control, Instant now) {
        return control != null && now != null && !control.isAfter(now.plusSeconds(300))
                && Duration.between(control, now).compareTo(Duration.ofHours(3)) <= 0;
    }

    // A source-control snapshot cannot confirm a different cached bulletin.
    static boolean radarControlMatches(Instant bulletin, Instant control, Instant now) {
        return bulletin != null && bulletin.equals(control) && radarControlFresh(control, now);
    }

    // A matching timestamp alone cannot establish that the independently cached
    // health control measured any available sources. Keep old titles visible, but
    // do not confirm their coverage when the counters are absent or contradictory.
    static String radarHeadlineCoverageNotice(Instant bulletin, java.util.Map<String, ?> cache, Instant now) {
        if (!(cache.get("radar_ok") instanceof Integer ok)
                || !(cache.get("radar_total") instanceof Integer total)
                || total < 1 || total > 100 || ok < 0 || ok > total)
            return "Couverture des titres non confirmée : contrôle illisible.";
        String dateNotice = radarHeadlineNotice(bulletin, cache.get("radar_date"), now);
        if (!dateNotice.isEmpty()) return dateNotice;
        // An identical date is not sufficient after the shared freshness window.
        if (!radarControlFresh(bulletin, now))
            return "Couverture des titres non confirmée : contrôle périmé.";
        return ok == 0 ? "Couverture des titres non confirmée : aucune source disponible au contrôle."
                : "";
    }

    // A plausible aggregate is insufficient if the independently cached detail
    // cannot be validated against it.
    static String radarHeadlineCoverageNotice(Instant bulletin, java.util.Map<String, ?> cache,
                                              Instant now, boolean detailValidated) {
        String notice = radarHeadlineCoverageNotice(bulletin, cache, now);
        if (!notice.isEmpty() || detailValidated) return notice;
        return "Couverture des titres non confirmée : détail des sources illisible ou incohérent.";
    }

    static String radarHeadlineNotice(Instant bulletin, Object checked, Instant now) {
        if (!(checked instanceof String stamp)) return "Comparaison titres / contrôle indisponible.";
        try {
            Instant control = Instant.parse(stamp);
            if (control.isAfter(now.plusSeconds(300))) return "Comparaison titres / contrôle indisponible.";
            if (bulletin.isBefore(control)) return "Titres conservés d’un contrôle antérieur ; le dernier contrôle ne les actualise pas.";
            if (bulletin.isAfter(control)) return "Copie des titres plus récente que le contrôle disponible ; couverture non confirmée.";
            return "";
        } catch (RuntimeException invalid) { return "Comparaison titres / contrôle indisponible."; }
    }

    // Only the validated bulletin supplies the count, headline and dates.
    static String alertSummary(Instant bulletin, int count, String title, Instant published,
                               Instant now, String suffix) {
        if (bulletin == null || bulletin.isAfter(now) || count < 0 || count > ALERT_CACHE_LIMIT
                || (count > 0 && (title == null || clean(title, 72).isEmpty()
                        || published == null || published.isAfter(bulletin))))
            return "Bulletin local illisible ou date invalide" + suffix;
        return "Flux : " + freshness(bulletin.toString(), now, 48)
                + (count == 0 ? "" : "\n" + clean(title, 72)) + suffix
                + "\n" + count + (count == 1 ? " alerte en cache" : " alertes en cache")
                + (count == ALERT_CACHE_LIMIT ? " · plafond atteint" : "")
                + (count == 0 ? "" : "\nPublié : " + freshness(published.toString(), now, 48));
    }

    static String clean(String value, int limit) {
        String s = value.replaceAll("[\\p{Cc}\\p{Cf}]", " ").trim();
        if (s.length() <= limit) return s;
        int end = limit;
        if (Character.isHighSurrogate(s.charAt(end - 1))) end--;
        return s.substring(0, end) + "…";
    }
}
