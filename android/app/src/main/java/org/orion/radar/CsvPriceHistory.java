package org.orion.radar;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Strict daily, single-instrument CSV; prices and metadata never leave the device. */
final class CsvPriceHistory {
    private static final String HEADER = "date,open,high,low,close";
    private static final Pattern ISO_DATE = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");
    private static final Pattern DECIMAL = Pattern.compile("[0-9]+(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?");

    private CsvPriceHistory() {}

    static List<PriceResearch.Bar> parse(byte[] raw, LocalDate today) throws IOException {
        if (raw.length > 5_000_000) throw new IOException("CSV supérieur à 5 Mo.");
        String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(raw)).toString();
        if (text.startsWith("\ufeff")) text = text.substring(1);
        BufferedReader reader = new BufferedReader(new StringReader(text));
        String header = reader.readLine();
        if (header == null || header.length() > 512) throw new IOException("En-tête CSV invalide.");
        String delimiter = header.indexOf(';') >= 0 ? ";" : ",";
        String[] columns = fields(header, delimiter);
        String signature = String.join(",", columns).toLowerCase(Locale.ROOT);
        if (!HEADER.equals(signature) && !(HEADER + ",volume").equals(signature)) {
            throw new IOException("En-tête CSV invalide.");
        }

        List<PriceResearch.Bar> bars = new ArrayList<>();
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.length() > 512) throw new IOException("Ligne CSV trop longue.");
            if (line.trim().isEmpty()) continue;
            if (bars.size() == 20_000) throw new IOException("Plus de 20 000 séances.");
            String[] row = fields(line, delimiter);
            if (row.length != columns.length || !ISO_DATE.matcher(row[0]).matches()) {
                throw new IOException("Séance CSV invalide.");
            }
            LocalDate day;
            try {
                day = LocalDate.parse(row[0]);
            } catch (java.time.format.DateTimeParseException e) {
                throw new IOException("Date CSV invalide.");
            }
            if (day.getYear() < 1 || day.isAfter(today)) throw new IOException("Date CSV invalide.");
            bars.add(new PriceResearch.Bar(day, price(row[1]), price(row[2]), price(row[3]), price(row[4])));
        }
        if (bars.size() < 15) throw new IOException("Le CSV doit contenir au moins 15 séances.");
        bars.sort(Comparator.comparing(PriceResearch.Bar::date));
        try {
            PriceResearch.validate(bars);
        } catch (IllegalArgumentException e) {
            throw new IOException("Dates ou valeurs OHLC invalides.");
        }
        return Collections.unmodifiableList(bars);
    }

    private static String[] fields(String line, String delimiter) throws IOException {
        String[] cells = line.split(delimiter, -1);
        for (int i = 0; i < cells.length; i++) {
            String cell = cells[i].trim();
            if (cell.length() >= 2 && cell.startsWith("\"") && cell.endsWith("\"")) {
                cell = cell.substring(1, cell.length() - 1).trim();
            }
            if (cell.indexOf('"') >= 0) throw new IOException("Guillemets CSV invalides.");
            cells[i] = cell;
        }
        return cells;
    }

    private static double price(String text) throws IOException {
        if (text.length() > 40 || !DECIMAL.matcher(text).matches()) throw new IOException("Prix CSV invalide.");
        double value = Double.parseDouble(text);
        if (!Double.isFinite(value) || value <= 0) throw new IOException("Prix CSV invalide.");
        return value;
    }
}
