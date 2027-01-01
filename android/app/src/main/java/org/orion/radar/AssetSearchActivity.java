package org.orion.radar;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONException;

import java.io.IOException;
import java.util.List;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class AssetSearchActivity extends Activity {
    private EditText name;
    private Button submit;
    private LinearLayout results;
    private ScrollView scroll;
    private static final int IMPORT_REGISTRY = 3;
    private static final String ALERT_HINT = "orion_alert_security_hint";
    private static final String REGISTRY_PICKER_PENDING = "orion_registry_picker_pending";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LocalAssetRegistry registry;
    private final Object companyOwner = new Object();
    private static final long REGISTRY_TIMEOUT_MS = 15_000;
    // Bound blocked file providers across activity recreation; never queue reads.
    private static final ThreadPoolExecutor REGISTRY_READS = new ThreadPoolExecutor(0, 2, 20, TimeUnit.SECONDS,
            new SynchronousQueue<>(), task -> {
                Thread thread = new Thread(task, "orion-registry");
                thread.setDaemon(true);
                return thread;
            });
    private final Handler ui = new Handler(Looper.getMainLooper());
    @FunctionalInterface interface RegistryInput { InputStream open() throws IOException; }
    private static final class RegistryRun {
        FutureTask<Void> task;
        Runnable timeout;
    }
    private RegistryRun activeRegistry;
    private Button cancelRegistry;
    private boolean registryPickerPending;
    private Button importRegistry, importCompanies, searchRegistry, clearRegistry, searchTwse;
    private TextView registryStatus;
    private boolean busy;

    static Intent forAlertHint(Context context, String hint) {
        return new Intent(context, AssetSearchActivity.class).putExtra(ALERT_HINT, hint);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        // Only the fact that a user-requested picker is outstanding survives recreation.
        registryPickerPending = state != null && state.getBoolean(REGISTRY_PICKER_PENDING, false);
        scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);
        TextView heading = label(content, "Rechercher un actif");
        OrionUi.type(heading, 24, OrionUi.WHITE, true);
        String hint = getIntent().getStringExtra(ALERT_HINT);
        String prefill = AlertSecurityHints.query(hint);
        if (!prefill.isEmpty()) {
            label(content, "Repère du bulletin : " + hint
                    + ". Confirmez le titre, la place de cotation et la devise avant toute analyse.");
        }
        label(content, "La touche Recherche reste locale. Vérifie le titre et la place avant toute analyse.");
        name = new EditText(this);
        name.setHint("Nom, ticker ou ISIN");
        name.setSingleLine();
        name.setId(R.id.asset_search_query);
        // Do not put a private search term in the activity saved-state Bundle.
        name.setSaveEnabled(false);
        // Request privacy from the OS input services as well; these are not guarantees.
        name.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        name.setFilters(new InputFilter[] { new InputFilter.LengthFilter(100) });
        name.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        if (!prefill.isEmpty()) {
            name.setText(prefill);
            name.setSelection(prefill.length());
        }
        name.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            if (busy) return true;
            if (registry != null) searchLocal();
            else if (!TwsePilotSearch.key(name.getText().toString()).isEmpty()) searchTwsePilot();
            else name.setError("Aucune correspondance locale exacte. Importez un registre ou choisissez explicitement Wikidata.");
            return true;
        });
        OrionUi.input(name);
        OrionUi.add(content, name, 6);
        label(content, "Seul le bouton Wikidata envoie le terme en ligne. Utilise un clavier de confiance.");
        submit = OrionUi.button(this, "Rechercher dans Wikidata");
        submit.setOnClickListener(v -> search());
        content.addView(submit);
        OrionUi.add(content, OrionUi.text(this, "Recherche locale", 18, OrionUi.MINT, true), 20);
        label(content, "Taïwan · TSMC, Hon Hai et MediaTek · TWD");
        searchTwse = OrionUi.button(this, "Rechercher dans les trois cotations TWSE");
        searchTwse.setOnClickListener(v -> searchTwsePilot());
        content.addView(searchTwse);
        LinearLayout tools = OrionUi.fold(content, "Mon registre hors ligne");
        label(tools, "Choisis un fichier local. Son fournisseur peut synchroniser tes dossiers.");
        importRegistry = OrionUi.button(this, "Importer un registre local");
        importRegistry.setOnClickListener(v -> chooseRegistry());
        tools.addView(importRegistry);
        importCompanies = OrionUi.button(this, "Importer le CSV TWSE ou TPEx des sociétés");
        importCompanies.setOnClickListener(v -> chooseRegistry("text/*"));
        tools.addView(importCompanies);
        label(tools, "Registres officiels : TWSE 18419 (https://data.gov.tw/dataset/18419) ou TPEx 25036 (https://data.gov.tw/dataset/25036) en CSV. Le bouton registre local accepte aussi le JSON de l’OpenAPI TWSE (https://openapi.twse.com.tw/v1/opendata/t187ap03_L). Marché détecté par la colonne officielle de cotation, pas par le nom du fichier. Téléchargement volontaire uniquement. Secteur et date déclarés, sans cours ni transfert. Les fiches utilisent ces indications en mémoire tant que cet écran reste ouvert. Type exact du titre et domicile non déduits.");
        cancelRegistry = OrionUi.button(this, "Annuler l’import du registre");
        cancelRegistry.setVisibility(android.view.View.GONE);
        cancelRegistry.setOnClickListener(v -> cancelRegistry("Import du registre annulé."));
        tools.addView(cancelRegistry);
        searchRegistry = OrionUi.button(this, "Rechercher hors ligne");
        searchRegistry.setEnabled(false);
        searchRegistry.setOnClickListener(v -> searchLocal());
        content.addView(searchRegistry);
        searchRegistry.setVisibility(android.view.View.GONE);
        clearRegistry = OrionUi.button(this, "Oublier le registre local");
        clearRegistry.setEnabled(false);
        clearRegistry.setOnClickListener(v -> {
            LocalAssetRegistry.forgetCompanySession(companyOwner);
            registry = null;
            name.setText("");
            results.removeAllViews();
            registryStatus.setText("Aucun registre chargé.");
            setBusy(false);
        });
        tools.addView(clearRegistry);
        registryStatus = label(tools, "Aucun registre chargé.");
        label(OrionUi.fold(tools, "Formats et confidentialité"), "Recherche privée hors ligne : importer un registre JSON autorisé. Le fichier et les recherches locales restent en mémoire, sans transfert par ORION. Choisissez un fichier disponible sur l’appareil ; le fournisseur de fichiers peut synchroniser ses dossiers. Le bouton Wikidata reste une recherche en ligne distincte. Dans le registre local, ajoutez @ suivi du marché exact après le nom, ticker ou ISIN (ex. EF @XPAR). Les mots du nom peuvent être saisis dans un autre ordre, avec un ticker, un ISIN ou une clé exacte (ex. énergie EF @XPAR). Une clé déclarée marché:ticker (ex. XPAR:EF) peut aussi être recherchée. Pour un émetteur SEC, saisir CIK= suivi du numéro (ex. CIK=123) et utiliser Rechercher hors ligne ; plusieurs titres peuvent correspondre.");
        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        content.addView(results);
        scroll.addView(content);
        OrionUi.install(this, scroll);
        name.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                // A previously selected listing must not remain actionable under a new query.
                results.removeAllViews();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
    }

    private void search() {
        if (busy) return;
        String query = name.getText().toString().trim();
        if (query.isEmpty()) {
            name.setError("Saisissez un nom");
            return;
        }
        setBusy(true);
        results.removeAllViews();
        label(results, "Recherche…");
        worker.execute(() -> {
            List<WikidataAssets.Match> matches;
            try {
                matches = WikidataAssets.search(query);
            } catch (IOException | JSONException | RuntimeException e) {
                matches = null;
            }
            List<WikidataAssets.Match> found = matches;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                setBusy(false);
                if (query.equals(name.getText().toString().trim())) showMatches(found);
            });
        });
    }

    private void setBusy(boolean value) {
        busy = value;
        name.setEnabled(!value);
        submit.setEnabled(!value);
        searchTwse.setEnabled(!value);
        importRegistry.setEnabled(!value);
        importCompanies.setEnabled(!value);
        searchRegistry.setVisibility(registry != null ? android.view.View.VISIBLE : android.view.View.GONE);
        searchRegistry.setEnabled(!value && registry != null);
        clearRegistry.setEnabled(!value && registry != null);
    }

    private void searchTwsePilot() {
        if (busy) return;
        String key = TwsePilotSearch.key(name.getText().toString());
        String code = TwseDailyQuote.codeForRegistryKey(key);
        results.removeAllViews();
        if (code.isEmpty()) {
            label(results, "Aucune correspondance exacte dans les trois cotations TWSE (TSMC 2330, Hon Hai 2317, MediaTek 2454).");
            return;
        }
        label(results, ("2330".equals(code) ? "TSMC" : "2317".equals(code) ? "Hon Hai" : "MediaTek") + " · " + key
                + " · TWD. Cotation taïwanaise, pas une autre cotation ni un ADR. Aucun cours chargé.");
        AssetProfile.identify(results, key, "TWD");
        Button quote = OrionUi.button(this, "Ouvrir la cotation TWSE " + key);
        quote.setOnClickListener(v -> startActivity(TwseQuoteActivity.forPilotSelection(this, key)));
        results.addView(quote);
        Button analysis = OrionUi.button(this, "Analyser un historique " + key + " / TWD");
        analysis.setOnClickListener(v -> startActivity(ResearchActivity.forSelection(this, key)));
        results.addView(analysis);
        addPilotPositionButton(key);
        if ("2454".equals(code)) label(results, "Consultation descriptive uniquement ; aucune association de clôture à une position.");
        label(results, "Import d’un historique autorisé séparé. La dernière clôture ne constitue pas un historique.");
    }

    private void addPilotPositionButton(String key) {
        if (HistorySelection.pilotCurrency(key).isEmpty()) return;
        Button position = OrionUi.button(this, "Préparer une position " + key + " / TWD");
        position.setOnClickListener(v -> startActivity(PositionsActivity.forPilotSelection(this, key)));
        results.addView(position);
    }

    private void chooseRegistry() { chooseRegistry("application/json"); }

    private void chooseRegistry(String mime) {
        if (busy || registryPickerPending) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(mime).putExtra(Intent.EXTRA_LOCAL_ONLY, true);
        registryPickerPending = true;
        try { startActivityForResult(intent, IMPORT_REGISTRY); }
        catch (ActivityNotFoundException | SecurityException e) {
            registryPickerPending = false;
            registryStatus.setText("Sélecteur indisponible." + previousRegistry());
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean(REGISTRY_PICKER_PENDING, registryPickerPending);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != IMPORT_REGISTRY || !registryPickerPending) return;
        registryPickerPending = false;
        if (resultCode != RESULT_OK || data == null || busy) return;
        Uri uri = data.getData();
        if (uri == null || !"content".equals(uri.getScheme())) {
            registryStatus.setText("Fichier local non confirmé." + previousRegistry());
            return;
        }
        readRegistry(() -> getContentResolver().openInputStream(uri), REGISTRY_TIMEOUT_MS);
    }

    // Package-visible for deterministic synthetic provider tests.
    void readRegistry(RegistryInput input, long timeoutMs) {
        if (busy || isFinishing() || isDestroyed()) return;
        RegistryRun run = new RegistryRun();
        activeRegistry = run;
        setBusy(true);
        results.removeAllViews();
        cancelRegistry.setVisibility(android.view.View.VISIBLE);
        registryStatus.setText("Lecture du registre local…");
        run.timeout = () -> {
            if (activeRegistry == run) cancelRegistry("Lecture du registre trop longue.");
        };
        run.task = new FutureTask<>(() -> {
            LocalAssetRegistry loaded = null;
            try (InputStream stream = input.open()) {
                loaded = LocalAssetRegistry.read(stream);
            } catch (IOException | JSONException | RuntimeException e) {
                // Never log a private file, URI, search or provider payload.
            }
            LocalAssetRegistry candidate = loaded;
            ui.post(() -> {
                if (activeRegistry != run || isDestroyed() || isFinishing()) return;
                finishRegistry(run, candidate, "Import refusé : vérifier le format et la taille.");
            });
            return null;
        });
        try {
            REGISTRY_READS.execute(run.task);
            ui.postDelayed(run.timeout, timeoutMs);
        } catch (RejectedExecutionException saturated) {
            finishRegistry(run, null, "Deux lectures attendent leur fournisseur. Réessayez plus tard.");
        }
    }

    private String previousRegistry() {
        return registry == null ? "" : "\nRegistre précédent conservé.\n" + registry.description();
    }

    private void cancelRegistry(String message) {
        RegistryRun run = activeRegistry;
        if (run == null) return;
        run.task.cancel(true);
        finishRegistry(run, null, message);
    }

    private void finishRegistry(RegistryRun run, LocalAssetRegistry candidate, String message) {
        if (activeRegistry != run) return;
        activeRegistry = null;
        ui.removeCallbacks(run.timeout);
        cancelRegistry.setVisibility(android.view.View.GONE);
        if (candidate == null) {
            registryStatus.setText(message + previousRegistry());
            setBusy(false);
        } else installRegistry(candidate);
    }

    void installRegistry(LocalAssetRegistry loaded) {
        registry = loaded;
        LocalAssetRegistry.installCompanySession(companyOwner, loaded);
        registryStatus.setText(loaded.description());
        results.removeAllViews();
        setBusy(false);
    }

    private void searchLocal() { searchLocal(0); }

    private void searchLocal(int page) {
        if (busy || registry == null) return;
        String query = name.getText().toString().trim();
        if (query.isEmpty()) { name.setError("Saisissez un nom, ticker ou ISIN"); return; }
        LocalAssetRegistry selected = registry;
        setBusy(true);
        results.removeAllViews();
        label(results, "Recherche locale…");
        worker.execute(() -> {
            LocalAssetIndex.Results pageResult;
            try { pageResult = selected.index().search(query, page); }
            catch (RuntimeException unavailable) { pageResult = null; }
            LocalAssetIndex.Results found = pageResult;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                setBusy(false);
                if (selected == registry && query.equals(name.getText().toString().trim())) {
                    if (found == null) {
                        results.removeAllViews();
                        label(results, "Recherche locale indisponible. Réessayez.");
                    } else {
                        showLocalResults(found);
                        scroll.post(() -> {
                            if (!isDestroyed() && !isFinishing() && selected == registry
                                    && query.equals(name.getText().toString().trim())) {
                                scroll.scrollTo(0, results.getTop());
                            }
                        });
                    }
                }
            });
        });
    }

    void showLocalResults(LocalAssetIndex.Results found) {
        results.removeAllViews();
        label(results, "Registre local · " + found.total() + " correspondance(s)");
        addPageControls(found, false);
        for (LocalAssetIndex.Entry entry : found.entries()) {
            TextView detail = label(results, entry.name() + "\n" + entry.ticker() + " · " + entry.market()
                    + (entry.isin().isEmpty() ? "" : "\nISIN : " + entry.isin())
                    + (entry.cik().isEmpty() ? "" : "\nCIK : " + entry.cik()));
            detail.setTextIsSelectable(true);
            if (registry != null) {
                String classification = registry.classification(entry, java.time.LocalDate.now(java.time.ZoneId.of("Asia/Taipei")));
                if (!classification.isEmpty()) label(results, classification);
            }
            String key = registry == null ? "" : registry.index().analysisKey(entry);
            if (!key.isEmpty()) {
                Button selected = OrionUi.button(this, "Analyser " + key);
                selected.setOnClickListener(v -> startActivity(ResearchActivity.forSelection(this, key)));
                results.addView(selected);
                if (!TwseDailyQuote.codeForRegistryKey(key).isEmpty()) {
                    Button quote = OrionUi.button(this, "Consulter la clôture officielle " + key);
                    quote.setOnClickListener(v -> startActivity(TwseQuoteActivity.forRegistrySelection(this, key)));
                    results.addView(quote);
                    addPilotPositionButton(key);
                }
            } else if (!HistorySelection.key(entry.market(), entry.ticker()).isEmpty()) {
                label(results, "Clé ambiguë dans le registre : vérifier le titre et le fournisseur avant un import libre.");
            }
        }
        if (!found.entries().isEmpty()) {
            label(results, "Vérifier l’identité, la devise et la place auprès du fournisseur de cours. Ce registre ne fournit aucun prix. Choisir un résultat précis pour contrôler la correspondance littérale de son historique, ou utiliser l’import libre ci-dessous.");
            Button analysis = OrionUi.button(this, "Analyser un historique autorisé");
            analysis.setOnClickListener(v -> startActivity(new Intent(this, ResearchActivity.class)));
            results.addView(analysis);
        }
        addPageControls(found, true);
    }

    private void addPageControls(LocalAssetIndex.Results found, boolean bottom) {
        if (found.pages() <= 1) return;
        label(results, "Page " + (found.page() + 1) + " / " + found.pages());
        String suffix = bottom ? " (bas de page)" : "";
        if (found.page() > 0) {
            Button previous = OrionUi.button(this, "Page précédente du registre" + suffix);
            previous.setOnClickListener(v -> searchLocal(found.page() - 1));
            results.addView(previous);
        }
        if (found.page() + 1 < found.pages()) {
            Button next = OrionUi.button(this, "Page suivante du registre" + suffix);
            next.setOnClickListener(v -> searchLocal(found.page() + 1));
            results.addView(next);
        }
    }

    @Override protected void onDestroy() {
        RegistryRun run = activeRegistry;
        activeRegistry = null;
        if (run != null) {
            ui.removeCallbacks(run.timeout);
            run.task.cancel(true);
        }
        worker.shutdownNow();
        LocalAssetRegistry.forgetCompanySession(companyOwner);
        registry = null;
        super.onDestroy();
    }

    private void showMatches(List<WikidataAssets.Match> matches) {
        results.removeAllViews();
        if (matches == null || matches.isEmpty()) {
            label(results, matches == null ? "Wikidata indisponible. Réessayez plus tard." : "Aucune correspondance.");
            return;
        }
        for (WikidataAssets.Match match : matches) {
            WikidataAssets.Identity identity = match.identity();
            StringBuilder details = new StringBuilder(identity.label()).append(" · ").append(identity.id());
            if (!identity.description().isEmpty()) details.append("\n").append(identity.description());
            if (!match.hasListingMetadata()) details.append("\nCotation non documentée dans ce résultat.");
            if (!match.tickers().isEmpty()) details.append("\nSymboles : ").append(String.join(", ", match.tickers()));
            if (!match.isins().isEmpty()) details.append("\nISIN : ").append(String.join(", ", match.isins()));
            if (!match.exchanges().isEmpty()) details.append("\nMarchés (Wikidata) : ").append(String.join(", ", match.exchanges()));
            label(results, details.toString());
            Button source = OrionUi.button(this, "Voir la fiche " + identity.id());
            source.setOnClickListener(v -> {
                Intent link = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.wikidata.org/wiki/" + identity.id()));
                try {
                    startActivity(link);
                } catch (ActivityNotFoundException e) {
                    label(results, "Aucun navigateur disponible.");
                }
            });
            results.addView(source);
        }
    }

    private TextView label(LinearLayout content, String text) {
        TextView view = new TextView(this);
        view.setText(text);
        OrionUi.note(view);
        content.addView(view);
        return view;
    }
}
