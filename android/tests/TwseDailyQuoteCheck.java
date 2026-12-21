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
    private static final String ROW = "1151214,2330,\"Test, \"\"fiction\"\"\",10,90,9,10,8,9.5,0,9\n";
    private static final LocalDate NOW = LocalDate.of(2026, 12, 14);

    private static java.math.BigDecimal qPrice(String s) { return new java.math.BigDecimal(s); }
    private static void check(boolean value, String test) { if (!value) throw new AssertionError(test); }
    private static TwseDailyQuote parse(String rows) throws Exception {
        return TwseDailyQuote.lookup(new StringReader("\uFEFF" + HEADER + rows), "2330", NOW);
    }
    private static void rejects(String text, String label) throws Exception {
        try { parse(text); }
        catch (IllegalArgumentException expected) { return; }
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
        check(parse(ROW.replace(",9.5,0,", ",9.5,X0.00,")).comparison() ==
                TwseDailyQuote.ComparisonHint.NOT_COMPARED, "TWSE X is not a zero change");
        check(parse(ROW.replace(",9.5,0,", ",9.5,0.00,")).comparison() ==
                TwseDailyQuote.ComparisonHint.UNFLAGGED_NUMERIC, "Ordinary zero has no flag");
        check(parse(ROW.replace(",9.5,0,", ",9.5,,")).comparison() ==
                TwseDailyQuote.ComparisonHint.UNKNOWN, "Blank is unknown");
        check(parse(ROW.replace(",9.5,0,", ",9.5,--,")).comparison() ==
                TwseDailyQuote.ComparisonHint.UNKNOWN, "Unexpected format is unknown");
        check(parse(ROW.replace(",9.5,0,", ",9.5,-1.25,")).comparison() ==
                TwseDailyQuote.ComparisonHint.UNFLAGGED_NUMERIC, "Negative numeric change");
        check(parse(ROW.replace(",9.5,0,", ",9.5,X0.01,")).comparison() ==
                TwseDailyQuote.ComparisonHint.UNKNOWN, "Unrecognized X marker is unknown");
        check(parse(ROW.replace(",9.5,0,", ",9.5,X,")).display(NOW, "synthetic").contains("séance non comparée"),
                "Non-comparison is visible");
        check(parse(ROW.replace(",9.5,0,", ",9.5,--,")).display(NOW, "synthetic").contains("Comparabilité non renseignée"),
                "Unknown comparison is visible");
        check(parse(ROW.replace("1151214", "1130229")).session().equals(LocalDate.of(2024, 2, 29)), "Leap day");
        check(parse(ROW).session().equals(NOW), "ROC session date");
        check(parse(ROW).display(NOW, "synthetic").contains("9.5 TWD"), "Display TWD close");
        check(parse(ROW).display(NOW.plusDays(5), "synthetic").contains("Données anciennes"), "Stale flag");
        check(!parse(ROW).display(NOW.plusDays(4), "synthetic").contains("Données anciennes"), "Threshold");
        rejects(ROW.replace("1151214", "1151215"), "Future date");
        rejects(ROW.replace("1151214", "1150230"), "Nonexistent day");
        rejects(ROW.replace("1151214", "1150229"), "Non-leap day");
        rejects(ROW.replace("1151214", "0001214"), "Zero ROC year");
        rejects(ROW.replace("1151214", "20261214"), "Unexpected date format");
        rejects(ROW.replace(",9,10,8,9.5,", ",9,8,10,9.5,"), "Inverted range");
        rejects(ROW.replace(",9.5,", ",--,"), "No quote");
        rejects(ROW.replace(",2330,", ",9998,"), "Other ticker");
        rejects(ROW + ROW, "Duplicate");
        rejects(ROW.replace("fiction\"\"\"", "fiction\"\""), "Unterminated quote");
        String foreign = ROW.replace(",2330,", ",00636K,");
        check(TwseDailyQuote.validCode("00636K"), "Foreign variant is a syntactically valid code");
        check(parse(ROW + foreign).close().toPlainString().equals("9.5"), "Ignore non-target foreign row");
        try {
            TwseDailyQuote.lookup(new StringReader(HEADER + ROW + foreign), "00636K", NOW);
            throw new AssertionError("An unverified currency must never be shown in TWD");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().equals(TwseDailyQuote.UNVERIFIED_CURRENCY), "Explicit currency status");
        }
        String second = ROW.replace(",2330,", ",2317,").replace(",9.5,0,", ",9.7,0,");
        TwseDailyQuote displayOnly = TwseDailyQuote.lookup(new StringReader(HEADER + ROW + second), "2317", NOW);
        check(displayOnly.display(NOW, "synthetic").contains("9.7 TWD")
                        && displayOnly.display(NOW, "synthetic").contains("Consultation seule"), "Verified second listing is descriptive");
        check(!displayOnly.canAssociate(NOW), "Even a fresh Hon Hai close cannot be associated");
        check(parse(ROW + second).close().toPlainString().equals("9.5"), "Second listing does not change the existing TSMC quote");
        String third = ROW.replace(",2330,", ",2454,").replace(",9.5,0,", ",9.8,0,");
        var media = TwseDailyQuote.lookup(new StringReader(HEADER + ROW + second + third), "2454", NOW);
        check(media.display(NOW, "synthetic").contains("9.8 TWD")
                && media.display(NOW, "synthetic").contains("Consultation seule") && !media.canAssociate(NOW),
                "MediaTek primary quote remains descriptive");
        check(parse(ROW + second + third).close().toPlainString().equals("9.5"), "MediaTek does not change existing TSMC");
        try {
            TwseDailyQuote.lookup(new StringReader(HEADER + ROW + second), "2454", NOW);
            throw new AssertionError("Missing MediaTek row must not substitute another title");
        } catch (IllegalArgumentException expected) { }
        for (String code : new String[]{"2330", "2317"}) {
            String selected = code.equals("2330") ? ROW : second;
            String other = code.equals("2330") ? second : ROW;
            for (String invalid : new String[]{
                    selected.replace("1151214", "1060522"),
                    selected + other.replace("1151214", "1151211"),
                    other.replace("1151214", "1151211") + selected,
                    selected + other.replace("1151214", "1150230"),
                    selected + other + other,
                    selected + other.replace("," + (code.equals("2330") ? "2317" : "2330") + ",", ",?,")
            }) {
                try {
                    TwseDailyQuote.lookup(new StringReader(HEADER + invalid), code, NOW);
                    throw new AssertionError("Invalid daily export accepted for " + code);
                } catch (IllegalArgumentException expected) { }
            }
            check(TwseDailyQuote.lookup(new StringReader(HEADER +
                    selected.replace("1151214", "1060523") + other.replace("1151214", "1060523")),
                    code, NOW).session().equals(LocalDate.of(2017, 5, 23)), "Licensed boundary " + code);
        }
        check(!parse(ROW.replace("1151214", "1060523")).canAssociate(NOW), "Old licensed quote is descriptive");
        var old = new TwseDailyQuote("2330", LocalDate.of(2017, 5, 22),
                qPrice("9"), qPrice("10"), qPrice("8"), qPrice("9.5"));
        check(!old.canAssociate(LocalDate.of(2017, 5, 22)), "Out-of-coverage quote never associates");
        TwseDailyQuote q = parse(ROW);
        check(q.canAssociate(NOW), "Recent quote may be associated");
        check(q.canAssociate(NOW.plusDays(4)), "Association threshold");
        check(!q.canAssociate(NOW.plusDays(5)), "Stale quote cannot be associated");
        check(!q.canAssociate(NOW.minusDays(1)), "Future quote cannot be associated");
        check(TwseDailyQuote.marketDate(java.time.Instant.parse("2026-12-28T15:59:59Z"))
                .equals(LocalDate.of(2026, 12, 28)), "Taipei date before midnight");
        check(TwseDailyQuote.marketDate(java.time.Instant.parse("2026-12-28T16:00:00Z"))
                .equals(LocalDate.of(2026, 12, 29)), "Taipei date at midnight");
        for (LocalDate invalid : new LocalDate[]{null, LocalDate.MIN, LocalDate.of(0, 12, 31), LocalDate.of(10000, 1, 1), LocalDate.MAX}) {
            check(!TwseDailyQuote.recent(NOW, invalid), "Invalid reference clock");
            check(!TwseDailyQuote.recent(invalid, NOW), "Invalid session clock");
            check(!q.canAssociate(invalid), "Invalid clock cannot associate");
            try {
                TwseDailyQuote.lookup(new StringReader(HEADER + ROW), "2330", invalid);
                throw new AssertionError("Invalid reference accepted");
            } catch (IllegalArgumentException expected) { }
        }
        System.out.println("TWSE primary checks passed (synthetic CSV)");
    }
}
