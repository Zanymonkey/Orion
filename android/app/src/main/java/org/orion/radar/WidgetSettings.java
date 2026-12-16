package org.orion.radar;

import java.util.Map;

/** Typed reads only; corrupt settings never grant consent or expose extra pages. */
final class WidgetSettings {
    private WidgetSettings() {}
    static int enabled(Map<String, ?> values, String key) {
        if (!values.containsKey(key)) return WidgetStatus.ALL_PAGES;
        Object value = values.get(key);
        return value instanceof Integer n && n > 0 && (n & ~WidgetStatus.ALL_PAGES) == 0 ? n : 1;
    }
    static int selected(Map<String, ?> values, String key) {
        Object value = values.get(key);
        return value instanceof Integer n ? n : 0;
    }
    static boolean consent(Map<String, ?> values, String key) {
        return Boolean.TRUE.equals(values.get(key));
    }
    static String snapshot(Map<String, ?> values, String key) {
        Object value = values.get(key);
        return value instanceof String s ? s : "";
    }
}
