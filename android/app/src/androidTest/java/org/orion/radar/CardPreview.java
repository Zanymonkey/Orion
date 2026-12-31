package org.orion.radar;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.LinearLayout;
import java.io.File;
import java.io.FileOutputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import static org.orion.radar.OrionUi.*;

/** Only used in a fresh preview emulator. The rendered cards are entirely synthetic. */
final class CardPreview {
    private CardPreview() {}

    static void export(Context host) throws Exception {
        SharedPreferences fixture = host.getSharedPreferences("card_preview_synthetic", Context.MODE_PRIVATE);
        Context c = new ContextWrapper(host) {
            @Override public SharedPreferences getSharedPreferences(String name, int mode) {
                if (!name.equals("private_asset_labels")) throw new AssertionError("Unexpected store");
                return fixture;
            }
        };
        try {
            SharedPreferences.Editor edit = fixture.edit().clear();
            String[] a = {"Aurore", "Action", "Énergie solaire", "Europe"};
            String[] b = {"Nova", "Action", "Matériaux", "Amérique du Nord"};
            for (int i = 0; i < a.length; i++) {
                edit.putString(i + "/TEST:AUR EUR", a[i]);
                edit.putString(i + "/TEST:NOV EUR", b[i]);
            }
            edit.apply();
            LinearLayout gallery = box(c, true);
            gallery.setGravity(android.view.Gravity.TOP);
            gallery.setBackgroundColor(INK);
            String[] names = {"Analyse", "Mes positions", "Alertes"};
            LinearLayout[] columns = new LinearLayout[3];
            for (int i = 0; i < 3; i++) {
                LinearLayout col = box(c, false);
                columns[i] = col;
                col.setBackgroundColor(INK);
                pad(col, 15, 20);
                gallery.addView(col, dp(c, 394), WRAP);
                add(col, text(c, "ORION   /   DONNÉES FICTIVES", 12, MINT, true), 0).setLetterSpacing(.10f);
                add(col, text(c, names[i], 26, WHITE, true), 8);
            }
            LocalDate day = LocalDate.of(2026, 12, 21);
            Instant now = Instant.parse("2026-12-21T14:00:00Z");
            var history = CardCheck.history(day, true);
            InvestmentCard.analysis(columns[0], history, PriceResearch.analyze(history.bars()), day, "Aucune position locale pour ce code et cette devise");
            var card = InvestmentCard.position(columns[1], CardCheck.position(day, 94), now, null);
            fold(card, "Détail de la position");
            var article = new PublicAlertInbox.Entry("fixture", now, "medium",
                    "Le fonds réduit ses frais, mais reste concentré sur cinq entreprises", "",
                    List.of("TEST:ETF"), List.of(), new PublicAlertInbox.Brief("ETF", "Technologie", "Asie",
                    "12 à 24 mois", "La baisse des frais réduit le coût de détention.",
                    "Une baisse des cinq premières valeurs pèserait fortement sur le fonds.", ""));
            LinearLayout event = InvestmentCard.event(columns[2], article);
            fold(event, "Contexte et risques");
            int width = dp(c, 394)*3;
            gallery.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            gallery.layout(0, 0, width, gallery.getMeasuredHeight());
            save(gallery, "ORION-Fiches.png", host);
            for (int i = 0; i < 3; i++) save(columns[i], new String[]{"ORION-Analyse.png","ORION-Suivi.png","ORION-Alerte.png"}[i], host);
        } finally { fixture.edit().clear().apply(); }
    }

    private static void save(View view, String name, Context host) throws Exception {
        float scale = 2f / host.getResources().getDisplayMetrics().density;
        Bitmap image = Bitmap.createBitmap(Math.round(view.getWidth()*scale), Math.round(view.getHeight()*scale), Bitmap.Config.ARGB_8888);
        try (FileOutputStream stream = new FileOutputStream(new File(host.getCacheDir(), name))) {
            Canvas canvas = new Canvas(image);
            canvas.scale(scale, scale);
            view.draw(canvas);
            if (!image.compress(Bitmap.CompressFormat.PNG, 100, stream)) throw new AssertionError("Preview failed");
        } finally { image.recycle(); }
    }
}
