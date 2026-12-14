package org.orion.radar;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONException;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

public final class ResearchActivity extends Activity {
    private static final int IMPORT_HISTORY = 1;
    private Button selectFile;
    private TextView result;
    private Button assessPosition;
    private PriceHistory importedHistory;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);
        TextView heading = new TextView(this);
        heading.setText("Analyse technique locale");
        heading.setTextSize(24);
        content.addView(heading);
        TextView instructions = new TextView(this);
        instructions.setText("Choisissez un historique OHLC JSON dont vous êtes autorisé à utiliser les données. "
                + "Le fichier est lu localement, sans être copié ni transmis.");
        content.addView(instructions);
        selectFile = new Button(this);
        selectFile.setText("Importer un historique OHLC");
        selectFile.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json");
            try {
                startActivityForResult(intent, IMPORT_HISTORY);
            } catch (android.content.ActivityNotFoundException e) {
                result.setText("Sélecteur de fichiers indisponible.");
            }
        });
        content.addView(selectFile);
        assessPosition = new Button(this);
        assessPosition.setText("Associer la clôture à une position");
        assessPosition.setEnabled(false);
        assessPosition.setOnClickListener(v -> {
            if (importedHistory != null) startActivity(PositionsActivity.forHistory(this, importedHistory));
        });
        content.addView(assessPosition);
        result = new TextView(this);
        result.setTextIsSelectable(true);
        content.addView(result);
        scroll.addView(content);
        setContentView(scroll);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != IMPORT_HISTORY || resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null || !"content".equals(uri.getScheme())) return;
        result.setText("Lecture et calcul…");
        importedHistory = null;
        assessPosition.setEnabled(false);
        selectFile.setEnabled(false);
        new Thread(() -> {
            String report = "Lecture impossible. Vérifiez le format OHLC et l’accès au fichier.";
            PriceHistory imported = null;
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                PriceHistory history = PriceHistory.read(input);
                report = summarize(history, LocalDate.now(ZoneOffset.UTC));
                imported = history;
            } catch (IOException | JSONException | IllegalArgumentException | SecurityException e) {
                // A provider or parser error can contain private paths or document contents.
            }
            String message = report;
            PriceHistory history = imported;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                result.setText(message);
                selectFile.setEnabled(true);
                importedHistory = history;
                assessPosition.setEnabled(history != null);
            });
        }, "orion-history").start();
    }

    static String summarize(PriceHistory data, LocalDate today) {
        List<PriceResearch.Bar> bars = data.bars();
        PriceResearch.Analysis analysis = PriceResearch.analyze(bars);
        PriceResearch.Indicators indicators = analysis.indicators();
        PriceResearch.Bar last = bars.get(bars.size() - 1);
        StringBuilder report = new StringBuilder(data.symbol()).append(" · ").append(data.currency())
                .append("\nSource déclarée : ").append(data.source())
                .append("\nSHA-256 : ").append(data.sha256())
                .append("\nSéances : ").append(bars.size()).append(" · du ").append(bars.get(0).date())
                .append(" au ").append(last.date())
                .append("\nClôture : ").append(price(last.close()))
                .append("\nRSI 14 / ATR 14 : ").append(price(indicators.rsi())).append(" / ").append(price(indicators.atr()))
                .append("\nMM20 / MM50 / MM200 : ").append(price(indicators.sma20())).append(" / ")
                .append(price(indicators.sma50())).append(" / ").append(price(indicators.sma200()));
        long age = ChronoUnit.DAYS.between(last.date(), today);
        PriceResearch.Plan plan = analysis.candidate();
        if (age >= 0 && age <= 7 && data.adjusted() && plan != null) {
            report.append("\n\nCandidat technique expérimental à la clôture")
                    .append("\nEntrée : ").append(price(plan.entry())).append(" · Stop : ").append(price(plan.stop()))
                    .append("\nObjectifs : ").append(price(plan.target())).append(" / ").append(price(plan.resistance()));
        } else {
            report.append("\n\nPlan indisponible. Il requiert une série ajustée déclarée, une clôture datant de 0 à 7 jours et un signal technique.");
        }
        if (age >= 0 && data.adjusted() && bars.size() >= 62) {
            PriceResearch.Backtest test = PriceResearch.backtest(bars, 10_000, .01, .001);
            report.append("\n\nBacktest historique · capital 10 000 ").append(data.currency())
                    .append("\nRisque 1 % par position · frais 0,1 % par côté")
                    .append("\nRendement : ").append(percent(test.performance()))
                    .append(" · Achat-conservation : ").append(percent(test.benchmark()))
                    .append("\nBaisse maximale : ").append(percent(test.drawdown()))
                    .append(" · Séances testées : ").append(test.observations())
                    .append("\nTrades clôturés : ").append(test.trades().size())
                    .append(" · Position finale : ").append(test.openPosition() ? "ouverte" : "aucune")
                    .append("\nEntrée à l’ouverture suivante. Stop prioritaire si les deux seuils sont touchés dans la séance. "
                            + "Aucun modèle de spread ni de liquidité.");
        } else {
            report.append("\n\nLe backtest requiert 62 séances ajustées déclarées et aucune date future.");
        }
        return report.append("\n\nSource et ajustement déclarés par l’utilisateur. Aucun ordre transmis. "
                + "Un stop ne garantit pas le prix d’exécution.").toString();
    }

    private static String price(double value) {
        return Double.isFinite(value) ? String.format(Locale.FRANCE, "%.6g", value) : "—";
    }

    private static String percent(double fraction) {
        return String.format(Locale.FRANCE, "%.2f %%", fraction * 100);
    }
}
