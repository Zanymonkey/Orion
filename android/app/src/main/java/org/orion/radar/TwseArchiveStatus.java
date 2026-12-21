package org.orion.radar;

import java.time.LocalDate;
import java.util.Map;

/** Last attempted descriptive collection, not proof of fresh or complete prices. */
final class TwseArchiveStatus {
    private TwseArchiveStatus() {}
    static final String ENABLED = "enabled";
    static final String ATTEMPT = "attempt";
    static final String RESULT = "result";

    record State(boolean enabled, LocalDate day, String result, boolean invalid) {
        String detail() {
            if (invalid) return "État de collecte illisible : vérifier l’horloge et les données locales.";
            if (!enabled) return "Collecte descriptive automatique désactivée.";
            if (day == null) return "Aucune tentative automatique enregistrée.";
            String message = switch (result) {
                case "0" -> "Aucun historique confirmé (flux indisponible, ancien ou invalide)";
                case "1" -> "Un historique confirmé pour cette séance";
                case "2" -> "Deux historiques confirmés pour cette séance";
                default -> "Résultat non confirmé";
            };
            return "Dernière tentative automatique : " + day + " (Taïwan). " + message + ".";
        }
        String compact() {
            if (invalid) return "Auto : état illisible";
            if (!enabled) return "Auto : désactivée";
            if (day == null) return "Auto : sans essai";
            String outcome = switch (result) {
                case "0", "1", "2" -> result + "/2";
                default -> "non confirmé";
            };
            return "Auto : " + outcome + " · " + day;
        }
    }

    static State unavailable() {
        return new State(false, null, "", true);
    }

    private static boolean civil(LocalDate day) {
        return day != null && day.getYear() >= 1 && day.getYear() <= 9999;
    }

    static boolean canAttempt(Map<String, ?> values, LocalDate today) {
        State state = read(values, today);
        return !state.invalid() && state.enabled() && (state.day() == null || state.day().isBefore(today));
    }

    static State read(Map<String, ?> values, LocalDate today) {
        if (values == null || !civil(today)) return unavailable();
        if (values.containsKey(ENABLED) && !(values.get(ENABLED) instanceof Boolean))
            return unavailable();
        if (!Boolean.TRUE.equals(values.get(ENABLED))) return new State(false, null, "", false);
        // The reservation writes both fields atomically. An orphaned result cannot
        // establish that today's request has not already been made.
        if (!values.containsKey(ATTEMPT))
            return values.containsKey(RESULT) ? unavailable() : new State(true, null, "", false);
        try {
            if (!(values.get(ATTEMPT) instanceof String raw)) return unavailable();
            LocalDate day = LocalDate.parse(raw);
            if (!civil(day) || !day.toString().equals(raw) || day.isAfter(today)) return unavailable();
            Object rawResult = values.get(RESULT);
            return new State(true, day, rawResult instanceof String value ? value : "", false);
        } catch (RuntimeException invalid) { return unavailable(); }
    }
}
