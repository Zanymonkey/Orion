package org.orion.radar;
import java.time.Instant;
public class WidgetStatusCheck {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        Instant now = Instant.parse("2026-12-13T10:00:00Z");
        check(WidgetStatus.page(-1) == 4 && WidgetStatus.page(5) == 0);
        check(WidgetStatus.freshness("2026-12-13T07:00:00Z", now, 3).startsWith("Daté"));
        check(WidgetStatus.freshness("2026-12-13T06:59:59Z", now, 3).startsWith("Périmé"));
        check(WidgetStatus.freshness("2026-12-13T10:10:00Z", now, 3).contains("invalide"));
        check(WidgetStatus.freshness("bad", now, 3).equals("Date inconnue"));
        check(WidgetStatus.clean("a\nb", 3).equals("a b"));
        check(WidgetStatus.clean("abcdef", 3).equals("abc…"));
        check(WidgetStatus.clean("a😀b", 2).equals("a…"));
        System.out.println("8 WidgetStatus checks passed");
    }
}
