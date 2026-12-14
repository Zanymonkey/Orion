package org.orion.radar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Locale;

public final class PositionsActivity extends Activity {
    private PositionBook book;
    private LinearLayout saved;
    private EditText symbol, currency, quantity, entry, stop, target;
    private TextView status;
    private PositionBook.Asset importedAsset;
    private PositionBook.Quote importedQuote;

    static Intent forTwse(Context context, TwseDailyQuote quote, String hash) {
        if (!quote.canAssociate(LocalDate.now(java.time.ZoneId.of("Asia/Taipei"))) || !hash.matches("[0-9a-f]{64}"))
            throw new IllegalArgumentException("Clôture TWSE non récente ou provenance invalide.");
        return new Intent(context, PositionsActivity.class).putExtra("symbol", "XTAI:" + quote.code())
                .putExtra("currency", "TWD").putExtra("twseClose", quote.close().toPlainString())
                .putExtra("date", quote.session().toString()).putExtra("source", TwseDailyQuote.POSITION_SOURCE)
                .putExtra("sha256", hash);
    }

    static Intent forHistory(Context context, PriceHistory history) {
        PriceResearch.Bar last = history.bars().get(history.bars().size() - 1);
        return new Intent(context, PositionsActivity.class).putExtra("symbol", history.symbol())
                .putExtra("currency", history.currency()).putExtra("close", last.close())
                .putExtra("date", last.date().toString()).putExtra("source", history.source())
                .putExtra("sha256", history.sha256());
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        book = new PositionBook(this);
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);
        TextView heading = new TextView(this);
        heading.setText("Positions longues locales");
        heading.setTextSize(24);
        content.addView(heading);
        TextView details = new TextView(this);
        details.setText("Une position agrégée par titre et devise. Après un import OHLC ou une lecture TWSE, associez la clôture "
                + "si le titre, la devise et la base de prix correspondent. Calcul hors frais et fiscalité.");
        content.addView(details);
        symbol = field(content, "Place et symbole, ex. XPAR:AI", false, 49);
        currency = field(content, "Devise, ex. EUR", false, 3);
        quantity = field(content, "Quantité", true, 26);
        entry = field(content, "Prix moyen d’entrée", true, 26);
        stop = field(content, "Prix stop", true, 26);
        target = field(content, "Prix objectif", true, 26);
        Button save = new Button(this);
        save.setText("Enregistrer la position");
        save.setOnClickListener(v -> save());
        content.addView(save);
        Button backup = new Button(this);
        backup.setText("Sauvegarde chiffrée des positions");
        backup.setOnClickListener(v -> startActivity(new Intent(this, PositionsBackupActivity.class)));
        content.addView(backup);
        status = new TextView(this);
        content.addView(status);
        saved = new LinearLayout(this);
        saved.setOrientation(LinearLayout.VERTICAL);
        content.addView(saved);
        scroll.addView(content);
        setContentView(scroll);
        readImport();
    }

    @Override protected void onResume() {
        super.onResume();
        renderPositions();
    }

    private EditText field(LinearLayout content, String hint, boolean numeric, int limit) {
        EditText field = new EditText(this);
        field.setSingleLine();
        field.setHint(hint);
        if (numeric) field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        field.setFilters(new InputFilter[] { new InputFilter.LengthFilter(limit) });
        content.addView(field);
        return field;
    }

    private void readImport() {
        Intent intent = getIntent();
        if (!intent.hasExtra("sha256")) return;
        try {
            PositionBook.Asset candidate = new PositionBook.Asset(
                    intent.getStringExtra("symbol").trim().toUpperCase(Locale.ROOT), intent.getStringExtra("currency"));
            boolean twse = intent.hasExtra("twseClose");
            BigDecimal close = twse ? PositionBook.decimal(intent.getStringExtra("twseClose"))
                    : BigDecimal.valueOf(intent.getDoubleExtra("close", 0));
            PositionBook.Quote quote = new PositionBook.Quote(close,
                    LocalDate.parse(intent.getStringExtra("date")), intent.getStringExtra("source"),
                    intent.getStringExtra("sha256"));
            if (twse && (!candidate.equals(new PositionBook.Asset("XTAI:2330", "TWD"))
                    || !quote.isTwse() || !TwseDailyQuote.recent(quote.date(), LocalDate.now(java.time.ZoneId.of("Asia/Taipei"))))) {
                status.setText("Clôture TWSE non récente ou identité incompatible.");
                return;
            }
            if (quote.date().isAfter(today())) {
                status.setText("Clôture future. Association refusée.");
                return;
            }
            importedAsset = candidate;
            importedQuote = quote;
            PositionBook.Position old = book.get(candidate.key());
            if (old == null) {
                symbol.setText(candidate.symbol());
                currency.setText(candidate.currency());
            } else {
                populate(old);
            }
            status.setText(candidate.key() + " · Clôture du " + quote.date() + " · " + quote.source()
                    + "\nL’enregistrement associera cette clôture à ce titre uniquement.");
        } catch (IllegalArgumentException | JSONException e) {
            status.setText("Association impossible. Le fichier OHLC doit identifier le titre au format PLACE:SYMBOLE.");
        }
    }

    private void save() {
        try {
            PositionBook.Asset asset = new PositionBook.Asset(symbol.getText().toString().trim().toUpperCase(Locale.ROOT),
                    currency.getText().toString().trim().toUpperCase(Locale.ROOT));
            PositionBook.Position old = book.get(asset.key());
            PositionBook.Quote mark = old == null ? null : old.quote();
            if (asset.equals(importedAsset)) {
                if (importedQuote.isTwse() && !TwseDailyQuote.recent(importedQuote.date(), LocalDate.now(java.time.ZoneId.of("Asia/Taipei")))) {
                    status.setText("Clôture TWSE devenue ancienne. Relire la séance.");
                    return;
                }
                if (mark != null && importedQuote.date().isBefore(mark.date())) {
                    status.setText("Une clôture plus récente est déjà associée à ce titre.");
                    return;
                }
                mark = importedQuote;
            }
            PositionBook.Position position = new PositionBook.Position(asset, amount(quantity), amount(entry),
                    amount(stop), amount(target), mark);
            if (!book.save(position)) {
                status.setText("Échec de l’enregistrement local.");
                return;
            }
            status.setText("Position enregistrée.");
            renderPositions();
            OrionWidget.renderAll(this);
        } catch (IllegalArgumentException e) {
            status.setText(e.getMessage());
        } catch (JSONException e) {
            status.setText("Position locale illisible.");
        }
    }

    private void populate(PositionBook.Position position) {
        symbol.setText(position.asset().symbol());
        currency.setText(position.asset().currency());
        quantity.setText(position.quantity().toPlainString());
        entry.setText(position.entry().toPlainString());
        stop.setText(position.stop().toPlainString());
        target.setText(position.target().toPlainString());
    }

    private void renderPositions() {
        saved.removeAllViews();
        for (String key : book.keys()) {
            try {
                PositionBook.Position position = book.get(key);
                if (position == null) continue;
                TextView text = new TextView(this);
                text.setText(snapshot(position));
                text.setTextIsSelectable(true);
                saved.addView(text);
                Button edit = new Button(this);
                edit.setText("Modifier " + key);
                edit.setOnClickListener(v -> populate(position));
                saved.addView(edit);
                Button remove = new Button(this);
                remove.setText("Supprimer " + key);
                remove.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage("Supprimer la position locale " + key + " ?")
                        .setNegativeButton("Annuler", null).setPositiveButton("Supprimer", (dialog, which) -> {
                            if (book.remove(key)) {
                                renderPositions();
                                OrionWidget.renderAll(this);
                            }
                            else status.setText("Échec de la suppression locale.");
                        }).show());
                saved.addView(remove);
            } catch (JSONException | IllegalArgumentException e) {
                status.setText("Une position locale est illisible.");
            }
        }
    }

    private static String snapshot(PositionBook.Position position) {
        String text = position.asset().key() + " · " + position.quantity().toPlainString() + " unités"
                + "\nEntrée " + position.entry().toPlainString() + " · Stop " + position.stop().toPlainString()
                + " · Objectif " + position.target().toPlainString() + "\n" + position.status(today());
        PositionBook.Quote quote = position.quote();
        if (quote == null) return text;
        return text + "\nClôture " + quote.close().toPlainString() + " · " + quote.date()
                + "\nP/L à cette clôture : " + position.unrealized().setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
                + " " + position.asset().currency() + "\nSource déclarée : " + quote.source() + "\nSHA-256 : " + quote.sha256();
    }

    private static BigDecimal amount(EditText field) { return PositionBook.decimal(field.getText().toString()); }
    private static LocalDate today() { return LocalDate.now(ZoneOffset.UTC); }
}
