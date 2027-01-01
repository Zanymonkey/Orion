package org.orion.radar;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

/** Private, in-memory catalog; identifiers are never treated as verified quotations. */
final class LocalAssetIndex {
    static final int MAX_ENTRIES = 20_000;
    static final int MAX_RESULTS = 30;

    record Entry(String name, String ticker, String market, String isin, String cik,
                 String industryCode, java.time.LocalDate reportDate) {
        Entry(String name, String ticker, String market, String isin, String cik) {
            this(name, ticker, market, isin, cik, "", null);
        }
        Entry {
            name = clean(name, 300);
            ticker = clean(ticker, 64);
            market = clean(market, 100);
            isin = isin == null || isin.isEmpty() ? "" : clean(isin, 12);
            if (!isin.isEmpty() && !isin.matches("[A-Z]{2}[A-Z0-9]{9}[0-9]"))
                throw new IllegalArgumentException("ISIN invalide");
            cik = cik == null || cik.isEmpty() ? "" : clean(cik, 10);
            if (!cik.isEmpty() && !cik.matches("[0-9]{1,10}"))
                throw new IllegalArgumentException("CIK invalide");
            if (industryCode == null || (!industryCode.isEmpty() && !industryCode.matches("[0-9]{2}"))
                    || (reportDate == null && !industryCode.isEmpty()))
                throw new IllegalArgumentException("Classification invalide");
        }
    }

    record Results(List<Entry> entries, int total, int page) {
        Results(List<Entry> entries, int total) { this(entries, total, 0); }
        int pages() { return Math.max(1, (total + MAX_RESULTS - 1) / MAX_RESULTS); }
    }
    private record Indexed(Entry entry, String name, String ticker, String market, String isin, String qualified) {}
    private record Ranked(Indexed indexed, int rank) {}
    private final List<Indexed> entries;
    private final Map<String, Entry> uniqueKeys = new HashMap<>();

    LocalAssetIndex(List<Entry> rows) {
        if (rows.isEmpty() || rows.size() > MAX_ENTRIES) throw new IllegalArgumentException("Taille du registre");
        Set<Entry> unique = new LinkedHashSet<>(rows);
        entries = new ArrayList<>(unique.size());
        Set<String> ambiguous = new HashSet<>();
        for (Entry entry : unique) {
            String qualified = normalize(HistorySelection.key(entry.market(), entry.ticker()));
            entries.add(new Indexed(entry, normalize(entry.name()), normalize(entry.ticker()),
                    normalize(entry.market()), normalize(entry.isin()), qualified));
            if (!qualified.isEmpty() && !ambiguous.contains(qualified)
                    && uniqueKeys.putIfAbsent(qualified, entry) != null) {
                uniqueKeys.remove(qualified);
                ambiguous.add(qualified);
            }
        }
    }

    // A symbol-only history cannot distinguish two distinct registry rows sharing a key.
    String analysisKey(Entry entry) {
        if (entry == null) return "";
        String key = HistorySelection.key(entry.market(), entry.ticker());
        return entry.equals(uniqueKeys.get(normalize(key))) ? key : "";
    }

    // Literal qualified key only; normalized matches are not identity evidence.
    Entry exactEntry(String key) {
        if (key == null || key.isEmpty()) return null;
        Entry entry = uniqueKeys.get(normalize(key));
        return entry != null && key.equals(analysisKey(entry)) ? entry : null;
    }

    int size() { return entries.size(); }

    Results search(String query) { return search(query, 0); }

    Results search(String query, int requestedPage) {
        if (query == null || query.length() > 100) throw new IllegalArgumentException("Recherche invalide");
        String key = normalize(query);
        if (key.isEmpty()) return new Results(Collections.emptyList(), 0);
        // Optional exact market qualifier, e.g. "EF @XPAR". Never infer a market.
        int separator = key.indexOf(" @");
        String market = separator < 0 ? "" : key.substring(separator + 2).trim();
        if (separator >= 0) {
            key = key.substring(0, separator).trim();
            if (key.isEmpty() || market.isEmpty()) return new Results(Collections.emptyList(), 0);
        }
        // Explicit issuer lookup, distinct from a numeric ticker or market:ticker.
        boolean issuerLookup = key.startsWith("cik=");
        long issuer = issuerLookup ? issuerNumber(key.substring(4)) : 0;
        if (issuerLookup && issuer == 0) return new Results(Collections.emptyList(), 0);
        String[] terms = key.split("\\s+");
        List<Ranked> found = new ArrayList<>();
        for (Indexed row : entries) {
            if (!market.isEmpty() && !row.market().equals(market)) continue;
            int rank = issuerLookup ? (issuerNumber(row.entry().cik()) == issuer ? 0 : -1)
                    : rank(row, key, terms);
            if (rank >= 0) found.add(new Ranked(row, rank));
        }
        found.sort(Comparator.comparingInt(Ranked::rank)
                .thenComparing(r -> r.indexed().name()).thenComparing(r -> r.indexed().market())
                .thenComparing(r -> r.indexed().ticker())
                .thenComparing(r -> r.indexed().entry().name())
                .thenComparing(r -> r.indexed().entry().market())
                .thenComparing(r -> r.indexed().entry().ticker())
                .thenComparing(r -> r.indexed().entry().isin())
                .thenComparing(r -> r.indexed().entry().cik())
                .thenComparing(r -> r.indexed().entry().industryCode())
                .thenComparing(r -> r.indexed().entry().reportDate(), Comparator.nullsFirst(Comparator.naturalOrder())));
        List<Entry> result = new ArrayList<>();
        int lastPage = Math.max(0, (found.size() - 1) / MAX_RESULTS);
        int page = Math.max(0, Math.min(requestedPage, lastPage));
        int start = page * MAX_RESULTS;
        for (int i = start; i < Math.min(found.size(), start + MAX_RESULTS); i++)
            result.add(found.get(i).indexed().entry());
        return new Results(Collections.unmodifiableList(result), found.size(), page);
    }

    private static long issuerNumber(String value) {
        return value.matches("[0-9]{1,10}") ? Long.parseLong(value) : 0;
    }

    private static int rank(Indexed row, String key, String[] terms) {
        if (row.qualified().equals(key) || row.ticker().equals(key) || row.isin().equals(key)) return 0;
        if (row.name().equals(key)) return 1;
        if (row.name().startsWith(key) || row.ticker().startsWith(key)) return 2;
        if (row.name().contains(key)) return 3;
        // Preserve existing exact/prefix/substring precedence. A reordered name
        // is useful, but cannot outrank the original contiguous matches.
        if (terms.length > 1) {
            boolean nameOnly = true;
            for (String term : terms) {
                if (row.name().contains(term)) continue;
                if (!term.equals(row.ticker()) && !term.equals(row.isin())
                        && !term.equals(row.qualified())) return mixedQualifiedRank(row, key);
                nameOnly = false;
            }
            // Mixed name and exact identifiers are a lower-priority fallback.
            return nameOnly ? 4 : 5;
        }
        return -1;
    }

    // A literal declared market may contain spaces (e.g. NYSE American).
    // Match its full key at whitespace boundaries; never accept a partial key
    // or collapse distinct market labels. Remaining terms must still match.
    private static int mixedQualifiedRank(Indexed row, String key) {
        String qualified = row.qualified();
        if (qualified.indexOf(' ') < 0) return -1;
        for (int start = key.indexOf(qualified); start >= 0; start = key.indexOf(qualified, start + 1)) {
            int end = start + qualified.length();
            if ((start > 0 && !Character.isWhitespace(key.charAt(start - 1)))
                    || (end < key.length() && !Character.isWhitespace(key.charAt(end)))) continue;
            String remainder = (key.substring(0, start) + " " + key.substring(end)).trim();
            if (remainder.isEmpty()) continue;
            boolean matches = true;
            for (String term : remainder.split("\\s+")) {
                if (!row.name().contains(term) && !term.equals(row.ticker()) && !term.equals(row.isin())) {
                    matches = false;
                    break;
                }
            }
            if (matches) return 5;
        }
        return -1;
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFKD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT).trim();
    }

    static String clean(String value, int max) {
        if (value == null || value.length() > max || value.trim().isEmpty()
                || value.codePoints().anyMatch(c -> Character.isISOControl(c) || Character.getType(c) == Character.FORMAT))
            throw new IllegalArgumentException("Champ du registre invalide");
        return value.trim();
    }
}
