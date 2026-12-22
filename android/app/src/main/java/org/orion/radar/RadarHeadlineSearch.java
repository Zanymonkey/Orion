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

    record Results<T>(int total, List<T> visible) {}

    <T> Results<T> select(List<T> ordered, Function<T, String> title, Function<T, String> source) {
        int total = 0;
        List<T> visible = new ArrayList<>();
        for (T row : ordered) {
            if (!matches(title.apply(row), source.apply(row))) continue;
            total++;
            if (visible.size() < MAX_VISIBLE) visible.add(row);
        }
        return new Results<>(total, Collections.unmodifiableList(visible));
    }

    boolean matches(String title, String source) {
        if (!active()) return true;
        String haystack = normalize(title + " " + source);
        for (String term : terms) if (!haystack.contains(term)) return false;
        return true;
    }
}
