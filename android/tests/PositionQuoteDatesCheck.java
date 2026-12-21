package org.orion.radar;

import java.time.LocalDate;

final class PositionQuoteDatesCheck {
    private static int checks;
    private static void check(boolean value) {
        if (!value) throw new AssertionError("Position quote date check " + (checks + 1));
        checks++;
    }
    public static void main(String[] args) {
        LocalDate today = LocalDate.of(2026, 12, 16);
        check(PositionQuoteDates.historical(today, today));
        check(PositionQuoteDates.historical(today.minusDays(1), today));
        check(PositionQuoteDates.historical(today.minusDays(8), today));
        check(PositionQuoteDates.historical(LocalDate.of(1, 1, 1), today));
        check(!PositionQuoteDates.historical(today.plusDays(1), today));
        check(!PositionQuoteDates.historical(today, today.minusDays(1)));
        check(!PositionQuoteDates.historical(LocalDate.of(0, 12, 31), today));
        check(!PositionQuoteDates.historical(LocalDate.of(-1, 1, 1), today));
        check(!PositionQuoteDates.historical(LocalDate.of(10000, 1, 1), LocalDate.of(10000, 1, 1)));
        check(!PositionQuoteDates.historical(null, today));
        check(!PositionQuoteDates.historical(today, null));
        check(!PositionQuoteDates.historical(today, LocalDate.of(10000, 1, 1)));
        check(!PositionQuoteDates.historical(today, LocalDate.MAX));
        check(!PositionQuoteDates.historical(today, LocalDate.MIN));
        check(PositionQuoteDates.historical(today, LocalDate.of(9999, 12, 31)));
        System.out.println("Position quote dates: " + checks + " checks passed");
    }
}
