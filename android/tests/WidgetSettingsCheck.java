package org.orion.radar;

import java.util.Map;

final class WidgetSettingsCheck {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        check(WidgetSettings.enabled(Map.of(), "mask") == WidgetStatus.DEFAULT_PAGES);
        for (int mask = 1; mask <= WidgetStatus.ALL_PAGES; mask++) {
            check(WidgetSettings.enabled(Map.of("mask", mask, WidgetSettings.TWSE_PAGE_OPT_IN, true), "mask") == mask);
            int legacy = mask & WidgetStatus.DEFAULT_PAGES;
            check(WidgetSettings.enabled(Map.of("mask", mask), "mask") == (legacy == 0 ? 1 : legacy));
        }
        check(WidgetSettings.enabled(Map.of("mask", 65, WidgetSettings.TWSE_PAGE_OPT_IN, "true"), "mask") == 1);
        for (Object bad : new Object[] {0, -1, 128, 129, "63", true, 63L})
            check(WidgetSettings.enabled(Map.of("mask", bad), "mask") == 1);
        check(WidgetSettings.selected(Map.of(), "page") == 0);
        check(WidgetSettings.selected(Map.of("page", "5"), "page") == 0);
        check(WidgetSettings.selected(Map.of("page", 5), "page") == 5);
        check(!WidgetSettings.consent(Map.of(), "consent"));
        check(!WidgetSettings.consent(Map.of("consent", "true"), "consent"));
        check(!WidgetSettings.consent(Map.of("consent", 1), "consent"));
        check(!WidgetSettings.consent(Map.of("consent", false), "consent"));
        check(WidgetSettings.consent(Map.of("consent", true), "consent"));
        check(WidgetSettings.snapshot(Map.of(), "snapshot").isEmpty());
        check(WidgetSettings.snapshot(Map.of("snapshot", 42), "snapshot").isEmpty());
        check(WidgetSettings.snapshot(Map.of("snapshot", "date|none"), "snapshot").equals("date|none"));
        System.out.println("Widget settings checks passed (all masks with and without consent)");
    }
}
