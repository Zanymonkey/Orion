package org.orion.radar;

import java.time.Duration;
import java.time.Instant;

final class WidgetStatus {
    private WidgetStatus() {}
    static final int PAGE_COUNT = 6;
    static final int ALL_PAGES = (1 << PAGE_COUNT) - 1;
    static int page(int value) { return Math.floorMod(value, PAGE_COUNT); }
    static int mask(int value) {
        int valid = value & ALL_PAGES;
        return valid == 0 ? ALL_PAGES : valid;
    }
    static int selectedPage(int value, int enabled) {
        int allowed = mask(enabled);
        int start = page(value);
        for (int i = 0; i < PAGE_COUNT; i++) {
            int candidate = page(start + i);
            if ((allowed & (1 << candidate)) != 0) return candidate;
        }
        throw new AssertionError("Invalid page mask");
    }
    static int nextPage(int value, int enabled) {
        return selectedPage(selectedPage(value, enabled) + 1, enabled);
    }
    static String freshness(String iso, Instant now, long hours) {
        try {
            Instant time = Instant.parse(iso);
            if (time.isAfter(now.plusSeconds(300))) return "Horodatage futur invalide";
            return (Duration.between(time, now).compareTo(Duration.ofHours(hours)) > 0
                    ? "Périmé · " : "Daté du ") + time.toString();
        } catch (RuntimeException e) { return "Date inconnue"; }
    }
    static String clean(String value, int limit) {
        String s = value.replaceAll("[\\p{Cc}\\p{Cf}]", " ").trim();
        if (s.length() <= limit) return s;
        int end = limit;
        if (Character.isHighSurrogate(s.charAt(end - 1))) end--;
        return s.substring(0, end) + "…";
    }
}
