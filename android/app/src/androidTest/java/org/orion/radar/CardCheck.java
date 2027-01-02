package org.orion.radar;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;

/** Synthetic observations. No private holdings or live market data. */
final class CardCheck {
    private CardCheck() {}

    static PriceHistory history(LocalDate end, boolean adjusted) {
        ArrayList<PriceResearch.Bar> rows = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            double close = Math.round((91 + i*.12 + Math.cos(i*.55)*1.3 + Math.sin(i*1.7)*.7)*100)/100d;
            rows.add(new PriceResearch.Bar(end.minusDays(59-i), close-.3,
                    i == 0 ? 128 : close+1, close-1, close));
        }
        return new PriceHistory("TEST:AUR", "EUR", "Exemple", adjusted, rows,
                "abababababababababababababababababababababababababababababababab", false);
    }

    static PositionBook.Position position(LocalDate day, int close) {
        return new PositionBook.Position(new PositionBook.Asset("TEST:NOV", "EUR"),
                BigDecimal.TEN, BigDecimal.valueOf(104), BigDecimal.valueOf(95), BigDecimal.valueOf(122),
                new PositionBook.Quote(BigDecimal.valueOf(close), day, "Exemple", "abababababababababababababababababababababababababababababababab",
                        TwseDailyQuote.ComparisonHint.UNKNOWN, true));
    }

    private static boolean contains(View view, String text) {
        if (view.getVisibility() != View.VISIBLE) return false;
        if (view instanceof TextView value && value.getText().toString().contains(text)) return true;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++)
                if (contains(group.getChildAt(i), text)) return true;
        }
        return false;
    }

    private static void must(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }

    // Measure the first visible region with the same screen padding as the activities.
    // 320 dp wide, 480 dp usable height (system bars excluded), enlarged font.
    private static LinearLayout compact(Context original, String heading, boolean positions) {
        android.content.res.Configuration config = new android.content.res.Configuration(original.getResources().getConfiguration());
        config.fontScale = 1.3f;
        Context c = original.createConfigurationContext(config);
        LinearLayout shell = OrionUi.box(c, false);
        OrionUi.pad(shell, 24, 24);
        shell.addView(OrionUi.text(c, heading, 24, OrionUi.WHITE, true));
        if (positions) {
            TextView note = new TextView(c);
            note.setText("Position locale");
            OrionUi.note(note);
            shell.addView(note);
            shell.addView(OrionUi.button(c, "Saisir une position"));
        }
        return shell;
    }

    private static TextView findText(View view, String text) {
        if (view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof TextView value && value.getText().toString().contains(text)) return value;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findText(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void firstRegion(LinearLayout shell, String... required) {
        Context c = shell.getContext();
        int width = OrionUi.dp(c, 320), limit = OrionUi.dp(c, 480);
        shell.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        shell.layout(0, 0, width, shell.getMeasuredHeight());
        for (String value : required) {
            TextView text = findText(shell, value);
            must(text != null, "Compact card missing " + value);
            int top = 0;
            View child = text;
            while (child != shell) {
                top += child.getTop();
                child = (View) child.getParent();
            }
            must(top >= 0 && top + text.getHeight() <= limit, "Below first compact viewport: " + value);
            must(text.getLayout() != null, "Text layout missing: " + value);
            for (int line = 0; line < text.getLayout().getLineCount(); line++)
                must(text.getLayout().getEllipsisCount(line) == 0, "Compact label truncated: " + value);
        }
    }

    private static void beforePlot(LinearLayout card, String... required) {
        int plot = -1;
        for (int i = 0; i < card.getChildCount(); i++)
            if (card.getChildAt(i) instanceof PricePlot) { plot = i; break; }
        must(plot >= 0, "Expected observed price plot");
        for (String value : required) {
            boolean found = false;
            for (int i = 0; i < plot; i++)
                if (contains(card.getChildAt(i), value)) { found = true; break; }
            must(found, "Decision or threshold below plot: " + value);
        }
    }

    // A risk paragraph or a quote containing the same digits must not satisfy a threshold assertion.
    private static void metricBeforePlot(LinearLayout card, String label, String value) {
        for (int i = 0; i < card.getChildCount(); i++) {
            View child = card.getChildAt(i);
            if (child instanceof PricePlot) break;
            if (!(child instanceof LinearLayout row)) continue;
            for (int j = 0; j < row.getChildCount(); j++) {
                if (!(row.getChildAt(j) instanceof LinearLayout column) || column.getChildCount() != 2) continue;
                if (column.getChildAt(0) instanceof TextView key && column.getChildAt(1) instanceof TextView amount
                        && label.contentEquals(key.getText()) && value.contentEquals(amount.getText())) return;
            }
        }
        throw new AssertionError("Missing exact threshold before plot: " + label + " = " + value);
    }

    private static void checkCompanyCards(Context c, LocalDate day, Instant now,
                                          PriceHistory adjusted, PriceResearch.Analysis analysis) {
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Taipei"));
        String stamp = today.format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
        String header = "出表日期,公司代號,公司名稱,產業別,上市日期\n";
        Object owner = new Object(), other = new Object();
        try {
            var registry = TwseCompanyRegistry.read(header + stamp + ",9876,Fixture Cloud,36,20200101\n"
                    + stamp + ",9877,Fixture Unknown,99,20200101\n", today);
            int supported = 0;
            for (int i = 0; i < 100; i++)
                if (!TwseCompanyRegistry.sector(String.format(java.util.Locale.ROOT, "%02d", i)).isEmpty()) supported++;
            must(supported == 33 && TwseCompanyRegistry.sector("35").contains("Énergie")
                    && TwseCompanyRegistry.sector("36").contains("cloud")
                    && TwseCompanyRegistry.sector("37").contains("Sport")
                    && TwseCompanyRegistry.sector("38").contains("Habitat"),
                    "Official 33-category vocabulary including 2023 additions");
            LocalAssetRegistry.installCompanySession(owner, registry);
            must(LocalAssetRegistry.companyFor("XTAI:9876") != null
                    && LocalAssetRegistry.companyFor("XNYS:9876") == null
                    && LocalAssetRegistry.companyFor("xtai:9876") == null
                    && LocalAssetRegistry.companyFor("9876") == null
                    && TwseDailyQuote.codeForRegistryKey("XTAI:9876").isEmpty(), "Classification exact key, no quote permission");
            var imported = new PriceHistory("XTAI:9876", "TWD", adjusted.source(), true,
                    adjusted.bars(), adjusted.sha256(), false);
            LinearLayout candidate = compact(c, "Analyse", false);
            InvestmentCard.analysis(candidate, imported, analysis, day, "Aucune position locale");
            firstRegion(candidate, "ACHAT À ÉTUDIER", "Fixture Cloud", "Numérique et cloud", "Type ?",
                    "Marché Taïwan", "Tendance haussière", "Risque : stop non garanti", "Clôture du", "Aucune position locale");
            var base = position(day.minusDays(8), 94);
            var held = new PositionBook.Position(new PositionBook.Asset("XTAI:9876", "TWD"),
                    base.quantity(), base.entry(), base.stop(), base.target(), base.quote());
            LinearLayout blocked = compact(c, "Mes positions", true);
            InvestmentCard.position(blocked, held, now, "Révision de séance");
            firstRegion(blocked, "À VÉRIFIER", "Fixture Cloud", "Numérique et cloud", "Séance à confirmer");
            must(!contains(blocked, "SORTIE À EXAMINER") && !contains(blocked, "OBJECTIF ATTEINT"),
                    "Imported classification never unlocks a position signal");
            var unknown = new PriceHistory("XTAI:9877", "TWD", adjusted.source(), true,
                    adjusted.bars(), adjusted.sha256(), false);
            LinearLayout missing = compact(c, "Analyse", false);
            InvestmentCard.analysis(missing, unknown, analysis, day, "Aucune position locale");
            firstRegion(missing, "Fixture Unknown", "Secteur inconnu", "Tendance haussière");
            String old = today.minusDays(46).format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
            LocalAssetRegistry.installCompanySession(other,
                    TwseCompanyRegistry.read(header + old + ",9876,Fixture Cloud,36,20200101\n", today));
            LocalAssetRegistry.forgetCompanySession(owner);
            LinearLayout stale = compact(c, "Analyse", false);
            InvestmentCard.analysis(stale, imported, analysis, day, "Aucune position locale");
            firstRegion(stale, "Nom inconnu", "Secteur non confirmé", "Tendance haussière");
            must(!contains(stale, "Numérique et cloud"), "Expired classification does not retain sector");
            LocalAssetRegistry.forgetCompanySession(other);
            LinearLayout cleared = compact(c, "Analyse", false);
            InvestmentCard.analysis(cleared, imported, analysis, day, "Aucune position locale");
            must(contains(cleared, "Type, secteur et région inconnus") && !contains(cleared, "Fixture Cloud"),
                    "Forgetting registry removes the annotation on render");
            var tpex = TwseCompanyRegistry.read(header.replace("上市日期", "上櫃日期")
                    + stamp + ",9876,Fixture Culture,32,20200101\n", today);
            LocalAssetRegistry.installCompanySession(owner, tpex);
            must(LocalAssetRegistry.companyFor("XTAI:9876") == null
                    && LocalAssetRegistry.companyFor("ROCO:9876") != null
                    && TwseDailyQuote.codeForRegistryKey("ROCO:9876").isEmpty(),
                    "Same numeric code cannot inherit a TWSE identity or price route");
            var otc = new PriceHistory("ROCO:9876", "TWD", adjusted.source(), true,
                    adjusted.bars(), adjusted.sha256(), false);
            LinearLayout otcCard = compact(c, "Analyse", false);
            InvestmentCard.analysis(otcCard, otc, analysis, day, "Aucune position locale");
            firstRegion(otcCard, "ROCO:9876", "Fixture Culture", "Industries culturelles", "Marché TPEx");
            must(!contains(otcCard, "Fixture Cloud") && !contains(otcCard, "Numérique et cloud"),
                    "TPEx classification is not the former TWSE metadata");
            LinearLayout wrongMarket = compact(c, "Analyse", false);
            InvestmentCard.analysis(wrongMarket, imported, analysis, day, "Aucune position locale");
            must(!contains(wrongMarket, "Fixture Culture") && !contains(wrongMarket, "Industries culturelles"),
                    "TPEx annotation does not apply to a TWSE card");
        } catch (java.io.IOException badFixture) {
            throw new AssertionError("Synthetic company fixture", badFixture);
        } finally {
            LocalAssetRegistry.forgetCompanySession(owner);
            LocalAssetRegistry.forgetCompanySession(other);
        }
    }

    static void run(Context c) {
        LocalDate day = LocalDate.of(2026, 12, 21);
        Instant now = day.atStartOfDay(ZoneOffset.UTC).toInstant();
        LinearLayout body = OrionUi.box(c, false);
        var adjusted = history(day, true);
        var analysis = PriceResearch.analyze(adjusted.bars());
        must(analysis.candidate() != null, "Synthetic adjusted series should meet the existing model");
        InvestmentCard.analysis(body, adjusted, analysis, day, "Exemple");
        must(contains(body, "ACHAT À ÉTUDIER") && contains(body, "60 clôtures")
                && contains(body, "Objectif ≈") && contains(body, "Risque"), "Entry shows reasons, chart and risk");
        for (int offset : new int[]{8, -1}) {
            body.removeAllViews();
            InvestmentCard.analysis(body, adjusted, analysis, day.plusDays(offset), "Exemple");
            must(!contains(body, "ACHAT À ÉTUDIER") && !contains(body, "Objectif ≈")
                    && contains(body, "DATE À VÉRIFIER"), "No old or future candidate");
        }
        body.removeAllViews();
        InvestmentCard.analysis(body, history(day, false), analysis, day, "Exemple");
        must(contains(body, "OBSERVATION") && !contains(body, "ACHAT À ÉTUDIER"), "Raw file has no candidate");
        for (int close : new int[]{94, 95, 106, 122, 123}) {
            body.removeAllViews();
            InvestmentCard.position(body, position(day, close), now, null);
            must(contains(body, close <= 95 ? "SORTIE À EXAMINER" : close >= 122 ? "OBJECTIF ATTEINT" : "EN SUIVI"),
                    "Stop and target comparison including equality");
        }
        for (int age : new int[]{-1, 8, 0}) {
            body.removeAllViews();
            InvestmentCard.position(body, position(day.minusDays(age), 94), now, age == 0 ? "Révision" : null);
            must(!contains(body, "SORTIE À EXAMINER") && !contains(body, "hors frais")
                    && contains(body, "À VÉRIFIER"), "A future, stale or pending quote cannot trigger a current exit");
        }
        LinearLayout candidate = compact(c, "Analyse", false);
        var known = new PriceHistory("XTAI:2330", "TWD", adjusted.source(), true,
                adjusted.bars(), adjusted.sha256(), false);
        InvestmentCard.analysis(candidate, known, analysis, day, "Aucune position locale pour ce code et cette devise");
        firstRegion(candidate, "ACHAT À ÉTUDIER", "TSMC", "Action", "Semi-conducteurs", "Asie · Taïwan",
                "Tendance haussière", "Risque : stop non garanti", "Clôture du", "Aucune position locale pour ce code et cette devise");
        beforePlot((LinearLayout) candidate.getChildAt(candidate.getChildCount()-1),
                "Tendance haussière", "Clôture du", "Entrée ≈", "Stop ≈", "Objectif ≈");
        LinearLayout candidateCard = (LinearLayout) candidate.getChildAt(candidate.getChildCount()-1);
        var plan = analysis.candidate();
        metricBeforePlot(candidateCard, "Entrée ≈", InvestmentCard.shortPrice(plan.entry()));
        metricBeforePlot(candidateCard, "Stop ≈", InvestmentCard.shortPrice(plan.stop()));
        metricBeforePlot(candidateCard, "Objectif ≈", InvestmentCard.shortPrice(plan.target()));
        must(contains(candidate, "Scénario technique expérimental · Source déclarée · Aucun ordre"),
                "Compact scenario retains source and no-order disclosure");
        LinearLayout oldAnalysis = compact(c, "Analyse", false);
        InvestmentCard.analysis(oldAnalysis, known, analysis, day.plusDays(8), "Aucune position locale pour ce code et cette devise");
        firstRegion(oldAnalysis, "DATE À VÉRIFIER", "TSMC", "Clôture ancienne", "Aucun signal actuel",
                "Clôture du", "Aucune position locale pour ce code et cette devise");
        must(!contains(oldAnalysis, "ACHAT À ÉTUDIER") && !contains(oldAnalysis, "Objectif ≈"),
                "Stale analysis never renders current plan levels");
        // A recent raw exchange quote is not evidence that personal prices share its basis.
        LinearLayout rawAnalysis = compact(c, "Analyse", false);
        var raw = new PriceHistory("XTAI:2330", "TWD", adjusted.source(), false,
                adjusted.bars(), adjusted.sha256(), false);
        InvestmentCard.analysis(rawAnalysis, raw, analysis, day, "Aucune position locale pour ce code et cette devise");
        firstRegion(rawAnalysis, "OBSERVATION", "TSMC", "Série non ajustée ou inconnue",
                "Aucun plan", "Clôture du", "Aucune position locale pour ce code et cette devise");
        must(!contains(rawAnalysis, "ACHAT À ÉTUDIER") && !contains(rawAnalysis, "Objectif ≈"),
                "Raw recent analysis never exposes a candidate plan");
        var rawHeld = new PositionBook.Position(new PositionBook.Asset("XTAI:2330", "TWD"),
                BigDecimal.TEN, BigDecimal.valueOf(104), BigDecimal.valueOf(95), BigDecimal.valueOf(122),
                new PositionBook.Quote(BigDecimal.valueOf(94), day.minusDays(3), TwseDailyQuote.POSITION_SOURCE,
                        adjusted.sha256(), TwseDailyQuote.ComparisonHint.UNFLAGGED_NUMERIC));
        must(rawHeld.quote().fresh(now) && rawHeld.comparisonBlock() != null,
                "Fixture must be recent but lack a confirmed basis");
        LinearLayout rawPosition = compact(c, "Mes positions", true);
        LinearLayout rawCard = InvestmentCard.position(rawPosition, rawHeld, now, null);
        firstRegion(rawPosition, "À VÉRIFIER", "TSMC", "Base de prix à confirmer",
                "Aucun constat de seuil", "Clôture du", "Suivi local · 10 unités");
        must(!contains(rawPosition, "SORTIE À EXAMINER") && !contains(rawPosition, "OBJECTIF ATTEINT")
                && !contains(rawPosition, "hors frais"), "Raw quote below stop never displays a current threshold event or P/L");
        for (int i = 0; i < rawCard.getChildCount(); i++)
            must(!(rawCard.getChildAt(i) instanceof PricePlot), "No comparison plot without confirmed basis");
        LinearLayout currentPosition = compact(c, "Mes positions", true);
        LinearLayout currentCard = InvestmentCard.position(currentPosition, position(day, 106), now, null);
        beforePlot(currentCard, "EN SUIVI", "Clôture du", "Suivi local", "Stop", "95", "Entrée", "104", "Objectif", "122");
        metricBeforePlot(currentCard, "Stop", "95");
        metricBeforePlot(currentCard, "Entrée", "104");
        metricBeforePlot(currentCard, "Objectif", "122");
        LinearLayout unknown = compact(c, "Analyse", false);
        InvestmentCard.analysis(unknown, adjusted, analysis, day, "Aucune position locale pour ce code et cette devise");
        firstRegion(unknown, "TEST:AUR", "Nom inconnu", "Type, secteur et région inconnus",
                "Tendance haussière", "Risque : stop non garanti", "Clôture du", "Aucune position locale pour ce code et cette devise");
        must(contains(unknown, "Scénario technique expérimental · Source déclarée · Aucun ordre")
                && contains(oldAnalysis, "Scénario technique expérimental · Source déclarée · Aucun ordre"),
                "Unknown and stale classifications retain source and no-order disclosure");
        for (boolean pending : new boolean[]{false, true}) {
            LinearLayout stale = compact(c, "Mes positions", true);
            InvestmentCard.position(stale, position(pending ? day : day.minusDays(8), 94), now,
                    pending ? "Révision de séance" : null);
            firstRegion(stale, "À VÉRIFIER", "TEST:NOV",
                    pending ? "Séance à confirmer" : "Clôture ancienne", "Aucun constat de seuil", "Clôture du", "Suivi local · 10 unités");
            must(!contains(stale, "SORTIE À EXAMINER") && !contains(stale, "OBJECTIF ATTEINT"),
                    "Compact blocked quote never signals an exit");
        }
        checkCompanyCards(c, day, now, adjusted, analysis);
        must(AssetProfile.listed("XTAI:2330") != null && AssetProfile.listed("XNYS:2330") == null,
                "Listing labels must never cross exchanges");
    }
}
