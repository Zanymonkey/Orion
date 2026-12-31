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
        must(AssetProfile.listed("XTAI:2330") != null && AssetProfile.listed("XNYS:2330") == null,
                "Listing labels must never cross exchanges");
    }
}
