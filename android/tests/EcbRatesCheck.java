package org.orion.radar;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
public class EcbRatesCheck {
    private static final LocalDate TODAY = LocalDate.parse("2026-12-13");
    private static final String XML = "<Envelope xmlns='http://www.ecb.int/vocabulary/2002-08-01/eurofxref'><Cube><Cube time='2026-12-11'>"
        + "<Cube currency='USD' rate='1.2345'/><Cube currency='GBP' rate='0.8'/>"
        + "<Cube currency='CHF' rate='0.9'/><Cube currency='JPY' rate='150.0'/></Cube></Cube></Envelope>";
    private static EcbRates parse(String xml) throws Exception {
        return EcbRates.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), TODAY);
    }
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    private static void reject(String xml) throws Exception {
        try { parse(xml); } catch (Exception expected) { return; }
        throw new AssertionError("Invalid XML accepted");
    }
    public static void main(String[] args) throws Exception {
        EcbRates r = parse(XML);
        check(r.date.equals(TODAY.minusDays(2)));
        check(r.summary().equals("1 EUR = 1.2345 USD · 0.8 GBP · 0.9 CHF · 150.0 JPY"));
        check(!EcbRates.stale(r.date, TODAY));
        check(EcbRates.stale(TODAY.minusDays(5), TODAY));
        reject(XML.replace("2026-12-11", "2026-12-14"));
        reject(XML.replace("1.2345", "0"));
        reject(XML.replace("1.2345", "NaN"));
        reject(XML.replace("GBP", "USD"));
        reject(XML.replace("JPY", "CAD"));
        reject("<!DOCTYPE Envelope [<!ENTITY x SYSTEM 'file:///etc/passwd'>]>" + XML);
        reject(XML + " ".repeat(262145));
        reject(XML.replace("2026-12-11", "not-a-date"));
        reject(XML.replace("http://www.ecb.int/vocabulary/2002-08-01/eurofxref", "https://example.invalid"));
        reject(XML.replace("2026-12-11", "0000-01-01"));
        reject(XML.replace("2026-12-11", "-0001-01-01"));
        reject(XML.replace("2026-12-11", "2026-02-29"));
        check(parse(XML.replace("2026-12-11", "2024-02-29")).date.equals(LocalDate.of(2024, 2, 29)));
        check(EcbRates.acceptsFixing(r.date, null, TODAY));
        check(EcbRates.acceptsFixing(r.date, "", TODAY));
        check(EcbRates.acceptsFixing(r.date, "2026-12-11", TODAY));
        check(EcbRates.acceptsFixing(r.date, "2026-12-10", TODAY));
        check(!EcbRates.acceptsFixing(r.date, "2026-12-12", TODAY));
        check(!EcbRates.acceptsFixing(r.date, "2026-12-14", TODAY));
        check(EcbRates.acceptsFixing(r.date, "broken", TODAY));
        check(EcbRates.acceptsFixing(r.date, 42, TODAY));
        check(EcbRates.acceptsFixing(r.date, "0000-01-01", TODAY));
        check(EcbRates.acceptsFixing(TODAY.minusDays(4), "broken", TODAY));
        check(!EcbRates.acceptsFixing(TODAY.minusDays(5), "broken", TODAY));
        check(!EcbRates.acceptsFixing(TODAY.minusDays(5), 42, TODAY));
        check(!EcbRates.acceptsFixing(TODAY.plusDays(1), null, TODAY));
        check(!EcbRates.acceptsFixing(LocalDate.of(0, 1, 1), null, TODAY));
        String good = r.summary();
        check(EcbRates.validCachedSummary(good));
        check(EcbRates.validCachedSummary(good.replace("1.2345", "0.0000000001")));
        check(EcbRates.validCachedSummary(parse(XML.replace("1.2345", "0000000001.2345")).summary()));
        check(!EcbRates.validCachedSummary(null));
        check(!EcbRates.validCachedSummary(42));
        for (String invalid : new String[] {"", "Fixture FX", good.replace("1.2345", "0"),
                good.replace("0.8", "-0.8"), good.replace("0.9", "NaN"), good.replace("JPY", "EUR"),
                good + "\n", good.replace("150.0", "1e2"), good.replace("150.0", "12345678901"),
                good.replace("150.0", "0.00000000001"), "x".repeat(161)})
            check(!EcbRates.validCachedSummary(invalid));
        for (LocalDate invalidClock : new LocalDate[] {null, LocalDate.of(0, 12, 31), LocalDate.of(10000, 1, 1)}) {
            check(!EcbRates.acceptsFixing(r.date, null, invalidClock));
            check(EcbRates.stale(r.date, invalidClock));
            check(EcbRates.cachedText(r.date.toString(), good, invalidClock).equals(EcbRates.SOURCE + "\nDate invalide"));
            boolean refused = false;
            try { EcbRates.parse(new ByteArrayInputStream(XML.getBytes(StandardCharsets.UTF_8)), invalidClock); }
            catch (IllegalArgumentException expected) { refused = true; }
            check(refused);
        }
        check(EcbRates.stale(TODAY.plusDays(1), TODAY));
        check(!EcbRates.stale(TODAY.minusDays(4), TODAY));
        check(EcbRates.cachedText("2026-12-09", good, TODAY).endsWith("\nFixing du 2026-12-09"));
        check(EcbRates.cachedText("2026-12-08", good, TODAY).endsWith("\nPérimé · 2026-12-08"));
        check(EcbRates.cachedText("2026-12-14", good, TODAY).equals(EcbRates.SOURCE + "\nDate invalide"));
        check(EcbRates.cachedText(42, good, TODAY).equals(EcbRates.SOURCE + "\nDate inconnue"));
        check(EcbRates.cachedText("2026-12-11", null, TODAY).equals(EcbRates.SOURCE + "\nFixing local incomplet ou illisible · 2026-12-11"));
        check(EcbRates.cachedText(r.date.toString(), good, TODAY).equals(EcbRates.SOURCE + "\n" + good + "\nFixing du 2026-12-11"));
        System.out.println("66 ECB reference rate checks passed (synthetic XML and cache)");
    }
}
