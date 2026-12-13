package org.orion.radar;

import java.time.Duration;
import java.time.Instant;

final class WidgetStatus {
    private WidgetStatus() {}
    static final int PAGE_COUNT = 5;
    static int page(int value) { return Math.floorMod(value, PAGE_COUNT); }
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
