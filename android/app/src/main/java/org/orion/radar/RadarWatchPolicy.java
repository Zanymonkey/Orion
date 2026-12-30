package org.orion.radar;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Device-local filter. A hit means a headline was published, never a price signal. */
final class RadarWatchPolicy {
    private RadarWatchPolicy() {}
    record Story(String id, Instant published, String title, String source) {}

    static List<String> hits(String query, Instant since, Instant checked, Instant now,
                             Map<String, Boolean> healthy, List<Story> stories, java.util.Set<String> seen) {
        List<String> matches = new ArrayList<>();
        if (query == null || query.length() > RadarHeadlineSearch.MAX_QUERY || since == null
                || checked == null || !checked.isAfter(since) || checked.isAfter(now)
                || checked.isBefore(now.minusSeconds(10800))) return matches;
        RadarHeadlineSearch search = new RadarHeadlineSearch(query);
        if (!search.active()) return matches;
        for (Story story : stories) {
            Instant at = story.published();
            if (at == null || !at.isAfter(since) || at.isAfter(checked) || at.isBefore(now.minusSeconds(10800))
                    || !Boolean.TRUE.equals(healthy.get(story.source())) || seen.contains(story.id())
                    || matches.contains(story.id())) continue;
            if (search.matches(story.title(), story.source())) matches.add(story.id());
        }
        return matches;
    }
}
