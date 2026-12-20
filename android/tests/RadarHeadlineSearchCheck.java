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
        System.out.println(count + " radar headline search checks passed");
    }
}
