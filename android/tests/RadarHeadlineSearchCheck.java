package org.orion.radar;

public final class RadarHeadlineSearchCheck {
    private static int count;
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Radar search case " + (count + 1));
        count++;
    }
    public static void main(String[] args) {
        String title = "Marché européen : taux inchangés";
        String source = "Banque centrale";
        check(!new RadarHeadlineSearch("").active());
        check(new RadarHeadlineSearch(" \t\u00a0").matches(title, source));
        check(new RadarHeadlineSearch("MARCHE").matches(title, source));
        check(new RadarHeadlineSearch("centrale europeen").matches(title, source));
        check(new RadarHeadlineSearch("taux\u00a0BANQUE").matches(title, source));
        check(!new RadarHeadlineSearch("taux baisse").matches(title, source));
        check(!new RadarHeadlineSearch("source inconnue").matches(title, source));
        check(new RadarHeadlineSearch("台積").matches("台積電公告", "Fixture"));
        check(new RadarHeadlineSearch("e\u0301uropeen").matches(title, source));
        check(!new RadarHeadlineSearch("x".repeat(120)).matches(title, source));
        try { new RadarHeadlineSearch("x".repeat(121)); throw new AssertionError("oversized"); }
        catch (IllegalArgumentException expected) { count++; }
        java.util.List<String> titles = new java.util.ArrayList<>();
        for (int i = 0; i < 500; i++) titles.add("Synthetic radar title " + i);
        var all = new RadarHeadlineSearch("").select(titles, s -> s, s -> "Fixture");
        check(all.total() == 500 && all.visible().size() == 50);
        check(all.visible().get(0).endsWith(" 0") && all.visible().get(49).endsWith(" 49"));
        var late = new RadarHeadlineSearch("fixture title 499").select(titles, s -> s, s -> "Fixture");
        check(late.total() == 1 && late.visible().get(0).endsWith(" 499"));
        var many = new RadarHeadlineSearch("fixture").select(titles, s -> s, s -> "Fixture");
        check(many.total() == 500 && many.visible().size() == 50);
        var none = new RadarHeadlineSearch("not found").select(titles, s -> s, s -> "Fixture");
        check(none.total() == 0 && none.visible().isEmpty());
        try { all.visible().clear(); throw new AssertionError("mutable"); }
        catch (UnsupportedOperationException expected) { count++; }
        var filter = new RadarHeadlineSearch("fixture");
        var next = filter.select(titles, s -> s, s -> "Fixture", 1);
        check(next.total() == 500 && next.page() == 1 && next.visible().size() == 50);
        check(next.visible().get(0).endsWith(" 50") && next.visible().get(49).endsWith(" 99"));
        var last = filter.select(titles.subList(0, 329), s -> s, s -> "Fixture", Integer.MAX_VALUE);
        check(last.page() == 6 && last.visible().size() == 29 && last.visible().get(28).endsWith(" 328"));
        check(filter.select(titles, s -> s, s -> "Fixture", -1).page() == 0);
        var narrowed = new RadarHeadlineSearch("title 499").select(titles, s -> s, s -> "Fixture", 9);
        check(narrowed.page() == 0 && narrowed.total() == 1 && narrowed.visible().get(0).endsWith(" 499"));
        var empty = filter.select(java.util.Collections.<String>emptyList(), s -> s, s -> "Fixture", 9);
        check(empty.page() == 0 && empty.total() == 0 && empty.visible().isEmpty());
        var seen = new java.util.ArrayList<String>();
        for (int i = 0; i < 10; i++) seen.addAll(filter.select(titles, s -> s, s -> "Fixture", i).visible());
        check(seen.equals(titles));
        System.out.println(count + " radar headline search checks passed");
    }
}
