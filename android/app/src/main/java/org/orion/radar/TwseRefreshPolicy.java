package org.orion.radar;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Only an explicitly associated, compatible position may receive a new daily close. */
final class TwseRefreshPolicy {
    private TwseRefreshPolicy() {}

    enum ThresholdDecision { NOT_ELIGIBLE, CONFIRM_BASIS, COVERAGE_UNKNOWN, REVIEW_CORPORATE_ACTION, SESSION_NOT_COMPARED, COMPARISON_UNKNOWN, COMPARABLE }

    // Only an upstream adapter that verifies the entire interval may construct this.
    record VerifiedActions(LocalDate from, LocalDate through, List<LocalDate> events) {
        VerifiedActions {
            if (from == null || through == null || through.isBefore(from) || events == null)
                throw new IllegalArgumentException("Invalid corporate-action coverage");
            for (LocalDate day : events)
                if (day == null || day.isBefore(from) || day.isAfter(through))
                    throw new IllegalArgumentException("Corporate action outside coverage");
            events = Collections.unmodifiableList(new ArrayList<>(events));
        }
    }

    static ThresholdDecision thresholdDecision(String symbol, String currency, boolean primary,
            LocalDate previous, LocalDate next, LocalDate today, LocalDate confirmedBasis, VerifiedActions coverage) {
        if (!eligible(symbol, currency, primary) || !newer(previous, next, today))
            return ThresholdDecision.NOT_ELIGIBLE;
        if (confirmedBasis == null || confirmedBasis.isAfter(previous))
            return ThresholdDecision.CONFIRM_BASIS;
        LocalDate firstUnchecked = confirmedBasis.plusDays(1);
        if (coverage == null || coverage.from().isAfter(firstUnchecked) || coverage.through().isBefore(next))
            return ThresholdDecision.COVERAGE_UNKNOWN;
        for (LocalDate day : coverage.events())
            if (day.isAfter(confirmedBasis) && !day.isAfter(next)) return ThresholdDecision.REVIEW_CORPORATE_ACTION;
        return ThresholdDecision.COMPARABLE;
    }

    static boolean eligible(String symbol, String currency, boolean officialBasis) {
        return officialBasis && "XTAI:2330".equals(symbol) && "TWD".equals(currency);
    }

    static boolean newer(LocalDate previous, LocalDate next, LocalDate today) {
        return previous != null && next != null && today != null && next.isAfter(previous)
                && !next.isAfter(today) && !next.isBefore(today.minusDays(4));
    }
}
