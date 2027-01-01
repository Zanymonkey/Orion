package org.orion.radar;

import java.io.IOException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Explicitly selected local company CSV. No network, prices, contact data or inferred instrument type. */
final class TwseCompanyRegistry {
    static final String SOURCE = "TWSE 18419 · CSV local, provenance déclarée · https://data.gov.tw/dataset/18419";
    private static final String[] REQUIRED = {"出表日期", "公司代號", "公司名稱", "產業別"};

    static LocalAssetRegistry read(String csv, LocalDate today) throws IOException {
        Cursor cursor = new Cursor(csv);
        List<String> header = cursor.next();
        if (header == null || new HashSet<>(header).size() != header.size())
            throw new IOException("En-tête sociétés invalide");
        int[] columns = new int[REQUIRED.length];
        for (int i = 0; i < columns.length; i++) {
            columns[i] = header.indexOf(REQUIRED[i]);
            if (columns[i] < 0) throw new IOException("Schéma sociétés inconnu");
        }
        var entries = new ArrayList<LocalAssetIndex.Entry>();
        var seen = new HashSet<String>();
        LocalDate report = null;
        for (List<String> row; (row = cursor.next()) != null;) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("Import interrompu");
            if (row.size() == 1 && row.get(0).isEmpty()) continue;
            if (row.size() != header.size() || entries.size() >= LocalAssetIndex.MAX_ENTRIES)
                throw new IOException("Ligne sociétés invalide");
            LocalDate day = reportDate(row.get(columns[0]));
            String code = row.get(columns[1]), name = row.get(columns[2]), industry = row.get(columns[3]);
            if (day.isBefore(LocalDate.of(2015, 7, 31)) || day.isAfter(today)
                    || (report != null && !report.equals(day))
                    || !code.matches("[0-9A-Z]{4,6}") || !seen.add(code)
                    || (!industry.isEmpty() && !industry.matches("[0-9]{2}")))
                throw new IOException("Identité, date ou secteur sociétés invalide");
            report = day;
            entries.add(new LocalAssetIndex.Entry(name, code, "XTAI", "", "", industry, day));
        }
        if (entries.isEmpty()) throw new IOException("Registre sociétés vide");
        return new LocalAssetRegistry(new LocalAssetIndex(entries), SOURCE, "");
    }

    private static LocalDate reportDate(String raw) throws IOException {
        try {
            if (raw.matches("[0-9]{7}")) return LocalDate.of(Integer.parseInt(raw.substring(0, 3)) + 1911,
                    Integer.parseInt(raw.substring(3, 5)), Integer.parseInt(raw.substring(5)));
            if (raw.matches("[0-9]{8}")) return LocalDate.of(Integer.parseInt(raw.substring(0, 4)),
                    Integer.parseInt(raw.substring(4, 6)), Integer.parseInt(raw.substring(6)));
        } catch (java.time.DateTimeException invalid) {
            throw new IOException("Date sociétés invalide");
        }
        throw new IOException("Date sociétés invalide");
    }

    // TWSE manual B.12.00 appendix C; codes 35–38 and the revised category 16 per TWSE notice 2023-05-30.
    // https://eshop.twse.com.tw/en/news/detail/0000000087e9b84901886ba022c40025
    // Unknown codes never acquire an inferred classification.
    static String sector(String code) {
        return switch (code) {
            case "01" -> "Ciment";
            case "02" -> "Agroalimentaire";
            case "03" -> "Plasturgie";
            case "04" -> "Textile";
            case "05" -> "Électrotechnique et machines";
            case "06" -> "Câbles et appareils électriques";
            case "08" -> "Verre et céramique";
            case "09" -> "Papier";
            case "10" -> "Sidérurgie";
            case "11" -> "Caoutchouc";
            case "12" -> "Automobile";
            case "14" -> "Construction";
            case "15" -> "Transport maritime et transport";
            case "16" -> "Tourisme et hôtellerie";
            case "17" -> "Finance et assurance";
            case "18" -> "Commerce et distribution";
            case "19" -> "Industries diversifiées";
            case "20" -> "Autres industries";
            case "21" -> "Chimie";
            case "22" -> "Biotechnologie et santé";
            case "23" -> "Pétrole, gaz et électricité";
            case "24" -> "Semi-conducteurs";
            case "25" -> "Informatique et périphériques";
            case "26" -> "Optoélectronique";
            case "27" -> "Télécommunications et Internet";
            case "28" -> "Composants électroniques";
            case "29" -> "Distribution électronique";
            case "30" -> "Services informatiques";
            case "31" -> "Autres industries électroniques";
            case "35" -> "Énergie verte et environnement";
            case "36" -> "Numérique et cloud";
            case "37" -> "Sport et loisirs";
            case "38" -> "Habitat et vie domestique";
            default -> "";
        };
    }

    static boolean fresh(LocalAssetIndex.Entry row, LocalDate today) {
        long age = ChronoUnit.DAYS.between(row.reportDate(), today);
        return age >= 0 && age <= 45;
    }

    static String describe(LocalAssetIndex.Entry row, LocalDate today) {
        String label = sector(row.industryCode());
        String sector = !fresh(row, today) ? "Secteur actuel non confirmé (date hors fenêtre)"
                : label.isEmpty() ? "Secteur inconnu" : "Secteur déclaré : " + label;
        return sector + (row.industryCode().isEmpty() ? "" : " · code " + row.industryCode())
                + "\nMarché : Taïwan · Type exact et domicile non vérifiés"
                + "\nCSV 18419 déclaré du " + row.reportDate();
    }

    // Strict RFC-style CSV cells. Input size is bounded by the existing local registry reader.
    private static final class Cursor {
        private final String raw;
        private int pos;
        Cursor(String raw) { this.raw = raw; }
        List<String> next() throws IOException {
            if (pos == raw.length()) return null;
            var cells = new ArrayList<String>();
            while (true) {
                if (cells.size() >= 128) throw new IOException("Trop de colonnes");
                StringBuilder value = new StringBuilder();
                boolean quoted = pos < raw.length() && raw.charAt(pos) == '"';
                if (quoted) {
                    pos++;
                    boolean closed = false;
                    while (pos < raw.length()) {
                        char c = raw.charAt(pos++);
                        if (c == '"') {
                            if (pos < raw.length() && raw.charAt(pos) == '"') { pos++; value.append('"'); }
                            else { closed = true; break; }
                        } else value.append(c);
                        if (value.length() > 8192) throw new IOException("Cellule trop longue");
                    }
                    if (!closed) throw new IOException("CSV incomplet");
                } else {
                    while (pos < raw.length()) {
                        char c = raw.charAt(pos);
                        if (c == ',' || c == '\r' || c == '\n') break;
                        if (c == '"') throw new IOException("CSV invalide");
                        value.append(c); pos++;
                        if (value.length() > 8192) throw new IOException("Cellule trop longue");
                    }
                }
                cells.add(value.toString());
                if (pos == raw.length()) return cells;
                char delimiter = raw.charAt(pos++);
                if (delimiter == ',') continue;
                if (delimiter == '\n') return cells;
                if (delimiter == '\r') {
                    if (pos < raw.length() && raw.charAt(pos) == '\n') pos++;
                    return cells;
                }
                throw new IOException("Séparateur CSV invalide");
            }
        }
    }
}
