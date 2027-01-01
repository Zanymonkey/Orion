package org.orion.radar;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A bounded, descriptive copy of the primary extract; never an association source. */
final class TwseQuoteCache {
    private TwseQuoteCache() {}

    // Conflicting automatic primary observation: never a manual quote or analysis input.
    static final String POSITION_REVIEW_COPY = "review:2330";

    record Entry(TwseDailyQuote quote, String hash) {
        String encode() {
            return String.join("|", "1", quote.code(), quote.session().toString(),
                    quote.open().toPlainString(), quote.high().toPlainString(),
                    quote.low().toPlainString(), quote.close().toPlainString(),
                    quote.comparison().name(), hash);
        }

        String display(LocalDate today) {
            return "Copie locale du jeu TWSE 11549 (lecture seule, non actualisée).\n"
                    + quote.display(today, hash)
                    + "\nRelire le flux officiel avant toute association.";
        }
    }

    static Entry decode(Object raw, String symbol) {
        if (!TwseDailyQuote.hasVerifiedTwd(symbol) || !(raw instanceof String value)
                || value.length() > 256) return null;
        try {
            String[] fields = value.split("\\|", -1);
            if (fields.length != 9 || !"1".equals(fields[0]) || !symbol.equals(fields[1])
                    || !fields[8].matches("[0-9a-f]{64}")) return null;
            LocalDate date = LocalDate.parse(fields[2]);
            if (date.isBefore(TwseDailyQuote.FIRST_LICENSED_SESSION) || date.getYear() > 2910) return null;
            var open = TwseDailyQuote.price(fields[3]);
            var high = TwseDailyQuote.price(fields[4]);
            var low = TwseDailyQuote.price(fields[5]);
            var close = TwseDailyQuote.price(fields[6]);
            if (low.compareTo(open.min(close)) > 0 || open.max(close).compareTo(high) > 0) return null;
            var comparison = TwseDailyQuote.ComparisonHint.valueOf(fields[7]);
            return new Entry(new TwseDailyQuote(symbol, date, open, high, low, close, comparison), fields[8]);
        } catch (RuntimeException invalid) { return null; }
    }

    static Entry visible(Object raw, String symbol, LocalDate today) {
        Entry entry = decode(raw, symbol);
        return entry == null || !TwseDailyQuote.civil(today) || entry.quote().session().isAfter(today) ? null : entry;
    }

    // A rolling, descriptive history of successful primary readings only.
    static final int MAX_HISTORY = 250;

    static List<Entry> history(Object raw, String symbol, LocalDate today) {
        if (!TwseDailyQuote.hasVerifiedTwd(symbol) || !TwseDailyQuote.civil(today))
            throw new IllegalArgumentException("Invalid history selection");
        if (raw == null) return Collections.emptyList();
        if (!(raw instanceof String value) || value.isEmpty()
                || value.length() > MAX_HISTORY * 257)
            throw new IllegalArgumentException("Invalid stored history");
        String[] rows = value.split("\n", -1);
        if (rows.length > MAX_HISTORY) throw new IllegalArgumentException("Oversized history");
        List<Entry> entries = new ArrayList<>(rows.length);
        for (String row : rows) {
            Entry item = visible(row, symbol, today);
            if (item == null || (!entries.isEmpty() && !item.quote().session()
                    .isAfter(entries.get(entries.size() - 1).quote().session())))
                throw new IllegalArgumentException("Invalid or unordered history");
            entries.add(item);
        }
        return Collections.unmodifiableList(entries);
    }

    // The local history may be incomplete, old or corrupt; never infer trading
    // sessions or freshness from the count. The analysis remains descriptive.
    // A newer primary observation can invalidate a stale threshold display.
    // The local archive alone can never supply a replacement price or confirm its basis.
    static String reviewSession(Object raw, LocalDate associated, java.math.BigDecimal close,
                                TwseDailyQuote.ComparisonHint comparison, LocalDate today) {
        try {
            var values = history(raw, "2330", today);
            if (values.isEmpty()) return null;
            var latest = values.get(values.size() - 1).quote();
            if (latest.session().isAfter(associated))
                return "Séance plus récente détectée dans le radar TWSE (" + latest.session()
                        + "). Actualise la clôture officielle avant de comparer tes seuils.";
            if (latest.session().equals(associated) && (latest.close().compareTo(close) != 0
                    || latest.comparison() != comparison))
                return "Divergence avec la copie TWSE de la même séance. Vérifie la source et la base de prix.";
            return null;
        } catch (RuntimeException invalid) {
            return "Archive TWSE illisible ou datée dans le futur. Vérifie la source et l’horloge.";
        }
    }

    // A voluntary primary read can update the single-copy cache even when
    // appending to history fails (e.g. a same-session correction). Both copies
    // must be checked before allowing a threshold display. Neither confirms a basis.
    static String reviewSession(Object rawHistory, Object rawCopy, LocalDate associated,
                                java.math.BigDecimal close, TwseDailyQuote.ComparisonHint comparison,
                                LocalDate today) {
        String historyReview = reviewSession(rawHistory, associated, close, comparison, today);
        if (historyReview != null || rawCopy == null) return historyReview;
        Entry copy = visible(rawCopy, "2330", today);
        if (copy == null)
            return "Copie TWSE illisible ou datée dans le futur. Vérifie la source et l’horloge.";
        return reviewSession(copy.encode(), associated, close, comparison, today);
    }

    static String reviewPositionSession(java.util.Map<String, ?> copies, LocalDate associated,
                                        java.math.BigDecimal close, TwseDailyQuote.ComparisonHint comparison,
                                        LocalDate today) {
        String review = reviewSession(copies.get("history:2330"), copies.get("2330"),
                associated, close, comparison, today);
        return review != null ? review : reviewSession(null, copies.get(POSITION_REVIEW_COPY),
                associated, close, comparison, today);
    }

    static boolean sameSessionConflict(Object raw, Entry incoming, LocalDate today) {
        try {
            var values = history(raw, incoming.quote().code(), today);
            if (values.isEmpty()) return false;
            var last = values.get(values.size() - 1).quote();
            var quote = incoming.quote();
            return last.session().equals(quote.session())
                    && (last.close().compareTo(quote.close()) != 0 || last.comparison() != quote.comparison());
        } catch (RuntimeException invalid) { return false; }
    }

    static final int MIN_HISTORY = 15;
    record HistoryStatus(boolean ready, String text) {}

    static HistoryStatus unavailableHistory() {
        return new HistoryStatus(false, "Historique local indisponible : données ou horloge incohérentes, ou stockage inaccessible.");
    }

    static HistoryStatus historyStatus(Object raw, String symbol, LocalDate today) {
        try {
            List<Entry> entries = history(raw, symbol, today);
            int count = entries.size();
            String description = "Historique local : " + count + " / " + MAX_HISTORY + " séances conservées.";
            if (count > 0) {
                LocalDate first = entries.get(0).quote().session();
                LocalDate last = entries.get(count - 1).quote().session();
                description += "\nDu " + first + " au " + last + " (dates de séance, Taïwan).";
                if (!TwseDailyQuote.recent(last, today))
                    description += "\nDernière séance ancienne (plus de " + TwseDailyQuote.MAX_AGE_DAYS + " jours calendaires).";
            }
            if (count < MIN_HISTORY)
                description += "\nEncore " + (MIN_HISTORY - count) + " séance(s) conservée(s) requise(s) pour analyser.";
            else
                description += "\nAnalyse descriptive disponible hors connexion.";
            return new HistoryStatus(count >= MIN_HISTORY, description);
        } catch (IllegalArgumentException invalid) {
            return unavailableHistory();
        }
    }

    static String widgetHistory(Object raw, String symbol, LocalDate today) {
        try {
            List<Entry> entries = history(raw, symbol, today);
            int count = entries.size();
            if (count == 0) return "0";
            LocalDate last = entries.get(count - 1).quote().session();
            return count + (TwseDailyQuote.recent(last, today) ? " · " : " · ancien · ") + last;
        } catch (IllegalArgumentException invalid) { return "indisponible"; }
    }

    static String appendHistory(Object raw, Entry incoming, LocalDate today) {
        if (incoming == null || visible(incoming.encode(), incoming.quote().code(), today) == null)
            throw new IllegalArgumentException("Invalid incoming history entry");
        List<Entry> entries = new ArrayList<>(history(raw, incoming.quote().code(), today));
        if (!entries.isEmpty()) {
            Entry last = entries.get(entries.size() - 1);
            if (incoming.quote().session().equals(last.quote().session())) {
                if (incoming.encode().equals(last.encode())) return (String) raw;
                throw new IllegalArgumentException("Conflicting history entry");
            }
            if (incoming.quote().session().isBefore(last.quote().session()))
                throw new IllegalArgumentException("Older history entry");
        }
        entries.add(incoming);
        if (entries.size() > MAX_HISTORY) entries.remove(0);
        StringBuilder encoded = new StringBuilder();
        for (Entry entry : entries) {
            if (encoded.length() > 0) encoded.append('\n');
            encoded.append(entry.encode());
        }
        return encoded.toString();
    }

    static boolean canReplace(Object retained, Entry incoming, LocalDate today) {
        if (incoming == null || !TwseDailyQuote.civil(today)) return false;
        String symbol = incoming.quote().code();
        Entry candidate = visible(incoming.encode(), symbol, today);
        if (candidate == null) return false;
        Entry previous = decode(retained, symbol);
        return previous == null || !candidate.quote().session().isBefore(previous.quote().session());
    }
}
