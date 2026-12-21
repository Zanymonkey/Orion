package org.orion.radar;

import java.io.*;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.TreeMap;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

/** Daily informational rates: foreign currency units per EUR. */
final class EcbRates {
    static final String URL = "https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml";
    static final String SOURCE = "BCE · taux indicatifs, non négociables";
    private static final String NS = "http://www.ecb.int/vocabulary/2002-08-01/eurofxref";
    final LocalDate date;
    private final TreeMap<String, BigDecimal> rates;
    private EcbRates(LocalDate date, TreeMap<String, BigDecimal> rates) {
        this.date = date;
        this.rates = new TreeMap<>(rates);
    }
    static EcbRates parse(InputStream input, LocalDate today) throws Exception {
        if (!civil(today)) throw new IllegalArgumentException("Invalid reference date");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int n;
        while ((n = input.read(buffer)) != -1) {
            if (Thread.currentThread().isInterrupted() || out.size() + n > 262144)
                throw new IllegalArgumentException("Feed limit");
            out.write(buffer, 0, n);
        }
        String xml = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(out.toByteArray())).toString();
        if (xml.startsWith("\uFEFF")) xml = xml.substring(1);
        // Parse decoded characters; the declaration cannot change the encoding.
        if (xml.contains("<!DOCTYPE") || xml.contains("<!ENTITY"))
            throw new IllegalArgumentException("DTD prohibited");
        final TreeMap<String, BigDecimal> rates = new TreeMap<>();
        final LocalDate[] day = {null};
        SAXParserFactory factory = SAXParserFactory.newInstance();
        factory.setNamespaceAware(true);
        XMLReader reader = factory.newSAXParser().getXMLReader();
        reader.setEntityResolver((publicId, systemId) -> { throw new SAXException("External entity prohibited"); });
        reader.setContentHandler(new DefaultHandler() {
            int depth;
            int dayDepth = -1;
            @Override public void startElement(String uri, String local, String qname, Attributes attrs) throws SAXException {
                if (++depth > 16) throw new SAXException("Depth");
                if (!NS.equals(uri) || !"Cube".equals(local)) return;
                String time = attrs.getValue("time");
                String currency = attrs.getValue("currency");
                String rate = attrs.getValue("rate");
                if (time != null) {
                    if (day[0] != null || currency != null || rate != null) throw new SAXException("Unexpected date");
                    day[0] = parseDate(time);
                    if (day[0].isAfter(today)) throw new SAXException("Future date");
                    dayDepth = depth;
                } else if (currency != null || rate != null) {
                    if (dayDepth < 0 || depth != dayDepth + 1 || currency == null || rate == null
                            || !currency.matches("[A-Z]{3}") || "EUR".equals(currency)
                            || !rate.matches("[0-9]{1,10}(\\.[0-9]{1,10})?") || rates.size() >= 100)
                        throw new SAXException("Invalid rate");
                    BigDecimal value = new BigDecimal(rate);
                    if (value.signum() <= 0 || rates.put(currency, value) != null)
                        throw new SAXException("Duplicate or nonpositive rate");
                }
            }
            @Override public void endElement(String uri, String local, String qname) {
                if (depth == dayDepth) dayDepth = -1;
                depth--;
            }
        });
        reader.parse(new InputSource(new StringReader(xml)));
        if (day[0] == null || !rates.keySet().containsAll(java.util.Arrays.asList("USD", "GBP", "CHF", "JPY")))
            throw new IllegalArgumentException("Incomplete rates");
        return new EcbRates(day[0], rates);
    }
    static LocalDate parseDate(String value) {
        if (value == null || !value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))
            throw new IllegalArgumentException("Invalid fixing date");
        LocalDate date = LocalDate.parse(value);
        if (date.getYear() < 1) throw new IllegalArgumentException("Invalid fixing year");
        return date;
    }

    /** Keep a valid cache monotonic; repair a malformed date only with a recent fixing. */
    static boolean acceptsFixing(LocalDate candidate, Object cached, LocalDate today) {
        if (!historical(candidate, today)) return false;
        if (cached == null || "".equals(cached)) return true;
        if (!(cached instanceof String)) return !stale(candidate, today);
        final LocalDate previous;
        try {
            previous = parseDate((String) cached);
        } catch (IllegalArgumentException | java.time.DateTimeException e) {
            return !stale(candidate, today);
        }
        // A syntactically valid future cache may indicate a wrong device clock.
        return !candidate.isBefore(previous);
    }

    private static boolean civil(LocalDate date) {
        return date != null && date.getYear() >= 1 && date.getYear() <= 9999;
    }

    private static boolean historical(LocalDate date, LocalDate today) {
        return civil(date) && civil(today) && !date.isAfter(today);
    }

    static boolean stale(LocalDate date, LocalDate today) {
        return !historical(date, today) || date.isBefore(today.minusDays(4));
    }

    // The same date contract governs both acceptance and the offline widget.
    static String cachedText(Object dateValue, Object summary, LocalDate today) {
        final LocalDate date;
        try { date = parseDate((String) dateValue); }
        catch (RuntimeException invalid) { return SOURCE + "\nDate inconnue"; }
        if (!historical(date, today)) return SOURCE + "\nDate invalide";
        if (!validCachedSummary(summary))
            return SOURCE + "\nFixing local incomplet ou illisible · " + date;
        return SOURCE + "\n" + summary + "\n" + (stale(date, today) ? "Périmé · " : "Fixing du ") + date;
    }
    // The local summary is a display cache, not a price or an FX execution quote.
    private static final String CACHE_DECIMAL = "([0-9]{1,10}(?:\\.[0-9]{1,10})?)";
    private static final java.util.regex.Pattern CACHE_SUMMARY = java.util.regex.Pattern.compile(
            "1 EUR = " + CACHE_DECIMAL + " USD · " + CACHE_DECIMAL + " GBP · "
            + CACHE_DECIMAL + " CHF · " + CACHE_DECIMAL + " JPY");
    static boolean validCachedSummary(Object value) {
        if (!(value instanceof String text) || text.length() > 160) return false;
        var match = CACHE_SUMMARY.matcher(text);
        if (!match.matches()) return false;
        for (int i = 1; i <= 4; i++) if (new BigDecimal(match.group(i)).signum() <= 0) return false;
        return true;
    }
    String summary() {
        return "1 EUR = " + rates.get("USD").toPlainString() + " USD · "
            + rates.get("GBP").toPlainString() + " GBP · "
            + rates.get("CHF").toPlainString() + " CHF · "
            + rates.get("JPY").toPlainString() + " JPY";
    }
}
