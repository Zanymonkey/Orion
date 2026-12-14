package org.orion.radar;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Counts only: never transfers position identifiers, quantities or prices to the launcher. */
final class PortfolioSummary {
    private int total, stops, targets, between, unavailable;

    void add(BigDecimal close, LocalDate date, BigDecimal stop, BigDecimal target, LocalDate today) {
        total++;
        if (close == null || date == null) { unavailable++; return; }
        long age = ChronoUnit.DAYS.between(date, today);
        if (age < 0 || age > 7) { unavailable++; return; }
        if (close.compareTo(stop) <= 0) stops++;
        else if (close.compareTo(target) >= 0) targets++;
        else between++;
    }

    void unavailable() { total++; unavailable++; }

    String text() {
        if (total == 0) return "Aucune position locale.";
        return total + " positions locales · clôtures importées\n"
                + stops + " stop / " + targets + " objectif / " + between + " entre seuils\n"
                + unavailable + " sans clôture récente ou exploitable (4 j TWSE, 7 j autres)";
    }
}
