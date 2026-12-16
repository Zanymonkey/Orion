package org.orion.radar;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

public final class CsvPriceHistoryCheck {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);
    private static final String HEADER = "date,open,high,low,close\n";
    private static final String ROW = "2026-01-16,10,12,9,11\n";

    public static void main(String[] args) throws Exception {
        StringBuilder values = new StringBuilder(HEADER);
        for (int day = 15; day >= 1; day--) {
            values.append(LocalDate.of(2026, 1, day)).append(",10,12,9,11\n");
        }
        var parsed = CsvPriceHistory.parse(bytes(values.toString()), TODAY);
        require(parsed.size() == 15 && parsed.get(0).date().getDayOfMonth() == 1, "sort");
        require(parsed.get(14).close() == 11, "close");
        String quoted = values.toString().replace(HEADER, "\ufeff\"DATE\",OPEN,HIGH,LOW,CLOSE,VOLUME\n")
                .replace(",10,12,9,11\n", ",\"10\",12,9,11,100\n").replace(',', ';');
        require(CsvPriceHistory.parse(bytes(quoted), TODAY).size() == 15, "BOM, volume, quotes, semicolon");
        String semicolon = values.toString().replace(',', ';');
        require(CsvPriceHistory.parse(bytes(semicolon), TODAY).equals(parsed), "semicolon OHLC");
        String volume = values.toString().replace(HEADER, "date,open,high,low,close,volume\n")
                .replace(",10,12,9,11\n", ",10,12,9,11,\n");
        require(CsvPriceHistory.parse(bytes(volume), TODAY).equals(parsed), "comma OHLCV empty volume");
        String grouped = volume.replace(",11,\n", ",11,\"1,000\"\n");
        require(CsvPriceHistory.parse(bytes(grouped), TODAY).equals(parsed), "quoted comma in ignored volume");
        String groupedSemicolon = volume.replace(',', ';').replace(";11;\n", ";11; \"1;000\" \n");
        require(CsvPriceHistory.parse(bytes(groupedSemicolon), TODAY).equals(parsed), "quoted semicolon in ignored volume");
        require(CsvPriceHistory.parse(bytes(volume.replace(",11,\n", ",11,\"\"\n")), TODAY).equals(parsed), "quoted empty volume");
        reject(bytes(grouped.replace("\"1,000\"", "1,000")));
        reject(bytes(grouped.replace("\"1,000\"", "\"1,000")));
        reject(bytes(grouped.replace("\"1,000\"", "\"1,000\"extra")));
        reject(bytes(grouped.replace("\"1,000\"", "\"1\"\"000\"")));
        reject(bytes(grouped.replace(",10,12,", ",\"1,0\",12,")));
        reject(bytes(grouped.replace("\"1,000\"", "\"1,\n000\"")));
        rejectHeader("date,open;high;low;close\n2026-01-16;10;12;9\n");
        rejectHeader("date;open;high;low;close,volume\n" + semicolon.substring(HEADER.length()));
        rejectHeader("\"date,open\";high;low;close;volume\n" + semicolon.substring(HEADER.length()));
        for (String bad : new String[]{values + "2026-01-01,10,12,9,11\n", values + "2026-01-16,13,12,9,11\n",
                values + "2026-01-16,10,NaN,9,11\n", values + "2026-01-16,10,1e309,9,11\n",
                values + "2026-02-29,10,12,9,11\n", values + "2026-12-15,10,12,9,11\n",
                values + ROW.replace("10", "\"10"), HEADER + ROW, "not-csv\n", values + "x".repeat(513)}) {
            reject(bytes(bad));
        }
        reject(new byte[]{(byte) 0xff});
        reject(new byte[5_000_001]);
        StringBuilder tooMany = new StringBuilder(HEADER);
        LocalDate first = TODAY.minusDays(20_000);
        for (int i = 0; i < 20_001; i++) tooMany.append(first.plusDays(i)).append(",10,12,9,11\n");
        reject(bytes(tooMany.toString()));
        System.out.println("CSV OHLC: 8 positive checks, 22 rejection cases");
    }

    private static byte[] bytes(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    private static void require(boolean valid, String label) {
        if (!valid) throw new AssertionError(label);
    }
    private static void rejectHeader(String data) throws Exception {
        try {
            CsvPriceHistory.parse(bytes(data), TODAY);
            throw new AssertionError("En-tête mixte accepté");
        } catch (IOException expected) {
            require(expected.getMessage().equals("En-tête CSV invalide."), "header rejected before rows");
        }
    }
    private static void reject(byte[] data) throws Exception {
        try {
            CsvPriceHistory.parse(data, TODAY);
            throw new AssertionError("CSV invalide accepté");
        } catch (IOException expected) {
            // Expected.
        }
    }
}
