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
        System.out.println(count + " radar headline search checks passed");
    }
}
