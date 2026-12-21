package org.orion.radar;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

record TwseDailyQuote(String code, LocalDate session, BigDecimal open, BigDecimal high,
                      BigDecimal low, BigDecimal close, ComparisonHint comparison) {
    enum ComparisonHint {
        UNFLAGGED_NUMERIC, NOT_COMPARED, UNKNOWN;

        static ComparisonHint stored(String value) {
            if (value == null) return UNKNOWN;
            try { return valueOf(value); }
            catch (IllegalArgumentException ignored) { return UNKNOWN; }
        }

        static ComparisonHint fromChange(String value) {
            String cell = value.trim();
            if (cell.matches("X(?:0(?:\\.0{1,6})?)?")) return NOT_COMPARED;
            if (cell.matches("[+-]?[0-9]{1,10}(?:\\.[0-9]{1,6})?")) return UNFLAGGED_NUMERIC;
            return UNKNOWN;
        }
    }

    TwseDailyQuote(String code, LocalDate session, BigDecimal open, BigDecimal high,
                   BigDecimal low, BigDecimal close) {
        this(code, session, open, high, low, close, ComparisonHint.UNKNOWN);
    }
    static final String DATASET = "https://data.gov.tw/en/datasets/11549";
    static final String URL = "https://www.twse.com.tw/exchangeReport/STOCK_DAY_ALL?response=open_data";
    static final String LICENSE = "https://data.gov.tw/en/license";
    static final String POSITION_SOURCE = "TWSE/FSC · jeu 11549 · clôture non ajustée · " + DATASET;
    // Dataset 11549 publisher confirms coverage from May 2017. Match the private collector.
    static final LocalDate FIRST_LICENSED_SESSION = LocalDate.of(2017, 5, 23);
    static final int MAX_AGE_DAYS = 4;
    private static final ZoneId TAIPEI = ZoneId.of("Asia/Taipei");

    static LocalDate marketDate(Instant instant) { return instant.atZone(TAIPEI).toLocalDate(); }

    static boolean civil(LocalDate day) {
        return day != null && day.getYear() >= 1 && day.getYear() <= 9999;
    }

    static boolean recent(LocalDate session, LocalDate today) {
        return civil(session) && civil(today) && !session.isAfter(today)
                && !session.isBefore(today.minusDays(MAX_AGE_DAYS));
    }

    boolean canAssociate(LocalDate today) {
        return isPositionPilot(code) && recent(session, today)
                && !session.isBefore(FIRST_LICENSED_SESSION) && close.signum() > 0;
    }
    private static final List<String> HEADER = Collections.unmodifiableList(Arrays.asList("日期", "證券代號", "證券名稱", "成交股數", "成交金額",
            "開盤價", "最高價", "最低價", "收盤價", "漲跌價差", "成交筆數"));

    static boolean validCode(String code) { return code.matches("[0-9]{4,6}[A-Z]{0,2}"); }

    // Dataset 11549 has no currency column. For manual display, use
    // only individually verified listings; never infer TWD from a ticker.
    static boolean hasVerifiedTwd(String code) { return isPositionPilot(code) || "2317".equals(code) || "2454".equals(code); }
    static boolean isPositionPilot(String code) { return "2330".equals(code); }

    // A registry identity is only a declared hint. Never infer the exchange
    // from a ticker, a name, or a loosely matching market string.
    static String codeForRegistryKey(String key) {
        if (key == null || !key.startsWith("XTAI:")) return "";
        String code = key.substring(5);
        return hasVerifiedTwd(code) ? code : "";
    }


    static final String UNVERIFIED_CURRENCY = "Devise non vérifiée pour ce code. Clôtures TWD : 2330 (TSMC), 2317 (Hon Hai) et 2454 (MediaTek).";

    static TwseDailyQuote lookup(Reader input, String code, LocalDate today) throws IOException {
        if (!civil(today)) throw new IllegalArgumentException("Horloge TWSE incohérente.");
        if (!validCode(code)) throw new IllegalArgumentException("Code TWSE invalide.");
        if (!hasVerifiedTwd(code)) throw new IllegalArgumentException(UNVERIFIED_CURRENCY);
        BufferedReader reader = new BufferedReader(input);
        String header = reader.readLine();
        if (header != null && header.startsWith("\uFEFF")) header = header.substring(1);
        if (header == null || !fields(header).equals(HEADER))
            throw new IllegalArgumentException("Format TWSE non reconnu.");
        TwseDailyQuote found = null;
        LocalDate exportSession = null;
        Set<String> seen = new HashSet<>();
        int lines = 0;
        for (String line; (line = reader.readLine()) != null;) {
            if (++lines > 5_000 || line.length() > 2_000)
                throw new IllegalArgumentException("Export TWSE trop volumineux.");
            if (line.trim().isEmpty()) continue;
            List<String> cells = fields(line);
            if (cells.size() != HEADER.size()) throw new IllegalArgumentException("Ligne TWSE incomplète.");
            // Validate structural integrity for the entire daily export, even when
            // the selected listing appeared before a malformed or duplicate row.
            String rowCode = cells.get(1);
            LocalDate session = sessionDate(cells.get(0));
            if (session.isBefore(FIRST_LICENSED_SESSION))
                throw new IllegalArgumentException("Séance hors couverture autorisée du jeu 11549.");
            if (session.isAfter(today)) throw new IllegalArgumentException("Date TWSE future.");
            if (exportSession != null && !exportSession.equals(session))
                throw new IllegalArgumentException("Export TWSE multi-séance.");
            exportSession = session;
            if (!rowCode.matches("[0-9A-Z]{4,8}") || !seen.add(rowCode))
                throw new IllegalArgumentException("Code TWSE invalide ou en double.");
            if (!code.equals(rowCode)) continue;
            BigDecimal open = price(cells.get(5)), high = price(cells.get(6)),
                    low = price(cells.get(7)), close = price(cells.get(8));
            if (low.compareTo(open.min(close)) > 0 || open.max(close).compareTo(high) > 0)
                throw new IllegalArgumentException("Prix TWSE incohérents.");
            found = new TwseDailyQuote(code, session, open, high, low, close, ComparisonHint.fromChange(cells.get(9)));
        }
        if (found == null) throw new IllegalArgumentException("Code absent du dernier export TWSE.");
        return found;
    }

    /** Both official exports use the same seven-digit ROC calendar date. */
    static LocalDate sessionDate(String date) {
        if (date == null || !date.matches("[0-9]{7}"))
            throw new IllegalArgumentException("Date TWSE invalide.");
        int year = Integer.parseInt(date.substring(0, 3));
        if (year < 1) throw new IllegalArgumentException("Année TWSE invalide.");
        try {
            return LocalDate.of(year + 1911, Integer.parseInt(date.substring(3, 5)),
                    Integer.parseInt(date.substring(5, 7)));
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Date TWSE invalide.", e);
        }
    }

    static BigDecimal price(String value) {
        if (!value.matches("[0-9]{1,10}(\\.[0-9]{1,6})?"))
            throw new IllegalArgumentException("Prix TWSE non disponible.");
        BigDecimal price = new BigDecimal(value);
        if (price.signum() <= 0) throw new IllegalArgumentException("Prix TWSE non disponible.");
        return price;
    }

    static List<String> fields(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder value = new StringBuilder();
        boolean quoted = false, closed = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c != '"') value.append(c);
                else if (i + 1 < line.length() && line.charAt(i + 1) == '"') { value.append(c); i++; }
                else { quoted = false; closed = true; }
            } else if (c == ',') {
                fields.add(value.toString());
                value.setLength(0);
                closed = false;
            } else if (closed) throw new IllegalArgumentException("CSV TWSE invalide.");
            else if (c == '"' && value.length() == 0) quoted = true;
            else if (c == '"') throw new IllegalArgumentException("CSV TWSE invalide.");
            else value.append(c);
        }
        if (quoted) throw new IllegalArgumentException("CSV TWSE incomplet.");
        fields.add(value.toString());
        return fields;
    }

    String display(LocalDate today, String sourceHash) {
        return "XTAI:" + code + " · Séance " + session + " (Taïwan)"
                + (!recent(session, today) ? "\nDonnées anciennes (plus de 4 jours calendaires)." : "")
                + "\nClôture : " + close.toPlainString() + " TWD"
                + "\nOuverture : " + open.toPlainString() + " · Haut : " + high.toPlainString()
                + " · Bas : " + low.toPlainString() + " TWD"
                + "\nDonnées de fin de séance non ajustées. Pas de temps réel ni d’historique."
                + (!isPositionPilot(code) ? "\nConsultation seule : aucune association à une position." : "")
                + (comparison == ComparisonHint.NOT_COMPARED ? "\nTWSE signale une séance non comparée."
                    : comparison == ComparisonHint.UNKNOWN ? "\nComparabilité non renseignée par le flux." : "")
                + "\nSHA-256 de l’export : " + sourceHash;
    }
}
