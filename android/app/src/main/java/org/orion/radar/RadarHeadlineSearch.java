package org.orion.radar;

import java.text.Normalizer;
import java.util.Locale;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Local, bounded text filter. Does not resolve issuers or make financial signals. */
final class RadarHeadlineSearch {
    static final int MAX_QUERY = 120;
    static final int MAX_VISIBLE = 50;
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern SPACES = Pattern.compile("[\\p{Z}\\s]+");
    private final String[] terms;

    RadarHeadlineSearch(String query) {
        if (query == null || query.length() > MAX_QUERY)
            throw new IllegalArgumentException("Invalid radar search length");
        String normalized = normalize(query);
        terms = normalized.isEmpty() ? new String[0] : normalized.split(" ");
    }

    private static String normalize(String text) {
        String decomposed = Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return SPACES.matcher(MARKS.matcher(decomposed).replaceAll("")).replaceAll(" ").trim();
    }

    boolean active() { return terms.length != 0; }

    record Results<T>(int total, List<T> visible, int page) {}

    <T> Results<T> select(List<T> ordered, Function<T, String> title, Function<T, String> source) {
        return select(ordered, title, source, 0);
    }

    <T> Results<T> select(List<T> ordered, Function<T, String> title, Function<T, String> source, int requestedPage) {
        List<T> matches = new ArrayList<>();
        for (T row : ordered) {
            if (matches(title.apply(row), source.apply(row))) matches.add(row);
        }
        int total = matches.size();
        int lastPage = total == 0 ? 0 : (total - 1) / MAX_VISIBLE;
        int page = Math.max(0, Math.min(lastPage, requestedPage));
        int start = page * MAX_VISIBLE;
        int end = start + Math.min(MAX_VISIBLE, total - start);
        return new Results<>(total, Collections.unmodifiableList(new ArrayList<>(matches.subList(start, end))), page);
    }

    boolean matches(String title, String source) {
        if (!active()) return true;
        String haystack = normalize(title + " " + source);
        for (String term : terms) if (!haystack.contains(term)) return false;
        return true;
    }
}
