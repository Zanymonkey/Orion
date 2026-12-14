package org.orion.radar;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HexFormat;
import java.security.MessageDigest;

public final class TwseDailyQuoteCheck {
    private static final String HEADER = "日期,證券代號,證券名稱,成交股數,成交金額,開盤價,最高價,最低價,收盤價,漲跌價差,成交筆數\n";
    private static final String ROW = "1151214,9999,\"Test, \"\"fiction\"\"\",10,90,9,10,8,9.5,0,9\n";
    private static final LocalDate NOW = LocalDate.of(2026, 12, 14);

    private static void check(boolean value, String test) { if (!value) throw new AssertionError(test); }
    private static TwseDailyQuote parse(String rows) throws Exception {
        return TwseDailyQuote.lookup(new StringReader("\uFEFF" + HEADER + rows), "9999", NOW);
    }
    private static void rejects(String text, String label) throws Exception {
        try { parse(text); }
        catch (RuntimeException expected) { return; }
        throw new AssertionError(label);
    }
    public static void main(String[] args) throws Exception {
        if (args.length == 1) {
            byte[] data = Files.readAllBytes(Path.of(args[0]));
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
            LocalDate local = LocalDate.now(java.time.ZoneId.of("Asia/Taipei"));
            System.out.println(TwseDailyQuote.lookup(new StringReader(new String(data, StandardCharsets.UTF_8)),
                    "2330", local).display(local, hash));
            return;
        }
        check(parse(ROW).session().equals(NOW), "ROC session date");
        check(parse(ROW).display(NOW, "synthetic").contains("9.5 TWD"), "Display TWD close");
        check(parse(ROW).display(NOW.plusDays(5), "synthetic").contains("Données anciennes"), "Stale flag");
        check(!parse(ROW).display(NOW.plusDays(4), "synthetic").contains("Données anciennes"), "Threshold");
        rejects(ROW.replace("1151214", "1151215"), "Future date");
        rejects(ROW.replace("1151214", "1150230"), "Nonexistent day");
        rejects(ROW.replace(",9,10,8,9.5,", ",9,8,10,9.5,"), "Inverted range");
        rejects(ROW.replace(",9.5,", ",--,"), "No quote");
        rejects(ROW.replace(",9999,", ",9998,"), "Other ticker");
        rejects(ROW + ROW, "Duplicate");
        rejects(ROW.replace("fiction\"\"\"", "fiction\"\""), "Unterminated quote");
        System.out.println("11 TWSE checks passed (synthetic CSV)");
    }
}
