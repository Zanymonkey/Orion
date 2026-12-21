package org.orion.radar;

import java.time.LocalDate;

/** A historical session must be a civil date and must not be in the future. */
final class PositionQuoteDates {
    private PositionQuoteDates() {}

    static boolean historical(LocalDate session, LocalDate today) {
        return session != null && today != null && session.getYear() >= 1
                && session.getYear() <= 9999 && today.getYear() >= 1
                && today.getYear() <= 9999 && !session.isAfter(today);
    }
}
