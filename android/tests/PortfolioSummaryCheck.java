package org.orion.radar;

import java.math.BigDecimal;
import java.time.LocalDate;

final class PortfolioSummaryCheck {
    public static void main(String[] args) {
        LocalDate today = LocalDate.of(2026, 12, 14);
        BigDecimal stop = BigDecimal.valueOf(90), target = BigDecimal.valueOf(120);
        PortfolioSummary s = new PortfolioSummary();
        if (!s.text().equals("Aucune position locale.")) throw new AssertionError(s.text());
        s.add(stop, today.minusDays(7), stop, target, today);
        s.add(target, today, stop, target, today);
        s.add(BigDecimal.valueOf(100), today, stop, target, today);
        s.add(stop, today.minusDays(8), stop, target, today);
        s.add(target, today.plusDays(1), stop, target, today);
        s.add(null, null, stop, target, today);
        s.unavailable();
        String expected = "7 positions locales · clôtures importées\n1 stop / 1 objectif / 1 entre seuils\n4 sans clôture récente ou exploitable (4 j TWSE, 7 j autres)";
        if (!s.text().equals(expected)) throw new AssertionError(s.text());
        System.out.println("Portfolio summary: 8 checks passed (empty + 7 inputs)");
    }
}
