package org.orion.radar;

import java.time.LocalDate;

/** A bounded, descriptive copy of the primary extract; never an association source. */
final class TwseQuoteCache {
    private TwseQuoteCache() {}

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
        return entry == null || today == null || entry.quote().session().isAfter(today) ? null : entry;
    }

    static boolean canReplace(Object retained, Entry incoming, LocalDate today) {
        if (incoming == null || today == null) return false;
        String symbol = incoming.quote().code();
        Entry candidate = visible(incoming.encode(), symbol, today);
        if (candidate == null) return false;
        Entry previous = decode(retained, symbol);
        return previous == null || !candidate.quote().session().isBefore(previous.quote().session());
    }
}
