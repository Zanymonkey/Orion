package org.orion.radar;
final class ResearchPriceFormatCheck {
    static void check(boolean ok) { if (!ok) throw new AssertionError("Formatting check failed"); }
    public static void main(String[] args) {
        check(!PriceResearchAudit.price(100.00001).equals(PriceResearchAudit.price(100.00002)));
        for (double value : new double[]{100.00001, 100.00002, Math.nextUp(100.0), 0.000000123456789,
                1e15, -0.123456789012345, Double.MIN_VALUE, Double.MAX_VALUE, 0.0, -0.0, 100.0}) {
            String result = PriceResearchAudit.price(value);
            check(Double.parseDouble(result.replace(',', '.')) == value);
        }
        check(PriceResearchAudit.price(12.5).equals("12,5"));
        check(PriceResearchAudit.price(100.0).equals("100"));
        check(PriceResearchAudit.price(Double.NaN).equals("—"));
        check(PriceResearchAudit.price(Double.POSITIVE_INFINITY).equals("—"));
        check(PriceResearchAudit.price(Double.NEGATIVE_INFINITY).equals("—"));
        System.out.println("17 formatting checks passed");
    }
}
