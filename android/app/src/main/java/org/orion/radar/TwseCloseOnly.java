package org.orion.radar;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** TWSE dataset 11548 supplies a close, never an OHLC or an adjusted series. */
record TwseCloseOnly(String code, LocalDate session, BigDecimal close) {
    static final String DATASET = "https://data.gov.tw/en/datasets/11548";
    static final String URL = "https://www.twse.com.tw/exchangeReport/STOCK_DAY_AVG_ALL?response=open_data";
    private static final List<String> HEADER = Collections.unmodifiableList(Arrays.asList("日期", "股票代號", "股票名稱", "收盤價", "月平均價"));

    static boolean canFallbackForHttp(int status, boolean retryAfter) {
        return !retryAfter && (status == 408 || status == 500 || status == 502 || status == 503 || status == 504);
    }

    static TwseCloseOnly lookup(Reader input, String code, LocalDate today) throws IOException {
        if (!TwseDailyQuote.isPositionPilot(code))
            throw new IllegalArgumentException("Secours TWSE vérifié uniquement pour le pilote 2330.");
        BufferedReader reader = new BufferedReader(input);
        String header = reader.readLine();
        if (header != null && header.startsWith("\uFEFF")) header = header.substring(1);
        if (header == null || !TwseDailyQuote.fields(header).equals(HEADER))
            throw new IllegalArgumentException("Format TWSE de secours non reconnu.");
        int lines = 0;
        TwseCloseOnly found = null;
        for (String line; (line = reader.readLine()) != null;) {
            if (++lines > 5_000 || line.length() > 2_000)
                throw new IllegalArgumentException("Export TWSE de secours trop volumineux.");
            if (line.trim().isEmpty()) continue;
            List<String> cells = TwseDailyQuote.fields(line);
            if (cells.size() != HEADER.size()) throw new IllegalArgumentException("Ligne TWSE incomplète.");
            if (!code.equals(cells.get(1))) continue;
            if (found != null) throw new IllegalArgumentException("Plusieurs lignes pour le même code.");
            String date = cells.get(0);
            if (!date.matches("[0-9]{7}")) throw new IllegalArgumentException("Date TWSE invalide.");
            int year = Integer.parseInt(date.substring(0, 3));
            if (year < 1) throw new IllegalArgumentException("Date TWSE invalide.");
            LocalDate session = LocalDate.of(year + 1911, Integer.parseInt(date.substring(3, 5)),
                    Integer.parseInt(date.substring(5, 7)));
            if (!TwseDailyQuote.recent(session, today))
                throw new IllegalArgumentException("Séance de secours ancienne ou future.");
            found = new TwseCloseOnly(code, session, TwseDailyQuote.price(cells.get(3)));
        }
        if (found == null) throw new IllegalArgumentException("Code absent de l’export de secours.");
        return found;
    }

    boolean agreesWith(TwseDailyQuote primary) {
        return primary != null && code.equals(primary.code()) && session.equals(primary.session())
                && close.compareTo(primary.close()) == 0;
    }
}
