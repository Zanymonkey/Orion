package org.orion.radar;

import java.util.Map;

/** Typed reads only; corrupt settings never grant consent or expose extra pages. */
final class WidgetSettings {
    private WidgetSettings() {}
    static final String TWSE_PAGE_OPT_IN = "twse_page_opt_in";
    static int enabled(Map<String, ?> values, String key) {
        if (!values.containsKey(key)) return WidgetStatus.DEFAULT_PAGES;
        Object value = values.get(key);
        if (!(value instanceof Integer n) || n <= 0 || (n & ~WidgetStatus.ALL_PAGES) != 0) return 1;
        if (!consent(values, TWSE_PAGE_OPT_IN)) n &= WidgetStatus.DEFAULT_PAGES;
        return n == 0 ? 1 : n;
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
