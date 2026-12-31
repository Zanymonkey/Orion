package org.orion.radar;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/** Direct official monetary-policy RSS; never a price feed or a trading signal. */
final class FedRss {
    static final String URL = "https://www.federalreserve.gov/feeds/press_monetary.xml";
    static final int LIMIT = 20;
    record Entry(String title, String url, Instant published) {}
    private FedRss() {}

    static Entry entry(String title, String url, Instant published, Instant now) {
        AlertSourceLink link = AlertSourceLink.parse(url);
        if (title == null || title.trim().isEmpty() || title.length() > 300
                || title.chars().anyMatch(Character::isISOControl)
                || link == null || !"www.federalreserve.gov".equals(link.host())
                || !url.matches("https://www\\.federalreserve\\.gov/newsevents/pressreleases/monetary[a-zA-Z0-9_-]+\\.htm")
                || published == null || published.isAfter(now) || published.isBefore(Instant.EPOCH))
            throw new IllegalArgumentException("Invalid Fed item");
        return new Entry(title.trim(), url, published);
    }

    static List<Entry> normalize(List<Entry> rows) {
        if (rows.isEmpty() || rows.size() > 100) throw new IllegalArgumentException("Feed item count");
        var unique = new LinkedHashMap<String, Entry>();
        for (Entry row : rows) {
            Entry old = unique.putIfAbsent(row.url(), row);
            if (old != null && !old.equals(row)) throw new IllegalArgumentException("Conflicting link");
        }
        var sorted = new ArrayList<>(unique.values());
        sorted.sort(Comparator.comparing(Entry::published).reversed().thenComparing(Entry::url));
        return java.util.Collections.unmodifiableList(new ArrayList<>(sorted.subList(0, Math.min(LIMIT, sorted.size()))));
    }

    static List<Entry> parse(InputStream input, Instant now) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int n;
        while ((n = input.read(buffer)) != -1) {
            if (Thread.currentThread().isInterrupted() || n == 0 || bytes.size() + n > 524288)
                throw new IllegalArgumentException("Feed limit");
            bytes.write(buffer, 0, n);
        }
        String xml = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
        if (xml.startsWith("\uFEFF")) xml = xml.substring(1);
        if (xml.contains("<!DOCTYPE") || xml.contains("<!ENTITY"))
            throw new IllegalArgumentException("DTD prohibited");
        var rows = new ArrayList<Entry>();
        var factory = SAXParserFactory.newInstance();
        factory.setNamespaceAware(true);
        var reader = factory.newSAXParser().getXMLReader();
        reader.setEntityResolver((publicId, systemId) -> { throw new SAXException("External entity prohibited"); });
        reader.setContentHandler(new DefaultHandler() {
            int depth, channels;
            boolean channel, item;
            String field, title, url, date;
            StringBuilder value;
            @Override public void startElement(String uri, String local, String qname, Attributes attrs) throws SAXException {
                if (++depth > 16) throw new SAXException("Depth");
                if (field != null) throw new SAXException("Nested field");
                if (depth == 1 && (!uri.isEmpty() || !"rss".equals(local))) throw new SAXException("Not RSS");
                if (depth == 2 && uri.isEmpty() && "channel".equals(local)) {
                    if (++channels != 1) throw new SAXException("Channels");
                    channel = true;
                }
                if (depth == 3 && uri.isEmpty() && "item".equals(local)) {
                    if (!channel) throw new SAXException("Item outside channel");
                    if (rows.size() >= 100) throw new SAXException("Items");
                    item = true; title = url = date = null;
                }
                if (item && depth == 4 && uri.isEmpty() &&
                        ("title".equals(local) || "link".equals(local) || "pubDate".equals(local))) {
                    field = local; value = new StringBuilder();
                }
            }
            @Override public void characters(char[] ch, int start, int length) throws SAXException {
                if (field == null) return;
                if (value.length() + length > 2048) throw new SAXException("Field limit");
                value.append(ch, start, length);
            }
            @Override public void endElement(String uri, String local, String qname) throws SAXException {
                if (field != null && depth == 4) {
                    String text = value.toString().trim();
                    switch (field) {
                        case "title": if (title != null) throw new SAXException("Duplicate title"); title = text; break;
                        case "link": if (url != null) throw new SAXException("Duplicate link"); url = text; break;
                        case "pubDate": if (date != null) throw new SAXException("Duplicate date"); date = text; break;
                        default: throw new SAXException("Field");
                    }
                    field = null; value = null;
                }
                if (item && depth == 3) {
                    try {
                        rows.add(entry(title, url, ZonedDateTime.parse(date, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant(), now));
                    } catch (RuntimeException invalid) { throw new SAXException("Invalid item"); }
                    item = false;
                }
                if (depth == 2 && uri.isEmpty() && "channel".equals(local)) channel = false;
                depth--;
            }
            @Override public void endDocument() throws SAXException {
                if (depth != 0 || channels != 1 || channel || item || field != null)
                    throw new SAXException("Incomplete RSS channel");
            }
        });
        reader.parse(new InputSource(new StringReader(xml)));
        return normalize(rows);
    }
}
