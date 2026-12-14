package org.orion.radar;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** A deliberately minimal local snapshot: no symbol, price, file or source. */
final class StrategyWidgetSummary {
    static final String KEY = "strategy_snapshot_v1";
    static final String EMPTY = "Ouvrir l’analyse locale sur historique OHLC.";

    static String snapshot(LocalDate day, LocalDate today, boolean adjusted, int observations, boolean candidate) {
        if (!adjusted || observations < 60 || !recent(day, today)) return "";
        return day + (candidate ? "|candidate" : "|none");
    }

    private static boolean recent(LocalDate day, LocalDate today) {
        if (day == null || today == null) return false;
        long age = ChronoUnit.DAYS.between(day, today);
        return age >= 0 && age <= 7;
    }

    static String render(String snapshot, LocalDate today) {
        if (snapshot == null || !snapshot.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}\\|(?:candidate|none)")) return EMPTY;
        try {
            LocalDate day = LocalDate.parse(snapshot.substring(0, 10));
            if (today == null || day.isAfter(today)) return EMPTY;
            if (!recent(day, today)) return "Analyse locale périmée · " + day + "\nImporter un historique récent.";
            return "Analyse importée · " + day + "\n"
                    + (snapshot.endsWith("|candidate") ? "Candidat technique expérimental" : "Aucun candidat technique")
                    + "\nPas de suivi automatique.";
        } catch (RuntimeException invalid) { return EMPTY; }
    }
}
