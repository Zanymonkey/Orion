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
        check(PriceResearchAudit.percent(.12345).equals("12,35 %"));
        check(PriceResearchAudit.percent(-.25).equals("-25,00 %"));
        check(PriceResearchAudit.percent(0).equals("0,00 %"));
        check(PriceResearchAudit.percent(-0.0).equals("0,00 %"));
        check(PriceResearchAudit.percent(Double.NaN).equals("—"));
        check(PriceResearchAudit.percent(Double.POSITIVE_INFINITY).equals("—"));
        check(PriceResearchAudit.percent(Double.NEGATIVE_INFINITY).equals("—"));
        for (double fraction : new double[]{Double.MAX_VALUE, -Double.MAX_VALUE, Double.MIN_VALUE,
                -Double.MIN_VALUE, 1e307, 1e12, .000001, -.000001}) {
            String result = PriceResearchAudit.percent(fraction);
            check(new java.math.BigDecimal(result.replace(',', '.').replace(" %", ""))
                    .compareTo(java.math.BigDecimal.valueOf(fraction).scaleByPowerOfTen(2)) == 0);
        }
        System.out.println("17 price and 15 percentage formatting checks passed");
    }
}
