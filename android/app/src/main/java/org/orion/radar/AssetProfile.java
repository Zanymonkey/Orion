package org.orion.radar;

import android.app.AlertDialog;
import android.content.Context;
import android.text.InputFilter;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Display-only metadata. It never establishes a price unit, trading permission or listing identity. */
record AssetProfile(String name, String kind, String sector, String region) {
    // Official TWSE company/industry profiles, e.g. https://www.twse.com.tw/pdf/en/2330_en.pdf
    // Also https://www.twse.com.tw/pdf/en/2317_en.pdf and https://www.twse.com.tw/pdf/en/2454_en.pdf
    static AssetProfile listed(String symbol) {
        return switch (symbol) {
            case "XTAI:2330" -> new AssetProfile("TSMC", "Action", "Semi-conducteurs", "Asie · Taïwan");
            case "XTAI:2317" -> new AssetProfile("Hon Hai", "Action", "Électronique", "Asie · Taïwan");
            case "XTAI:2454" -> new AssetProfile("MediaTek", "Action", "Semi-conducteurs", "Asie · Taïwan");
            default -> null;
        };
    }

    private static String field(Object raw) {
        return raw instanceof String s ? WidgetStatus.clean(s, 42) : "";
    }

    static void identify(LinearLayout card, String symbol, String currency) {
        Context c = card.getContext();
        AssetProfile known = listed(symbol);
        String key = symbol + " " + currency;
        TextView title = OrionUi.add(card, OrionUi.text(c, "", 23, OrionUi.WHITE, true), 10);
        TextView metadata = OrionUi.add(card, OrionUi.text(c, "", 14, OrionUi.SOFT, false), 5);
        if (known != null) {
            title.setText(known.name() + "  ·  " + symbol);
            metadata.setText(known.kind() + "  /  " + known.sector() + "  /  " + known.region());
            return;
        }
        // Never auto-save a search, a symbol from a file, or portfolio contents.
        // An explicit choice saves only these user labels, under the exact key.
        var prefs = c.getSharedPreferences("private_asset_labels", Context.MODE_PRIVATE);
        String[] hints = {"Nom", "Type d’actif", "Secteur", "Région"};
        Runnable render = () -> {
            String[] values = read(prefs, key);
            var company = LocalAssetRegistry.companyFor(symbol);
            boolean hasPersonalLabels = java.util.Arrays.stream(values).anyMatch(value -> !value.isEmpty());
            if (company != null && !hasPersonalLabels) {
                var today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Taipei"));
                boolean fresh = TwseCompanyRegistry.fresh(company, today);
                String sector = TwseCompanyRegistry.sector(company);
                String declaredSector = !fresh ? "Secteur non confirmé"
                        : sector.isEmpty() ? "Secteur inconnu" : sector + " (décl.)";
                title.setText(fresh ? WidgetStatus.clean(company.name(), 24) + " · " + symbol
                        : symbol + " · Nom inconnu");
                metadata.setText("Type ? / " + declaredSector + "\n" + TwseCompanyRegistry.marketLabel(company) + " · Registre déclaré " + company.reportDate());
                metadata.setTextColor(OrionUi.MINT);
                return;
            }
            title.setText(values[0].isEmpty() ? symbol + " · Nom inconnu" : values[0] + "  ·  " + symbol);
            java.util.List<String> labels = new java.util.ArrayList<>();
            for (int i = 1; i < values.length; i++) labels.add(values[i].isEmpty() ? hints[i] + " ?" : values[i]);
            metadata.setText(values[1].isEmpty() && values[2].isEmpty() && values[3].isEmpty()
                    ? "Type, secteur et région inconnus · Préciser"
                    : String.join("  /  ", labels) + "   ·   Modifier");
            metadata.setTextColor(OrionUi.MINT);
        };
        render.run();
        metadata.setMinimumHeight(OrionUi.dp(c, 48));
        metadata.setGravity(android.view.Gravity.CENTER_VERTICAL);
        metadata.setBackground(OrionUi.tap(c, 0, 10, 0));
        metadata.setOnClickListener(v -> {
            LinearLayout rows = OrionUi.box(c, false);
            OrionUi.pad(rows, 20, 10);
            ScrollView scroll = new ScrollView(c);
            scroll.addView(rows);
            String[] values = read(prefs, key);
            EditText[] fields = new EditText[hints.length];
            for (int i = 0; i < fields.length; i++) {
                EditText f = fields[i] = OrionUi.add(rows, new EditText(c), 6);
                f.setHint(hints[i]);
                f.setSingleLine();
                f.setFilters(new InputFilter[]{new InputFilter.LengthFilter(42)});
                f.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
                f.setImeOptions(f.getImeOptions() | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
                f.setSaveEnabled(false);
                f.setText(values[i]);
                OrionUi.input(f);
            }
            var company = LocalAssetRegistry.companyFor(symbol);
            if (company != null) OrionUi.add(rows, OrionUi.text(c,
                    "Nom déclaré : " + company.name() + "\n" + TwseCompanyRegistry.describe(company,
                    java.time.LocalDate.now(java.time.ZoneId.of("Asia/Taipei")))
                    + "\nIdentité du titre et devise non attestées. Les étiquettes personnelles restent prioritaires.",
                    14, OrionUi.SOFT, false), 10);
            OrionUi.add(rows, OrionUi.text(c, "Étiquettes personnelles sur cet appareil, hors sauvegarde des positions. Sans effet sur les calculs.", 14, OrionUi.SOFT, false), 10);
            new AlertDialog.Builder(c).setTitle(key).setView(scroll).setNegativeButton("Annuler", null)
                    .setNeutralButton("Effacer", (dialog, id) -> {
                        var edit = prefs.edit();
                        for (int i = 0; i < fields.length; i++) edit.remove(i + "/" + key);
                        edit.apply();
                        render.run();
                    }).setPositiveButton("Enregistrer", (dialog, id) -> {
                        var edit = prefs.edit();
                        for (int i = 0; i < fields.length; i++) {
                            String value = field(fields[i].getText().toString());
                            if (value.isEmpty()) edit.remove(i + "/" + key);
                            else edit.putString(i + "/" + key, value);
                        }
                        edit.apply();
                        render.run();
                    }).show();
        });
    }

    private static String[] read(android.content.SharedPreferences prefs, String key) {
        String[] values = new String[4];
        var snapshot = prefs.getAll();
        for (int i = 0; i < values.length; i++) values[i] = field(snapshot.get(i + "/" + key));
        return values;
    }
}
