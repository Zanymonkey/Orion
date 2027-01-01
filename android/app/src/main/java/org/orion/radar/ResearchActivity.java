package org.orion.radar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONException;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class ResearchActivity extends Activity {
    private static final int IMPORT_HISTORY = 1;
    private static final int IMPORT_CSV = 2;
    private static final int EXPORT_TWSE = 3;
    private static final String HISTORY_PICKER_PENDING = "history_picker_pending";
    private int historyPickerPending;
    private AlertDialog csvMetadataDialog;

    AlertDialog currentCsvMetadataDialog() { return csvMetadataDialog; }
    private static final long IMPORT_TIMEOUT_MS = 15_000;
    // Process-wide cap: an unresponsive provider can ignore interruption and keep a slot.
    // No queue means a saturated provider cannot accumulate pending imports.
    private static final ThreadPoolExecutor IMPORTS = new ThreadPoolExecutor(0, 2, 20, TimeUnit.SECONDS,
            new SynchronousQueue<>(), task -> {
                Thread thread = new Thread(task, "orion-history");
                thread.setDaemon(true);
                return thread;
            });
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean researchVisible;
    private LocalDate researchUtcDay, researchTaipeiDay;
    private final Runnable researchClockTick = new Runnable() {
        @Override public void run() {
            if (!researchVisible) return;
            refreshResearchClock(Instant.now());
            ui.postDelayed(this, 60_000);
        }
    };
    private static final class ImportRun {
        FutureTask<Void> task;
        Runnable timeout;
    }
    private ImportRun activeImport;
    private Button cancelImport;
    private long consentVersion;
    private Button selectFile;
    private Button selectCsv;
    private Button localTwse;
    private TextView localTwseStatus;
    private String localTwseCode;
    // Only analysis read directly from the retained cache belongs to its erase generation.
    private long localAnalysisRevision = -1;
    private final SharedPreferences.OnSharedPreferenceChangeListener historyChanges = (store, key) -> {
        if (key == null || TwseQuoteActivity.historyKey(localTwseCode).equals(key)) refreshLocalTwse();
        invalidateErasedLocalAnalysis();
    };
    private Button exportTwse;
    private TextView exportStatus;
    private boolean exportPickerPending;
    private long exportPickerRevision = -1;
    private static final class ExportRun {
        FutureTask<Void> task;
        Runnable timeout;
    }
    private ExportRun activeExport;
    static final String EXPORT_TWSE_LABEL = "Exporter les séances TWSE en JSON";
    static final String LOCAL_TWSE_LABEL = "Analyser les séances TWSE conservées";
    static final String TWSE_QUOTE_LABEL = "Ouvrir la cotation officielle TWSE";
    record CsvMetadata(String symbol, String currency, String source, boolean adjusted, boolean declaredRaw) {}
    @FunctionalInterface interface HistoryInput { InputStream open() throws IOException; }
    private TextView result;
    private Button auditToggle;
    private TextView auditDetails;
    static final String AUDIT_LABEL = "Vérifier cette analyse";
    static final String AUDIT_CLOSE = "Replier la vérification";
    private Button assessPosition;
    private PriceHistory importedHistory;
    private PriceResearch.Analysis displayedAnalysis;
    private LinearLayout brief, fullReport;
    private Button reportToggle;
    private Button shareSummary;
    private String widgetSnapshot = "";
    private static final String EXPECTED_SYMBOL = "org.orion.radar.expected_symbol";
    private String expectedSymbol;
    private String expectedCurrency;

    static Intent forPilotSelection(android.content.Context context, String key) {
        String currency = HistorySelection.pilotCurrency(key);
        if (currency.isEmpty()) throw new IllegalArgumentException("Unknown pilot listing");
        return forSelection(context, key);
    }

    static Intent forSelection(android.content.Context context, String key) {
        return new Intent(context, ResearchActivity.class).putExtra(EXPECTED_SYMBOL, key);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        // Only a request code is retained, never a document URI, metadata or result.
        if (state != null) {
            int pending = state.getInt(HISTORY_PICKER_PENDING, 0);
            if (pending == IMPORT_HISTORY || pending == IMPORT_CSV) historyPickerPending = pending;
        }
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);
        TextView heading = new TextView(this);
        heading.setText("Analyse");
        OrionUi.type(heading, 24, OrionUi.WHITE, true);
        content.addView(heading);
        brief = OrionUi.add(content, OrionUi.box(this, false), 0);
        fullReport = OrionUi.box(this, false);
        reportToggle = OrionUi.button(this, "Rapport complet");
        reportToggle.setVisibility(android.view.View.GONE);
        reportToggle.setOnClickListener(v -> {
            if (invalidateErasedLocalAnalysis()) return;
            boolean open = fullReport.getVisibility() == android.view.View.VISIBLE;
            fullReport.setVisibility(open ? android.view.View.GONE : android.view.View.VISIBLE);
            reportToggle.setText(open ? "Rapport complet" : "Masquer le rapport");
        });
        TextView instructions = new TextView(this);
        instructions.setText("Importe un historique autorisé. Le calcul reste sur ce téléphone.");
        OrionUi.note(instructions);
        content.addView(instructions);
        expectedSymbol = getIntent().getStringExtra(EXPECTED_SYMBOL);
        // The known unit belongs to the exact selected listing, not to the navigation route.
        expectedCurrency = HistorySelection.historyCurrency(expectedSymbol);
        if (expectedSymbol != null && !expectedSymbol.isEmpty()) {
            TextView selected = new TextView(this);
            selected.setText("Identité déclarée sélectionnée : " + expectedSymbol
                    + (expectedCurrency.isEmpty() ? "" : "\nDevise requise : " + expectedCurrency)
                    + "\nVérifiez auprès du fournisseur ce titre, sa place et sa devise. Aucun rapprochement automatique entre identifiants différents.");
            content.addView(selected);
        }
        selectFile = OrionUi.button(this, "Importer un historique OHLC");
        selectFile.setOnClickListener(v -> chooseFile(false));
        content.addView(selectFile);
        OrionUi.primary(selectFile);
        selectCsv = OrionUi.button(this, "Importer un CSV de cours");
        selectCsv.setOnClickListener(v -> chooseFile(true));
        content.addView(selectCsv);
        localTwseCode = TwseDailyQuote.codeForRegistryKey(expectedSymbol);
        if (!localTwseCode.isEmpty()) {
            // Exact selected listing only; opening the quote screen performs no fetch.
            // That screen owns all freshness, price-basis and position association checks.
            Button officialQuote = OrionUi.button(this, TWSE_QUOTE_LABEL);
            officialQuote.setOnClickListener(v -> startActivity(TwseQuoteActivity.forPilotSelection(
                    this, "XTAI:" + localTwseCode)));
            content.addView(officialQuote);
            localTwseStatus = new TextView(this);
            content.addView(localTwseStatus);
            localTwse = OrionUi.button(this, LOCAL_TWSE_LABEL);
            localTwse.setEnabled(false);
            localTwse.setOnClickListener(v -> {
                // Recheck because another activity may have erased the cache.
                invalidateErasedLocalAnalysis();
                long revision = TwseQuoteActivity.manualReadRevision();
                if (refreshLocalTwse())
                    readHistory(() -> TwseQuoteActivity.historyInput(
                            this, localTwseCode, TwseDailyQuote.marketDate(java.time.Instant.now())), null,
                            IMPORT_TIMEOUT_MS, revision);
            });
            content.addView(localTwse);
            TextView historyHelp = new TextView(this);
            historyHelp.setText("Au moins 15 séances TWSE conservées par les lectures principales sur cet appareil sont requises. " + ("2454".equals(localTwseCode) ? "MediaTek : lectures manuelles uniquement. " : "La collecte optionnelle peut ajouter des séances en arrière-plan. ")
                    + "Séances manquantes possibles ; aucun rattrapage des lacunes ni série ajustée.");
            content.addView(historyHelp);
            exportTwse = OrionUi.button(this, EXPORT_TWSE_LABEL);
            exportTwse.setEnabled(false);
            exportTwse.setOnClickListener(v -> chooseTwseExport());
            content.addView(exportTwse);
            exportStatus = new TextView(this);
            exportStatus.setText("Export non chiffré des cours publics conservés, sans positions. Choisissez un dossier privé sur cet appareil.");
            content.addView(exportStatus);
        }
        cancelImport = OrionUi.button(this, "Annuler l’import");
        cancelImport.setVisibility(android.view.View.GONE);
        cancelImport.setOnClickListener(v -> cancelImport("Import annulé. Vous pouvez choisir un autre fichier."));
        content.addView(cancelImport);
        assessPosition = OrionUi.button(this, "Associer la clôture à une position");
        assessPosition.setEnabled(false);
        assessPosition.setOnClickListener(v -> {
            if (invalidateErasedLocalAnalysis()) return;
            if (importedHistory != null && importedHistory.canAssociatePosition()) startActivity(PositionsActivity.forHistory(this, importedHistory));
        });
        content.addView(assessPosition);
        LinearLayout widget = OrionUi.fold(content, "Options du widget");
        shareSummary = OrionUi.button(this, "Afficher le résumé de cette analyse dans le widget");
        shareSummary.setEnabled(false);
        shareSummary.setOnClickListener(v -> showShareConfirmation());
        widget.addView(shareSummary);
        Button clearSummary = OrionUi.button(this, "Masquer le résumé Stratégies du widget");
        clearSummary.setOnClickListener(v -> {
            consentVersion++;
            getSharedPreferences(OrionWidget.SETTINGS, MODE_PRIVATE).edit()
                    .remove(StrategyWidgetSummary.KEY).apply();
            OrionWidget.renderAll(this);
            android.widget.Toast.makeText(this, "Résumé masqué", android.widget.Toast.LENGTH_SHORT).show();
        });
        widget.addView(clearSummary);
        TextView summaryHelp = new TextView(this);
        summaryHelp.setText("Partage facultatif d’une analyse ajustée déclarée, au moins 60 séances et clôture récente (7 jours). Le résumé précédent reste affiché jusqu’à remplacement, masquage ou péremption.");
        OrionUi.note(summaryHelp);
        widget.addView(summaryHelp);
        auditToggle = OrionUi.button(this, "");
        auditDetails = new TextView(this);
        auditDetails.setTextIsSelectable(true);
        auditToggle.setOnClickListener(v -> {
            if (invalidateErasedLocalAnalysis()) return;
            boolean open = auditDetails.getVisibility() == android.view.View.VISIBLE;
            auditDetails.setVisibility(open ? android.view.View.GONE : android.view.View.VISIBLE);
            auditToggle.setText(open ? AUDIT_LABEL : AUDIT_CLOSE);
        });
        setAudit(null);
        content.addView(auditToggle, 2);
        content.addView(auditDetails, 3);
        content.addView(reportToggle, 4);
        content.addView(fullReport, 5);
        result = new TextView(this);
        result.setTextIsSelectable(true);
        fullReport.addView(result);
        scroll.addView(content);
        OrionUi.install(this, scroll);
        refreshImportPickers();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt(HISTORY_PICKER_PENDING, historyPickerPending);
    }

    private void refreshImportPickers() {
        boolean enabled = activeImport == null && historyPickerPending == 0
                && csvMetadataDialog == null && !exportPickerPending;
        selectFile.setEnabled(enabled);
        selectCsv.setEnabled(enabled);
    }

    @Override protected void onResume() {
        super.onResume();
        if (localTwse != null) TwseQuoteActivity.cachePrefs(this).registerOnSharedPreferenceChangeListener(historyChanges);
        researchVisible = true;
        researchUtcDay = null;
        researchTaipeiDay = null;
        refreshResearchClock(Instant.now());
        invalidateErasedLocalAnalysis();
        ui.removeCallbacks(researchClockTick);
        ui.postDelayed(researchClockTick, 60_000);
    }

    @Override protected void onPause() {
        researchVisible = false;
        ui.removeCallbacks(researchClockTick);
        if (localTwse != null) TwseQuoteActivity.cachePrefs(this).unregisterOnSharedPreferenceChangeListener(historyChanges);
        super.onPause();
    }

    // Only re-evaluate the local action availability; the dated analysis report stays an instant snapshot.
    void refreshResearchClock(Instant now) {
        LocalDate utc = now.atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate taipei = TwseDailyQuote.marketDate(now);
        boolean taipeiChanged = !taipei.equals(researchTaipeiDay);
        if (taipeiChanged) {
            researchTaipeiDay = taipei;
            refreshLocalTwseAt(taipei);
        }
        if (!utc.equals(researchUtcDay) || taipeiChanged) {
            researchUtcDay = utc;
            refreshShareAvailability(utc);
            renderBrief(utc);
        }
    }

    private boolean invalidateErasedLocalAnalysis() {
        if (localAnalysisRevision < 0 || TwseQuoteActivity.manualReadCurrent(localAnalysisRevision)) return false;
        localAnalysisRevision = -1;
        String message = "Analyse locale masquée : les archives TWSE ont été effacées ou leur effacement a été demandé. Relire explicitement les archives.";
        if (activeImport != null) cancelImport(message);
        consentVersion++;
        importedHistory = null;
        widgetSnapshot = "";
        shareSummary.setEnabled(false);
        assessPosition.setEnabled(false);
        setAudit(null);
        result.setText(message);
        return true;
    }

    private boolean refreshLocalTwse() {
        return refreshLocalTwseAt(TwseDailyQuote.marketDate(Instant.now()));
    }

    private boolean refreshLocalTwseAt(LocalDate today) {
        if (localTwse == null) return false;
        var status = TwseQuoteActivity.historyStatus(this, localTwseCode, today);
        localTwseStatus.setText(status.text());
        boolean available = activeImport == null && historyPickerPending == 0
                && csvMetadataDialog == null && !exportPickerPending && status.ready();
        localTwse.setEnabled(available);
        exportTwse.setEnabled(available && activeExport == null);
        return localTwse.isEnabled();
    }

    private void chooseTwseExport() {
        refreshLocalTwse();
        if (exportTwse == null || !exportTwse.isEnabled()) return;
        exportPickerRevision = TwseQuoteActivity.manualReadRevision();
        exportPickerPending = true;
        refreshImportPickers();
        refreshLocalTwse();
        exportStatus.setText("Choisissez un nouveau fichier privé. Le fournisseur de fichiers peut synchroniser ses dossiers.");
        try {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                    .putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                    .putExtra(Intent.EXTRA_TITLE, "ORION-XTAI-" + localTwseCode + ".json"), EXPORT_TWSE);
        } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            exportPickerPending = false;
            exportPickerRevision = -1;
            refreshImportPickers();
            exportStatus.setText("Sélecteur de fichiers indisponible.");
            refreshLocalTwse();
        }
    }

    private void acceptTwseDestination(int resultCode, Intent data) {
        // If Android recreated the activity while the picker was open, no
        // pending user action is retained; never write in that case.
        if (exportTwse == null || !exportPickerPending) return;
        long revision = exportPickerRevision;
        exportPickerRevision = -1;
        exportPickerPending = false;
        refreshImportPickers();
        Uri uri = data == null ? null : data.getData();
        if (resultCode != RESULT_OK || uri == null || !"content".equals(uri.getScheme())) {
            exportStatus.setText("Export annulé.");
            refreshLocalTwse();
            return;
        }
        refreshLocalTwse();
        if (!TwseQuoteActivity.manualReadCurrent(revision) || !exportTwse.isEnabled()) {
            exportStatus.setText("Historique indisponible ou effacé. Aucun contenu écrit ; le fichier choisi peut être vide.");
            return;
        }
        ExportRun run = new ExportRun();
        activeExport = run;
        refreshLocalTwse();
        exportStatus.setText("Écriture de l’historique…");
        run.timeout = () -> {
            if (activeExport == run) {
                run.task.cancel(true);
                finishTwseExport(run, "Écriture trop longue, résultat non confirmé. Ne réutilisez pas ce fichier ; choisissez un nouveau nom.");
            }
        };
        run.task = new FutureTask<>(() -> {
            String message;
            try {
                TwseQuoteActivity.writeHistory(this, localTwseCode,
                        TwseDailyQuote.marketDate(java.time.Instant.now()),
                        () -> getContentResolver().openOutputStream(uri, "wt"), revision);
                message = "Historique JSON enregistré. Vous pouvez l’importer dans ORION sur un autre appareil.";
            } catch (IOException | RuntimeException failure) {
                message = "Écriture non confirmée. Le fichier peut être vide ou incomplet ; choisissez un nouveau nom.";
            }
            String completed = message;
            ui.post(() -> {
                if (!isDestroyed() && !isFinishing()) finishTwseExport(run,
                        TwseQuoteActivity.manualReadCurrent(revision) ? completed
                                : "Archives effacées pendant l’export. Résultat non confirmé ; le fichier choisi peut contenir des données.");
            });
            return null;
        });
        try {
            // Same process-wide bound as imports; no unbounded worker queue.
            IMPORTS.execute(run.task);
            ui.postDelayed(run.timeout, IMPORT_TIMEOUT_MS);
        } catch (RejectedExecutionException saturated) {
            finishTwseExport(run, "Deux opérations attendent leur fournisseur. Aucun contenu écrit ; réessayez avec un nouveau fichier.");
        }
    }

    private void finishTwseExport(ExportRun run, String message) {
        if (activeExport != run) return;
        activeExport = null;
        ui.removeCallbacks(run.timeout);
        exportStatus.setText(message);
        refreshLocalTwse();
    }

    private void renderBrief(LocalDate today) {
        brief.removeAllViews();
        if (importedHistory != null && displayedAnalysis != null) {
            InvestmentCard.analysis(brief, importedHistory, displayedAnalysis, today, InvestmentCard.tracking(this, importedHistory));
        }
    }

    private void setAudit(String details) {
        if (details == null) {
            displayedAnalysis = null;
            brief.removeAllViews();
        }
        reportToggle.setText("Rapport complet");
        reportToggle.setVisibility(details == null ? android.view.View.GONE : android.view.View.VISIBLE);
        fullReport.setVisibility(details == null ? android.view.View.VISIBLE : android.view.View.GONE);
        auditDetails.setText(details == null ? "" : details);
        auditDetails.setVisibility(android.view.View.GONE);
        auditToggle.setText(AUDIT_LABEL);
        auditToggle.setVisibility(details == null ? android.view.View.GONE : android.view.View.VISIBLE);
    }

    boolean refreshShareAvailability(LocalDate today) {
        boolean eligible = StrategyWidgetSummary.shareEligible(widgetSnapshot, today);
        shareSummary.setEnabled(eligible);
        return eligible;
    }

    // The same confirmation is used by the UI and instrumented consent checks.
    AlertDialog showShareConfirmation() {
        if (invalidateErasedLocalAnalysis()) return null;
        String snapshot = widgetSnapshot;
        long version = consentVersion;
        if (!refreshShareAvailability(LocalDate.now(ZoneOffset.UTC))) return null;
        return new AlertDialog.Builder(this).setTitle("Afficher sur l’écran d’accueil ?")
                .setMessage("La date de clôture et le statut du dernier calcul seront visibles par toute personne ayant accès à l’écran d’accueil. Aucun titre, prix, fichier ni source ne sera affiché. Ce n’est pas un suivi automatique.")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Afficher", (dialog, which) -> {
                    if (isFinishing() || isDestroyed() || invalidateErasedLocalAnalysis()) return;
                    if (version != consentVersion || !snapshot.equals(widgetSnapshot) || !shareSummary.isEnabled()) return;
                    if (!refreshShareAvailability(LocalDate.now(ZoneOffset.UTC))) {
                        android.widget.Toast.makeText(this, "Analyse périmée ou date invalide. Réimportez un historique récent.", android.widget.Toast.LENGTH_SHORT).show();
                        return;
                    }
                    getSharedPreferences(OrionWidget.SETTINGS, MODE_PRIVATE).edit()
                            .putString(StrategyWidgetSummary.KEY, snapshot).apply();
                    OrionWidget.renderAll(this);
                    android.widget.Toast.makeText(this, "Résumé affiché dans le volet Stratégies", android.widget.Toast.LENGTH_SHORT).show();
                }).show();
    }

    private void chooseFile(boolean csv) {
        if (activeImport != null || historyPickerPending != 0 || csvMetadataDialog != null
                || exportPickerPending) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(csv ? "*/*" : "application/json");
        if (csv) intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/csv", "text/plain",
                "text/comma-separated-values", "application/csv", "application/vnd.ms-excel",
                "application/octet-stream"});
        historyPickerPending = csv ? IMPORT_CSV : IMPORT_HISTORY;
        refreshImportPickers();
        refreshLocalTwse();
        try {
            startActivityForResult(intent, historyPickerPending);
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            historyPickerPending = 0;
            refreshImportPickers();
            refreshLocalTwse();
            android.widget.Toast.makeText(this, "Sélecteur de fichiers indisponible.", android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private void describeCsv(Uri uri) {
        if (csvMetadataDialog != null || activeImport != null || exportPickerPending
                || isFinishing() || isDestroyed()) return;
        LinearLayout metadata = new LinearLayout(this);
        metadata.setOrientation(LinearLayout.VERTICAL);
        int inset = Math.round(24 * getResources().getDisplayMetrics().density);
        metadata.setPadding(inset, 0, inset, 0);
        EditText symbol = field(metadata, "Titre vérifié (ex. XPAR:TEST)", 100);
        if (expectedSymbol != null && !expectedSymbol.isEmpty()) symbol.setText(expectedSymbol);
        EditText currency = field(metadata, "Devise (ex. EUR)", 3);
        if (!expectedCurrency.isEmpty()) currency.setText(expectedCurrency);
        EditText source = field(metadata, "Fournisseur et type d’export", 500);
        CheckBox adjusted = new CheckBox(this);
        adjusted.setText("Le fournisseur documente l’ajustement des quatre prix OHLC");
        metadata.addView(adjusted);
        CheckBox raw = new CheckBox(this);
        raw.setText("Le fournisseur confirme une clôture brute (non ajustée)");
        metadata.addView(raw);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(metadata);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Provenance du CSV")
                .setView(scroll).setNegativeButton("Annuler", null)
                .setPositiveButton("Analyser", null).create();
        csvMetadataDialog = dialog;
        refreshImportPickers();
        refreshLocalTwse();
        dialog.setOnDismissListener(ignored -> {
            if (csvMetadataDialog == dialog) {
                csvMetadataDialog = null;
                refreshImportPickers();
                refreshLocalTwse();
            }
        });
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (csvMetadataDialog != dialog || isDestroyed() || isFinishing()) return;
            String instrument = symbol.getText().toString().trim();
            String unit = currency.getText().toString().trim().toUpperCase(Locale.ROOT);
            String provenance = source.getText().toString().trim();
            if (instrument.isEmpty()) { symbol.setError("Titre requis"); return; }
            if (!HistorySelection.accepts(expectedSymbol, instrument)) {
                symbol.setError("Le titre doit correspondre exactement à la sélection."); return;
            }
            if (!unit.matches("[A-Z]{3}")) { currency.setError("Trois lettres requises"); return; }
            if (!HistorySelection.acceptsCurrency(expectedCurrency, instrument, unit)) {
                currency.setError("La devise doit correspondre à la sélection ou à la cotation connue."); return;
            }
            if (provenance.isEmpty()) { source.setError("Provenance requise"); return; }
            if (raw.isChecked() && adjusted.isChecked()) {
                raw.setError("Choisissez une seule base de prix."); return;
            }
            // Dismiss callbacks are asynchronous; release only this exact dialog before importing.
            csvMetadataDialog = null;
            dialog.dismiss();
            readHistory(uri, new CsvMetadata(instrument, unit, provenance, adjusted.isChecked(), raw.isChecked()));
        });
    }

    private EditText field(LinearLayout parent, String hint, int maxLength) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setHint(hint);
        // Metadata can reveal the instrument and private source. Request OS input privacy.
        field.setSaveEnabled(false);
        field.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setImeOptions(field.getImeOptions() | android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(maxLength)});
        parent.addView(field);
        return field;
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == EXPORT_TWSE) {
            acceptTwseDestination(resultCode, data);
            return;
        }
        if ((requestCode != IMPORT_HISTORY && requestCode != IMPORT_CSV)
                || requestCode != historyPickerPending) return;
        historyPickerPending = 0;
        refreshImportPickers();
        refreshLocalTwse();
        if (resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null || !"content".equals(uri.getScheme())) {
            android.widget.Toast.makeText(this, "Fichier local non confirmé.", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        if (requestCode == IMPORT_CSV) describeCsv(uri);
        else readHistory(uri, null);
    }

    private void readHistory(Uri uri, CsvMetadata metadata) {
        readHistory(() -> getContentResolver().openInputStream(uri), metadata);
    }

    // The provider may stall in open, read or close; interruption is only best effort.
    void readHistory(HistoryInput source, CsvMetadata metadata) {
        readHistory(source, metadata, IMPORT_TIMEOUT_MS);
    }

    void readHistory(HistoryInput source, CsvMetadata metadata, long timeoutMs) {
        readHistory(source, metadata, timeoutMs, -1);
    }

    // Package-visible so the instrumentation can exercise a stalled cache read with the same lease.
    void readHistory(HistoryInput source, CsvMetadata metadata, long timeoutMs, long localRevision) {
        if (activeImport != null || historyPickerPending != 0 || csvMetadataDialog != null
                || exportPickerPending || isFinishing() || isDestroyed()) return;
        localAnalysisRevision = localRevision;
        if (invalidateErasedLocalAnalysis()) return;
        ImportRun run = new ImportRun();
        activeImport = run;
        consentVersion++;
        result.setText("Lecture et calcul…");
        setAudit(null);
        importedHistory = null;
        widgetSnapshot = "";
        shareSummary.setEnabled(false);
        assessPosition.setEnabled(false);
        refreshImportPickers();
        if (localTwse != null) localTwse.setEnabled(false);
        if (exportTwse != null) exportTwse.setEnabled(false);
        cancelImport.setVisibility(android.view.View.VISIBLE);
        run.timeout = () -> {
            if (activeImport == run)
                cancelImport("Lecture trop longue. Réessayez avec un fichier enregistré sur cet appareil.");
        };
        run.task = new FutureTask<>(() -> {
            String report = "Lecture impossible. Vérifiez le format OHLC et l’accès au fichier.";
            PriceHistory imported = null;
            PriceResearch.Analysis computed = null;
            String snapshot = "";
            String explanation = null;
            try (InputStream input = source.open()) {
                LocalDate today = LocalDate.now(ZoneOffset.UTC);
                PriceHistory history = metadata == null ? PriceHistory.read(input, today)
                        : PriceHistory.readCsv(input, metadata.symbol(), metadata.currency(), metadata.source(),
                                metadata.adjusted(), metadata.declaredRaw(), today);
                if (!HistorySelection.accepts(expectedSymbol, history.symbol())) {
                    report = "Historique refusé : le titre déclaré ne correspond pas exactement à la sélection. Vérifiez le fichier et sa place.";
                } else if (!HistorySelection.acceptsCurrency(expectedCurrency, history.symbol(), history.currency())) {
                    report = "Historique refusé : la devise déclarée ne correspond pas à la sélection ou à la cotation connue. Vérifiez la devise du fichier.";
                } else {
                    PriceResearch.Analysis analysis = PriceResearch.analyze(history.bars());
                    report = summarize(history, today, analysis);
                    long age = ChronoUnit.DAYS.between(history.bars().get(history.bars().size() - 1).date(), today);
                    explanation = PriceResearchAudit.describe(history.adjusted(), age, analysis);
                    snapshot = StrategyWidgetSummary.snapshot(history.bars().get(history.bars().size() - 1).date(),
                            today, history.adjusted(), history.bars().size(), analysis.candidate() != null);
                    imported = history;
                    computed = analysis;
                }
            } catch (IOException | JSONException | RuntimeException e) {
                // A provider can also throw unchecked exceptions while opening, reading or closing.
                // Fail closed immediately; never expose private paths or document contents.
                imported = null;
                snapshot = "";
                explanation = null;
                report = "Lecture impossible. Vérifiez le format OHLC et l’accès au fichier.";
            }
            String message = report;
            PriceHistory history = imported;
            PriceResearch.Analysis ready = history == null ? null : computed;
            String shared = snapshot;
            String audit = explanation;
            ui.post(() -> {
                if (activeImport != run || isDestroyed() || isFinishing()) return;
                finishImport(run);
                if (invalidateErasedLocalAnalysis()) return;
                result.setText(message);
                setAudit(audit);
                importedHistory = history;
                displayedAnalysis = ready;
                renderBrief(LocalDate.now(ZoneOffset.UTC));
                if (brief.getParent() != null && brief.getParent().getParent() instanceof ScrollView host)
                    host.post(() -> host.scrollTo(0, 0));
                assessPosition.setEnabled(history != null && history.canAssociatePosition());
                widgetSnapshot = shared;
                refreshShareAvailability(LocalDate.now(ZoneOffset.UTC));
            });
            return null;
        });
        try {
            IMPORTS.execute(run.task);
            ui.postDelayed(run.timeout, timeoutMs);
        } catch (RejectedExecutionException e) {
            cancelImport("Deux lectures attendent encore leur fournisseur. Réessayez dès qu’une lecture se termine.");
        }
    }

    private void finishImport(ImportRun run) {
        activeImport = null;
        ui.removeCallbacks(run.timeout);
        refreshImportPickers();
        refreshLocalTwse();
        cancelImport.setVisibility(android.view.View.GONE);
    }

    private void cancelImport(String message) {
        ImportRun run = activeImport;
        if (run == null) return;
        localAnalysisRevision = -1;
        finishImport(run);
        run.task.cancel(true);
        result.setText(message);
    }

    @Override protected void onDestroy() {
        if (csvMetadataDialog != null) {
            AlertDialog dialog = csvMetadataDialog;
            csvMetadataDialog = null;
            dialog.dismiss();
        }
        cancelImport("");
        exportPickerPending = false;
        if (activeExport != null) {
            ExportRun run = activeExport;
            activeExport = null;
            ui.removeCallbacks(run.timeout);
            run.task.cancel(true);
        }
        super.onDestroy();
    }

    static String summarize(PriceHistory data, LocalDate today) {
        return summarize(data, today, PriceResearch.analyze(data.bars()));
    }

    private static String summarize(PriceHistory data, LocalDate today, PriceResearch.Analysis analysis) {
        List<PriceResearch.Bar> bars = data.bars();
        PriceResearch.Indicators indicators = analysis.indicators();
        PriceResearch.Bar last = bars.get(bars.size() - 1);
        StringBuilder report = new StringBuilder(data.symbol()).append(" · ").append(data.currency())
                .append("\nAnalyse calculée le ").append(today).append(" (UTC) · instantané, pas de suivi automatique.")
                .append("\nSource déclarée : ").append(data.source())
                .append("\nBase de prix déclarée : ").append(data.adjusted() ? "ajustée"
                        : data.declaredRaw() ? "brute" : "non confirmée")
                .append(" · déclaration non authentifiée.")
                .append("\nSHA-256 : ").append(data.sha256())
                .append(" (octets du fichier ; les métadonnées saisies séparément ne sont pas couvertes)")
                .append("\nSéances : ").append(bars.size()).append(" · du ").append(bars.get(0).date())
                .append(" au ").append(last.date())
                .append("\nClôture : ").append(price(last.close()))
                .append("\nRSI 14 / ATR 14 : ").append(price(indicators.rsi())).append(" / ").append(price(indicators.atr()))
                .append("\nMM20 / MM50 / MM200 : ").append(price(indicators.sma20())).append(" / ")
                .append(price(indicators.sma50())).append(" / ").append(price(indicators.sma200()));
        if (PriceHistory.TWSE_ARCHIVE_SOURCE.equals(data.source()))
            report.append("\nArchive TWSE : format des empreintes et marqueurs contrôlé ; origine et exactitude non authentifiées.");
        long age = ChronoUnit.DAYS.between(last.date(), today);
        PriceResearch.Plan plan = PriceResearchAudit.currentCandidate(data.adjusted(), age, analysis);
        if (HistorySelection.positionSymbol(data.symbol()).isEmpty())
            report.append("\nPortefeuille : identifiant PLACE:SYMBOLE incompatible avec le format des positions. "
                    + "Cet historique reste consultable. Ne pas déduire un alias de marché.");
        else if (PriceHistory.TWSE_ARCHIVE_SOURCE.equals(data.source())) {
            report.append("\nPortefeuille : l’archive TWSE reste descriptive, sans association directe.");
            if (TwseDailyQuote.isPositionPilot(TwseDailyQuote.codeForRegistryKey(data.symbol())))
                report.append(" Pour une association manuelle éventuelle, utilisez l’écran de cotation officielle et relisez une clôture admissible.");
            else report.append(" Ce titre est en consultation seule pour les clôtures officielles.");
        } else if (!data.canAssociatePosition())
            report.append("\nPortefeuille : une clôture brute documentée est requise. Cet historique reste consultable.");
        if (plan != null) {
            report.append("\n\nCandidat technique expérimental à la clôture")
                    .append("\nEntrée : ").append(price(plan.entry())).append(" · Stop : ").append(price(plan.stop()))
                    .append("\nObjectif théorique : ").append(price(plan.target()))
                    .append("\nRésistance observée : ").append(price(plan.resistance()))
                    .append("\n").append(PriceResearchAudit.describeRisk(plan));
        } else {
            report.append("\n\nPlan indisponible. ")
                    .append(PriceResearchAudit.describeDecision(data.adjusted(), age, analysis));
        }
        if (age >= 0 && data.adjusted() && bars.size() >= 62) {
            PriceResearch.Backtest test = PriceResearch.backtestForReport(bars, 10_000, .01, .001);
            if (test == null) {
                report.append("\n\nBacktest indisponible : calcul hors plage numérique ; aucun résultat simulé affiché.");
            } else {
                BacktestRisk.Metrics risk = BacktestRisk.calculate(test.equityPath());
                report.append("\n\nBacktest historique · capital 10 000 ").append(data.currency())
                        .append("\nDimensionnement : 1 % de risque brut, hors frais et écarts de cours · frais 0,1 % par côté")
                        .append("\nPériode simulée : du ").append(bars.get(60).date()).append(" au ").append(last.date())
                        .append("\nCapital final simulé : ").append(price(test.equityPath().get(test.equityPath().size() - 1)))
                        .append(" ").append(data.currency()).append(" (position ouverte valorisée, frais de sortie simulés inclus)")
                        .append("\nRendement : ").append(percent(test.performance()))
                        .append(" · Achat-conservation : ").append(percent(test.benchmark()))
                        .append("\n").append(PriceResearchAudit.describeBenchmark(test.performance(), test.benchmark()))
                        .append("\nBaisse maximale : ").append(percent(test.drawdown()))
                        .append(" · Séances testées : ").append(test.observations())
                        .append("\nTrades clôturés : ").append(test.trades().size())
                        .append(" · Position finale : ").append(test.openPosition() ? "ouverte" : "aucune")
                        .append("\nEntrée à l’ouverture suivante. Stop prioritaire si les deux seuils sont touchés dans la séance. "
                                + "Aucun modèle de spread ni de liquidité.");
                List<Double> closedPnl = new java.util.ArrayList<>();
                for (PriceResearch.Trade trade : test.trades()) closedPnl.add(trade.pnl());
                BacktestRisk.ClosedTrades closed = BacktestRisk.closedTrades(closedPnl);
                if (closed != null) {
                    report.append("\nTrades gagnants / perdants / neutres : ").append(closed.wins())
                            .append(" / ").append(closed.losses()).append(" / ").append(closed.flat())
                            .append("\nRésultat net des trades clôturés : ").append(price(closed.netPnl()))
                            .append(" ").append(data.currency())
                            .append("\nTaux de réussite (sur tous les trades clôturés) : ")
                            .append(closed.winRate() == null ? "—" : percent(closed.winRate()))
                            .append(" · Facteur de profit : ")
                            .append(closed.profitFactor() == null ? "—" : price(closed.profitFactor()))
                            .append("\nFrais inclus ; position finale ouverte exclue de ces statistiques. ")
                            .append("Facteur de profit = gains / pertes absolues ; indéfini sans perte ou hors plage numérique.");
                } else report.append("\nStatistiques des trades clôturés indisponibles.");
                report.append(PriceResearchAudit.describeClosedTrades(test.trades(), data.currency()));
                report.append(PriceResearchAudit.describeFinalTrade(test.finalTrade(), data.currency()));
                if (risk != null) {
                    report.append("\nVolatilité / risque baissier par observation importée : ")
                            .append(percent(risk.volatility())).append(" / ").append(percent(risk.downside()))
                            .append("\nSharpe / Sortino par observation importée (taux sans risque 0) : ")
                            .append(risk.sharpe() == null ? "—" : price(risk.sharpe()))
                            .append(" / ").append(risk.sortino() == null ? "—" : price(risk.sortino()))
                            .append("\nNon annualisés ; n = ").append(test.observations())
                            .append(" rendements mesurés après amorçage. Le calendrier du marché n’est pas vérifié ; aucune prévision de rendement.");
                } else report.append("\nMesures de risque indisponibles pour cette série.");
            }
        } else {
            report.append("\n\nLe backtest requiert 62 observations ajustées déclarées et aucune date future.");
        }
        return report.append("\n\nSource et ajustement déclarés par l’utilisateur. Aucun ordre transmis. "
                + "Un stop ne garantit pas le prix d’exécution.").toString();
    }

    private static String price(double value) {
        return PriceResearchAudit.price(value);
    }

    private static String percent(double fraction) {
        return PriceResearchAudit.percent(fraction);
    }
}
