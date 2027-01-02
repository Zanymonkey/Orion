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
import java.time.Instant;
import java.util.Locale;

public final class PositionsActivity extends Activity {
    private PositionBook book;
    private LinearLayout saved;
    private LinearLayout editor;
    private Button editPosition;
    private EditText symbol, currency, quantity, entry, stop, target;
    private TextView status;
    private PositionBook.Asset importedAsset;
    private PositionBook.Quote importedQuote;
    private boolean importConsumed;
    private static final String IMPORT_CONSUMED = "position_import_consumed";
    private final java.util.concurrent.ExecutorService quoteWorker =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private boolean refreshing;
    private boolean positionsVisible;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener archiveChanges =
            (prefs, key) -> {
                // PositionBook checks the history, the manual primary copy and the
                // automatic conflict copy. Every one can invalidate a displayed threshold.
                if (positionsVisible && (key == null || key.equals("history:2330")
                        || key.equals("2330") || key.equals(TwseQuoteCache.POSITION_REVIEW_COPY)))
                    renderPositions();
            };
    private LocalDate renderedUtcDay, renderedTaipeiDay;
    private final android.os.Handler positionUi = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable positionClockTick = new Runnable() {
        @Override public void run() {
            if (!positionsVisible) return;
            refreshPositionClock(Instant.now());
            positionUi.postDelayed(this, 60_000);
        }
    };
    static final String TWSE_REFRESH_LABEL = "Actualiser cette clôture officielle TWSE";

    private static final String PILOT_SELECTION = "orion_position_pilot_selection";

    static Intent forPilotSelection(Context context, String key) {
        if (HistorySelection.pilotCurrency(key).isEmpty())
            throw new IllegalArgumentException("Cotation pilote inconnue.");
        return new Intent(context, PositionsActivity.class).putExtra(PILOT_SELECTION, key);
    }

    static Intent forTwse(Context context, TwseDailyQuote quote, String hash) {
        if (!quote.canAssociate(TwseDailyQuote.marketDate(Instant.now())) || !hash.matches("[0-9a-f]{64}"))
            throw new IllegalArgumentException("Clôture TWSE non récente ou provenance invalide.");
        return new Intent(context, PositionsActivity.class).putExtra("symbol", "XTAI:" + quote.code())
                .putExtra("currency", "TWD").putExtra("twseClose", quote.close().toPlainString())
                .putExtra("twseComparison", quote.comparison().name())
                .putExtra("date", quote.session().toString()).putExtra("source", TwseDailyQuote.POSITION_SOURCE)
                .putExtra("sha256", hash);
    }

    static Intent forHistory(Context context, PriceHistory history) {
        if (!history.canAssociatePosition()) throw new IllegalArgumentException("Clôture brute documentée et identifiant de position compatibles requis.");
        PriceResearch.Bar last = history.bars().get(history.bars().size() - 1);
        return new Intent(context, PositionsActivity.class).putExtra("symbol", history.symbol())
                .putExtra("currency", history.currency()).putExtra("close", last.close()).putExtra("rawHistory", true)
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
        heading.setText("Mes positions");
        OrionUi.type(heading, 24, OrionUi.WHITE, true);
        content.addView(heading);
        status = new TextView(this);
        OrionUi.note(status);
        content.addView(status);
        editPosition = OrionUi.button(this, "Ajouter une position");
        content.addView(editPosition);
        editor = OrionUi.add(content, OrionUi.box(this, false), 0);
        boolean adding = book.keys().isEmpty() || getIntent().hasExtra("sha256") || getIntent().hasExtra(PILOT_SELECTION);
        editor.setVisibility(adding ? android.view.View.VISIBLE : android.view.View.GONE);
        editPosition.setText(adding ? "Masquer la saisie" : "Saisir une position");
        editPosition.setOnClickListener(v -> {
            boolean show = editor.getVisibility() != android.view.View.VISIBLE;
            editor.setVisibility(show ? android.view.View.VISIBLE : android.view.View.GONE);
            editPosition.setText(show ? "Masquer la saisie" : "Saisir une position");
        });
        OrionUi.add(editor, OrionUi.text(this, "Une position par titre et devise. Hors frais et fiscalité. Utilise un clavier de confiance.", 14, OrionUi.SOFT, false), 10);
        symbol = field(editor, "Place et symbole, ex. XPAR:AI", false, 49);
        currency = field(editor, "Devise, ex. EUR", false, 3);
        quantity = field(editor, "Quantité", true, 26);
        entry = field(editor, "Prix moyen d’entrée", true, 26);
        stop = field(editor, "Prix stop", true, 26);
        target = field(editor, "Prix objectif", true, 26);
        Button save = OrionUi.button(this, "Enregistrer la position");
        save.setOnClickListener(v -> save());
        OrionUi.primary(save);
        editor.addView(save);
        Button backup = OrionUi.button(this, "Sauvegarde chiffrée des positions");
        backup.setOnClickListener(v -> startActivity(new Intent(this, PositionsBackupActivity.class)));

        saved = new LinearLayout(this);
        saved.setOrientation(LinearLayout.VERTICAL);
        content.addView(saved);
        content.addView(backup);
        LinearLayout notices = OrionUi.fold(content, "Suivi des séances TWSE");
        android.widget.CheckBox reviewNotice = new android.widget.CheckBox(this);
        reviewNotice.setText(PositionSessionNotice.LABEL);
        reviewNotice.setChecked(PositionSessionNotice.enabled(this));
        notices.addView(reviewNotice);
        TextView reviewState = new TextView(this);
        reviewState.setText(PositionSessionNotice.status(this));
        notices.addView(reviewState);
        TextView reviewHelp = new TextView(this);
        reviewHelp.setText("Option distincte, désactivée par défaut. Pour TSMC avec clôture officielle associée, "
                + "la collecte TWSE déjà autorisée peut indiquer une nouvelle séance à contrôler, à partir du lendemain. "
                + "Active aussi la collecte descriptive dans les réglages ; aucune nouvelle fréquence, aucun prix ou seuil "
                + "dans la notification, aucune donnée privée transmise. Android peut différer la collecte. "
                + "Si les notifications sont bloquées, utilise les réglages Android et consulte Positions.");
        OrionUi.note(reviewHelp);
        notices.addView(reviewHelp);
        reviewNotice.setOnClickListener(v -> {
            boolean ok = reviewNotice.isChecked() ? PositionSessionNotice.enable(this, Instant.now())
                    : PositionSessionNotice.disable(this);
            reviewNotice.setChecked(PositionSessionNotice.enabled(this));
            reviewState.setText(PositionSessionNotice.status(this));
            if (!ok) android.widget.Toast.makeText(this, "Réglage non confirmé.", android.widget.Toast.LENGTH_LONG).show();
        });
        scroll.addView(content);
        OrionUi.install(this, scroll);
        importConsumed = state != null && state.getBoolean(IMPORT_CONSUMED);
        if (getIntent().hasExtra("sha256") && !importConsumed) readImport();
        else readPilotSelection();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean(IMPORT_CONSUMED, importConsumed);
    }

    // An explicit association is a one-shot action, not an override on later edits.
    private void discardImport() {
        importedAsset = null;
        importedQuote = null;
        importConsumed = true;
    }

    private void readPilotSelection() {
        String key = getIntent().getStringExtra(PILOT_SELECTION);
        if (key == null) return;
        String unit = HistorySelection.pilotCurrency(key);
        if (unit.isEmpty()) {
            status.setText("Cotation pilote inconnue. Aucune position modifiée.");
            return;
        }
        try {
            PositionBook.Asset asset = new PositionBook.Asset(key, unit);
            PositionBook.Position old = book.get(asset.key());
            if (old == null) {
                symbol.setText(asset.symbol());
                currency.setText(asset.currency());
            } else populate(old);
            status.setText(asset.key() + " · " + (old == null
                    ? "Saisissez vos quantités et seuils réels."
                    : "Position existante chargée pour modification.")
                    + "\nAucune nouvelle clôture associée. Aucun enregistrement ni surveillance automatique.");
        } catch (IllegalArgumentException | JSONException e) {
            status.setText("Position locale illisible. Aucune position modifiée.");
        }
    }

    @Override protected void onResume() {
        super.onResume();
        positionsVisible = true;
        TwseQuoteActivity.cachePrefs(this).registerOnSharedPreferenceChangeListener(archiveChanges);
        renderPositions();
        positionUi.removeCallbacks(positionClockTick);
        positionUi.postDelayed(positionClockTick, 60_000);
    }

    @Override protected void onPause() {
        positionsVisible = false;
        TwseQuoteActivity.cachePrefs(this).unregisterOnSharedPreferenceChangeListener(archiveChanges);
        positionUi.removeCallbacks(positionClockTick);
        super.onPause();
    }

    // Position validity uses either UTC or Taipei civil days; no network or writes here.
    void refreshPositionClock(Instant now) {
        if (!now.atZone(java.time.ZoneOffset.UTC).toLocalDate().equals(renderedUtcDay)
                || !TwseDailyQuote.marketDate(now).equals(renderedTaipeiDay)) renderPositionsAt(now);
    }

    private EditText field(LinearLayout content, String hint, boolean numeric, int limit) {
        EditText field = new EditText(this);
        field.setSingleLine();
        field.setHint(hint);
        if (numeric) field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        // Holdings, quantities and thresholds are private, including on activity recreation.
        field.setSaveEnabled(false);
        field.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setImeOptions(field.getImeOptions() | android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        field.setFilters(new InputFilter[] { new InputFilter.LengthFilter(limit) });
        OrionUi.input(field);
        OrionUi.add(content, field, 8);
        return field;
    }

    private void readImport() {
        Intent intent = getIntent();
        if (!intent.hasExtra("sha256")) return;
        try {
            PositionBook.Asset candidate = new PositionBook.Asset(
                    HistorySelection.positionSymbol(intent.getStringExtra("symbol")), intent.getStringExtra("currency"));
            String currencyBlock = HistorySelection.positionCurrencyBlock(candidate.symbol(), candidate.currency());
            if (currencyBlock != null) {
                status.setText(currencyBlock + " Association refusée.");
                return;
            }
            boolean twse = intent.hasExtra("twseClose");
            if (!twse && (!intent.getBooleanExtra("rawHistory", false)
                    || TwseDailyQuote.POSITION_SOURCE.equals(intent.getStringExtra("source")))) {
                status.setText("Clôture brute documentée requise. Position inchangée.");
                return;
            }
            BigDecimal close = twse ? PositionBook.decimal(intent.getStringExtra("twseClose"))
                    : BigDecimal.valueOf(intent.getDoubleExtra("close", 0));
            PositionBook.Quote quote = new PositionBook.Quote(close,
                    LocalDate.parse(intent.getStringExtra("date")), intent.getStringExtra("source"),
                    intent.getStringExtra("sha256"), TwseDailyQuote.ComparisonHint.stored(
                            twse ? intent.getStringExtra("twseComparison") : null), !twse);
            Instant now = Instant.now();
            if (twse && (!candidate.equals(new PositionBook.Asset("XTAI:2330", "TWD"))
                    || !quote.isTwse() || !quote.fresh(now))) {
                status.setText("Clôture TWSE non récente ou identité incompatible.");
                return;
            }
            if (!quote.historical(now)) {
                status.setText("Date de clôture future ou invalide. Association refusée.");
                return;
            }
            PositionBook.Position old = book.get(candidate.key());
            importedAsset = candidate;
            importedQuote = quote;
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
            PositionBook.Asset asset = new PositionBook.Asset(HistorySelection.positionSymbol(symbol.getText().toString()),
                    currency.getText().toString().trim().toUpperCase(Locale.ROOT));
            PositionBook.Position old = book.get(asset.key());
            String currencyBlock = HistorySelection.positionCurrencyBlock(asset.symbol(), asset.currency());
            if (old == null && currencyBlock != null) {
                status.setText(currencyBlock + " Nouvelle position refusée.");
                return;
            }
            PositionBook.Quote mark = old == null ? null : old.quote();
            if (asset.equals(importedAsset)) {
                Instant now = Instant.now();
                if (!importedQuote.historical(now)) {
                    status.setText("Date de clôture future ou invalide. Position inchangée.");
                    return;
                }
                if (importedQuote.isTwse() && !importedQuote.fresh(now)) {
                    status.setText("Clôture TWSE devenue ancienne. Relire la séance.");
                    return;
                }
                if (mark != null && importedQuote.date().isBefore(mark.date())) {
                    status.setText("Une clôture plus récente est déjà associée à ce titre.");
                    return;
                }
                mark = importedQuote;
            }
            BigDecimal newEntry = amount(entry), newStop = amount(stop), newTarget = amount(target);
            LocalDate basis = old != null && java.util.Objects.equals(mark, old.quote())
                    && newEntry.compareTo(old.entry()) == 0 && newStop.compareTo(old.stop()) == 0
                    && newTarget.compareTo(old.target()) == 0 ? old.twseBasisSession() : null;
            PositionBook.Position position = new PositionBook.Position(asset, amount(quantity), newEntry,
                    newStop, newTarget, mark, basis);
            if (!book.save(position)) {
                status.setText("Échec de l’enregistrement local.");
                return;
            }
            discardImport();
            status.setText(currencyBlock == null ? "Position enregistrée."
                    : "Position existante conservée. " + currencyBlock + " Aucun constat de seuil.");
            if (currencyBlock == null) {
                editor.setVisibility(android.view.View.GONE);
                editPosition.setText("Saisir une position");
                if (editor.getParent().getParent() instanceof ScrollView owner) owner.scrollTo(0, 0);
            }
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
        renderPositionsAt(Instant.now());
    }

    private void renderPositionsAt(Instant now) {
        renderedUtcDay = now.atZone(java.time.ZoneOffset.UTC).toLocalDate();
        renderedTaipeiDay = TwseDailyQuote.marketDate(now);
        saved.removeAllViews();
        for (String key : book.keys()) {
            try {
                PositionBook.Position position = book.get(key);
                if (position == null) continue;
                TextView text = new TextView(this);
                String review = book.sessionReview(position, now);
                text.setText(snapshot(position, now, review));
                text.setTextIsSelectable(true);
                LinearLayout card = InvestmentCard.position(saved, position, now, review);
                LinearLayout detail = OrionUi.fold(card, "Détail de la position");
                detail.addView(text);
                if (PositionBook.eligibleTwseRefresh(position)) {
                    Button refresh = OrionUi.button(this, TWSE_REFRESH_LABEL);
                    refresh.setEnabled(!refreshing);
                    refresh.setOnClickListener(v -> new AlertDialog.Builder(this)
                            .setTitle("Confirmer l’actualisation")
                            .setMessage("La nouvelle clôture TSMC sera en TWD non ajustés. La quantité, l’entrée et les seuils ne changeront pas. Le P/L et les constats de seuil exigent une confirmation distincte pour la nouvelle séance.")
                            .setNegativeButton("Annuler", null)
                            .setPositiveButton("Actualiser", (dialog, which) -> refreshTwse(position))
                            .show());
                    saved.addView(refresh);
                    if (review == null && position.canConfirmTwseBasis(now)) {
                        Button basis = OrionUi.button(this, "Confirmer la base des seuils TWSE");
                        basis.setOnClickListener(v -> showTwseBasisConfirmation(position));
                        saved.addView(basis);
                    }
                }
                Button edit = OrionUi.button(this, "Modifier " + key);
                edit.setOnClickListener(v -> {
                    boolean pending = importedQuote != null;
                    discardImport();
                    populate(position);
                    editor.setVisibility(android.view.View.VISIBLE);
                    editPosition.setText("Masquer la saisie");
                    editor.requestFocus();
                    if (editor.getParent().getParent() instanceof ScrollView owner) owner.smoothScrollTo(0, 0);
                    if (pending) status.setText("Association en attente annulée. Position existante chargée.");
                });
                saved.addView(edit);
                Button remove = OrionUi.button(this, "Supprimer " + key);
                remove.setOnClickListener(v -> new AlertDialog.Builder(this).setMessage("Supprimer la position locale " + key + " ?")
                        .setNegativeButton("Annuler", null).setPositiveButton("Supprimer", (dialog, which) -> {
                            if (book.remove(key)) {
                                renderPositions();
                                OrionWidget.renderAll(this);
                            }
                            else status.setText("Échec de la suppression locale.");
                        }).show());
                detail.addView(remove);
            } catch (JSONException | IllegalArgumentException e) {
                status.setText("Une position locale est illisible.");
            }
        }
    }

    AlertDialog showTwseBasisConfirmation(PositionBook.Position position) {
        return new AlertDialog.Builder(this)
                .setTitle("Confirmer la base des seuils ?")
                .setMessage("Confirmer que le prix d’entrée, le stop et l’objectif sont sur la même base TWD non ajustée que la clôture du "
                        + position.quote().date() + ", après vérification des opérations sur titres. Ne modifie aucun seuil et n’active pas de surveillance.")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Confirmer", (dialog, which) -> confirmTwseBasis(position))
                .show();
    }

    private void confirmTwseBasis(PositionBook.Position position) {
        try {
            if (book.confirmTwseBasis(position, Instant.now())) {
                status.setText("Base des seuils confirmée pour cette séance. Aucune surveillance automatique activée.");
                OrionWidget.renderAll(this);
            } else status.setText("Position ou séance incompatible. Confirmation non enregistrée.");
        } catch (JSONException | IllegalArgumentException e) {
            status.setText("Confirmation non enregistrée. Vérifier la position locale.");
        }
        renderPositions();
    }

    private void refreshTwse(PositionBook.Position expected) {
        if (refreshing) return;
        refreshing = true;
        status.setText("Lecture de la dernière séance TWSE…");
        renderPositions();
        quoteWorker.execute(() -> {
            TwseDailyQuote quote = null;
            String hash = "";
            try {
                // One request to the licensed primary dataset only. No fallback for positions.
                TwseQuoteActivity.Csv csv = TwseQuoteActivity.fetch(TwseDailyQuote.URL, true);
                quote = TwseDailyQuote.lookup(new java.io.StringReader(csv.text()), "2330",
                        TwseDailyQuote.marketDate(Instant.now()));
                hash = csv.hash();
            } catch (Exception ignored) { /* keep previous local value; never expose response contents */ }
            TwseDailyQuote received = quote;
            String fingerprint = hash;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                refreshing = false;
                try {
                    if (received == null) status.setText("Source TWSE indisponible. Clôture précédente conservée.");
                    else if (book.refreshTwse(expected, received, fingerprint, Instant.now())) {
                        status.setText("Clôture officielle actualisée : " + received.session());
                        OrionWidget.renderAll(this);
                    } else status.setText("Aucune nouvelle séance compatible ou position modifiée. Clôture précédente conservée.");
                } catch (JSONException | IllegalArgumentException e) {
                    status.setText("Actualisation refusée. Vérifier la position locale.");
                }
                renderPositions();
            });
        });
    }

    @Override protected void onDestroy() {
        quoteWorker.shutdownNow();
        super.onDestroy();
    }

    private static String snapshot(PositionBook.Position position, Instant now, String review) {
        String text = position.asset().key() + " · " + position.quantity().toPlainString() + " unités"
                + "\nEntrée " + position.entry().toPlainString() + " · Stop " + position.stop().toPlainString()
                + " · Objectif " + position.target().toPlainString() + "\n"
                + (review == null ? position.status(now) : review + " Aucun constat de seuil.");
        PositionBook.Quote quote = position.quote();
        if (quote == null) return text;
        BigDecimal pnl = review == null ? position.unrealized(now) : null;
        return text + "\nClôture " + quote.close().toPlainString() + " · " + quote.date()
                + (pnl == null ? "\nP/L non affiché."
                    : "\nP/L à cette clôture : " + pnl.setScale(4, RoundingMode.HALF_UP)
                        .stripTrailingZeros().toPlainString() + " " + position.asset().currency())
                + (position.twseBasisSession() == null ? "" : "\nDernière confirmation de la base : séance " + position.twseBasisSession())
                + "\nSource déclarée : " + quote.source() + "\nSHA-256 : " + quote.sha256();
    }

    private static BigDecimal amount(EditText field) { return PositionBook.decimal(field.getText().toString()); }
}
