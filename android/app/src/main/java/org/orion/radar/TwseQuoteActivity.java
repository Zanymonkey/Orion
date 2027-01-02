package org.orion.radar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.util.Linkify;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.net.URL;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

public final class TwseQuoteActivity extends Activity {
    static final String LABEL = "Consulter une clôture TWSE (Taïwan)";
    private static final String REGISTRY_KEY = "orion_twse_registry_key";
    private static final String PILOT_KEY = "orion_twse_pilot_key";

    static Intent forPilotSelection(Context context, String key) {
        return new Intent(context, TwseQuoteActivity.class).putExtra(PILOT_KEY, key);
    }
    static Intent forRegistrySelection(Context context, String key) {
        return new Intent(context, TwseQuoteActivity.class).putExtra(REGISTRY_KEY, key);
    }

    private static final int MAX_BYTES = 1_000_000;
    private static final String ERROR = "Impossible de lire l’export officiel TWSE. Réessaie plus tard.";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    // Shared across screens, guarded by the same monitor as cache writes and erase.
    private static long eraseRevision;
    private static final String MANUAL_READ_CANCELLED =
            "Lecture annulée : les clôtures ont été effacées ou la lecture a été interrompue. Relire le flux.";

    static synchronized long manualReadRevision() { return eraseRevision; }
    static synchronized boolean manualReadCurrent(long lease) { return lease == eraseRevision; }
    record Fetched(TwseDailyQuote quote, String hash, String text) {}

    private TextView archiveSummaryView;
    private TextView displayedQuote;
    private Button displayedAssociation;
    // Main-thread state only: a displayed read belongs to the erase generation.
    private long displayedRevision = -1;
    private boolean archiveViewActive;
    private java.time.LocalDate archiveRenderedDay;
    private final android.os.Handler archiveUi = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable archiveUpdate = () -> {
        if (archiveViewActive) renderArchiveSummary();
    };
    // Only reparse retained archives when the Taipei civil date actually changes.
    // The local UI tick never schedules a network job or writes preferences.
    private final Runnable archiveClockTick = new Runnable() {
        @Override public void run() {
            if (!archiveViewActive) return;
            refreshArchiveClock(Instant.now());
            archiveUi.postDelayed(this, 60_000);
        }
    };
    private final SharedPreferences.OnSharedPreferenceChangeListener archiveChanges = (store, key) -> {
        if (!archiveViewActive) return;
        // A collection may update both histories and its status in one burst.
        // Re-read local state on the main queue, without starting a network job.
        archiveUi.removeCallbacks(archiveUpdate);
        archiveUi.post(archiveUpdate);
    };

    // Same local inventory in the widget and the full in-app view, without network.
    static String archiveSummary(Context context, Instant now) {
        try {
            var archive = cachePrefs(context).getAll();
            var today = TwseDailyQuote.marketDate(now);
            return TwseArchiveRefresh.state(context, today).compact()
                    + "\nTSMC : " + TwseQuoteCache.widgetHistory(archive.get(historyKey("2330")), "2330", today)
                    + "\nHon Hai : " + TwseQuoteCache.widgetHistory(archive.get(historyKey("2317")), "2317", today)
                    + "\nMediaTek (manuel) : " + TwseQuoteCache.widgetHistory(archive.get(historyKey("2454")), "2454", today)
                    + "\nSeuil " + TwseQuoteCache.MIN_HISTORY + " · descriptif";
        } catch (RuntimeException unavailable) { return "Archives locales indisponibles."; }
    }

    private void renderArchiveSummary() {
        renderArchiveSummaryAt(Instant.now());
    }

    private void renderArchiveSummaryAt(Instant now) {
        archiveRenderedDay = TwseDailyQuote.marketDate(now);
        if (archiveSummaryView != null) archiveSummaryView.setText(archiveSummary(this, now));
        invalidateErasedDisplay();
    }

    void refreshArchiveClock(Instant now) {
        if (!TwseDailyQuote.marketDate(now).equals(archiveRenderedDay)) renderArchiveSummaryAt(now);
    }

    private void invalidateErasedDisplay() {
        if (displayedRevision < 0 || manualReadCurrent(displayedRevision)) return;
        displayedRevision = -1;
        displayedAssociation.setEnabled(false);
        displayedAssociation.setOnClickListener(null);
        displayedQuote.setText("Clôture masquée : les données locales ont été effacées ou leur effacement a été demandé. Relire le flux ou la copie locale.");
    }

    @Override protected void onResume() {
        super.onResume();
        archiveViewActive = true;
        cachePrefs(this).registerOnSharedPreferenceChangeListener(archiveChanges);
        TwseArchiveRefresh.prefs(this).registerOnSharedPreferenceChangeListener(archiveChanges);
        renderArchiveSummary();
        archiveUi.removeCallbacks(archiveClockTick);
        archiveUi.postDelayed(archiveClockTick, 60_000);
    }

    @Override protected void onPause() {
        archiveViewActive = false;
        cachePrefs(this).unregisterOnSharedPreferenceChangeListener(archiveChanges);
        TwseArchiveRefresh.prefs(this).unregisterOnSharedPreferenceChangeListener(archiveChanges);
        archiveUi.removeCallbacks(archiveUpdate);
        archiveUi.removeCallbacks(archiveClockTick);
        super.onPause();
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(OrionUi.INK);
        scroll.addView(root);
        label(root, LABEL).setTextSize(22);
        label(root, "Actions · Taïwan · TWD. Hon Hai et MediaTek en consultation seule. Le code reste local.");
        EditText code = new EditText(this);
        code.setSingleLine(true);
        code.setHint("Code TWSE, par exemple 2330");
        code.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});
        code.setId(R.id.twse_quote_code);
        String selectedCode = TwseDailyQuote.codeForRegistryKey(getIntent().getStringExtra(REGISTRY_KEY));
        boolean pilot = selectedCode.isEmpty();
        if (pilot) selectedCode = TwseDailyQuote.codeForRegistryKey(getIntent().getStringExtra(PILOT_KEY));
        if (!selectedCode.isEmpty()) {
            code.setText(selectedCode);
            label(root, (pilot ? "Cotation choisie dans le pilote TWSE : XTAI:" : "Repère déclaré du registre : XTAI:") + selectedCode
                    + ". Vérifiez le titre et la devise TWD. Aucune lecture avant votre action.");
        }
        OrionUi.input(code);
        OrionUi.add(root, code, 10);
        LinearLayout choices = OrionUi.fold(root, "Choisir un titre de Taïwan");
        java.util.List<Button> shortcuts = new java.util.ArrayList<>();
        String[] pilotCodes = {"2330", "2317", "2454"};
        String[] pilotLabels = {"TSMC (2330)", "Hon Hai (2317)", "MediaTek (2454)"};
        for (int index = 0; index < pilotCodes.length; index++) {
            String symbol = pilotCodes[index];
            Button shortcut = OrionUi.button(this, pilotLabels[index]);
            shortcut.setOnClickListener(v -> {
                if (code.isEnabled()) code.setText(symbol);
            });
            shortcuts.add(shortcut);
            choices.addView(shortcut);
        }
        Button load = OrionUi.button(this, "Lire la dernière séance publiée");
        OrionUi.primary(load);
        root.addView(load);
        Button cached = OrionUi.button(this, "Voir la dernière clôture conservée");
        root.addView(cached);
        TextView result = label(root, "");
        Button associate = OrionUi.button(this, "Associer cette clôture à une position locale");
        associate.setEnabled(false);
        root.addView(associate);
        Button analysis = OrionUi.button(this, "Analyser un historique autorisé pour ce code");
        analysis.setEnabled(!HistorySelection.historyKeyForCode(code.getText().toString()).isEmpty());
        analysis.setOnClickListener(v -> {
            String key = HistorySelection.historyKeyForCode(code.getText().toString());
            if (!key.isEmpty()) startActivity(ResearchActivity.forSelection(this, key));
        });
        root.addView(analysis);
        label(root, "15 séances requises pour l’analyse. Jusqu’à 250 conservées localement. Aucun signal sur les cours bruts.");
        LinearLayout archives = OrionUi.fold(root, "Archives et collecte");
        archiveSummaryView = label(archives, "");
        Button refreshArchives = OrionUi.button(this, "Relire les archives locales (hors connexion)");
        refreshArchives.setOnClickListener(v -> renderArchiveSummary());
        archives.addView(refreshArchives);
        Button settings = OrionUi.button(this, "Réglages de collecte et du widget");
        settings.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class).putExtra("orion_page", HomeDashboard.SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)));
        archives.addView(settings);
        Button forget = OrionUi.button(this, "Effacer les clôtures conservées");
        archives.addView(forget);
        label(archives, "L’effacement désactive aussi la collecte automatique et supprime les historiques TWSE conservés sur cet appareil. Si une séance exige une vérification, la confirmation de sa base de prix est retirée ; la position et ses seuils sont conservés.");
        displayedQuote = result;
        displayedAssociation = associate;
        code.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                associate.setEnabled(false);
                associate.setOnClickListener(null);
                analysis.setEnabled(code.isEnabled() && !HistorySelection.historyKeyForCode(s.toString()).isEmpty());
                displayedRevision = -1;
                result.setText("");
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        cached.setOnClickListener(v -> {
            associate.setEnabled(false);
            associate.setOnClickListener(null);
            String symbol = code.getText().toString().trim().toUpperCase(Locale.ROOT);
            displayedRevision = manualReadRevision();
            String text = cacheText(this, symbol, TwseDailyQuote.marketDate(Instant.now()));
            result.setText(text.isEmpty() ? "Aucune copie locale exploitable pour ce code." : text);
            if (text.isEmpty()) displayedRevision = -1;
            invalidateErasedDisplay();
        });
        forget.setOnClickListener(v -> {
            displayedRevision = -1;
            associate.setEnabled(false);
            associate.setOnClickListener(null);
            result.setText(clearCache(this) ? "Clôtures conservées effacées." : "Effacement non confirmé.");
            renderArchiveSummary();
            OrionWidget.renderAll(this);
        });
        TextView attribution = label(OrionUi.fold(root, "Sources et licence TWSE"), "Taiwan Stock Exchange / Securities and Futures Bureau (FSC) · "
                + "Daily Trading Information of Listed Stocks, jeu nº 11549 (année de la séance)\n"
                + TwseDailyQuote.DATASET + "\nSecours clôture seule : " + TwseCloseOnly.DATASET + "\nOpen Government Data License v1.0 : " + TwseDailyQuote.LICENSE
                + "\nTransformation : extrait OHLC, date convertie, aucune correction des cours.");
        Linkify.addLinks(attribution, Linkify.WEB_URLS);
        load.setOnClickListener(v -> {
            displayedRevision = -1;
            associate.setEnabled(false);
            associate.setOnClickListener(null);
            String symbol = code.getText().toString().trim().toUpperCase(Locale.ROOT);
            if (!TwseDailyQuote.validCode(symbol)) {
                result.setText("Saisir un code coté au TWSE (4 à 6 chiffres, suffixe éventuel).");
                return;
            }
            if (!TwseDailyQuote.hasVerifiedTwd(symbol)) {
                result.setText(TwseDailyQuote.UNVERIFIED_CURRENCY);
                return;
            }
            load.setEnabled(false);
            code.setEnabled(false);
            for (Button shortcut : shortcuts) shortcut.setEnabled(false);
            analysis.setEnabled(false);
            cached.setEnabled(false);
            forget.setEnabled(false);
            result.setText("Lecture de la dernière séance disponible…");
            final long lease = manualReadRevision();
            worker.execute(() -> {
                Fetched online = manualReadCurrent(lease)
                        ? lookup(symbol, TwseQuoteActivity::fetch, Clock.systemUTC())
                        : failure(MANUAL_READ_CANCELLED);
                Fetched value = withLocalCache(this, symbol, online,
                        TwseDailyQuote.marketDate(Instant.now()), lease);
                OrionWidget.renderAll(this);
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    result.setText(value.text());
                    load.setEnabled(true);
                    code.setEnabled(true);
                    for (Button shortcut : shortcuts) shortcut.setEnabled(true);
                    renderArchiveSummary();
                    analysis.setEnabled(!HistorySelection.historyKeyForCode(code.getText().toString()).isEmpty());
                    cached.setEnabled(true);
                    forget.setEnabled(true);
                    if (!manualReadCurrent(lease)) {
                        result.setText(MANUAL_READ_CANCELLED);
                        return;
                    }
                    displayedRevision = lease;
                    TwseDailyQuote q = value.quote();
                    if (q != null && q.session().isAfter(TwseDailyQuote.marketDate(Instant.now()))) {
                        result.setText("Date de séance future : vérifier l’horloge et relire le flux.");
                        return;
                    }
                    if (q == null || !q.canAssociate(TwseDailyQuote.marketDate(Instant.now()))) return;
                    associate.setEnabled(true);
                    associate.setOnClickListener(button -> {
                        if (!manualReadCurrent(lease)
                                || !symbol.equals(code.getText().toString().trim().toUpperCase(Locale.ROOT))
                                || !q.canAssociate(TwseDailyQuote.marketDate(Instant.now()))) {
                            associate.setEnabled(false);
                            result.setText("Relire la séance pour ce code avant association.");
                            return;
                        }
                        new AlertDialog.Builder(this).setTitle("Confirmer la base de prix")
                                .setMessage("XTAI:" + q.code() + " · " + q.session() + " · " + q.close().toPlainString()
                                        + " TWD non ajustés. Vérifier que les prix d’entrée, stop et objectif sont sur la même base. "
                                        + "Aucune mise à jour avant enregistrement explicite de la position.")
                                .setNegativeButton("Annuler", null).setPositiveButton("Continuer", (dialog, which) -> {
                                    if (!manualReadCurrent(lease)
                                            || !symbol.equals(code.getText().toString().trim().toUpperCase(Locale.ROOT))
                                            || !q.canAssociate(TwseDailyQuote.marketDate(Instant.now()))) {
                                        associate.setEnabled(false);
                                        result.setText("Relire la séance pour ce code avant association.");
                                        return;
                                    }
                                    try { startActivity(PositionsActivity.forTwse(this, q, value.hash())); }
                                    catch (IllegalArgumentException ex) { result.setText(ex.getMessage()); associate.setEnabled(false); }
                                }).show();
                    });
                });
            });
        });
        OrionUi.install(this, scroll);
    }

    private static Fetched failure(String text) { return new Fetched(null, "", text); }

    static SharedPreferences cachePrefs(Context context) {
        return context.getSharedPreferences("twse_primary_cache_v1", Context.MODE_PRIVATE);
    }

    static synchronized boolean clearCache(Context context) {
        // Even a failed erase invalidates earlier requests; only a new explicit
        // read may write again. The automatic archive has its own consent lease.
        eraseRevision++;
        try {
            // Revoke collection before erasing so a pending background read cannot restore it.
            if (!TwseArchiveRefresh.setEnabled(context, false)) return false;
            // Invalidate any blocked confirmation before losing its review evidence.
            if (!new PositionBook(context).invalidateTwseBasisBeforeCacheErase(Instant.now())) return false;
            // Explicit removals notify listeners even on Android 8 (clear() does not).
            SharedPreferences store = cachePrefs(context);
            SharedPreferences.Editor editor = store.edit();
            for (String key : store.getAll().keySet()) editor.remove(key);
            return editor.commit();
        }
        catch (RuntimeException unavailable) { return false; }
    }

    static String cacheText(Context context, String symbol, LocalDate today) {
        if (!TwseDailyQuote.hasVerifiedTwd(symbol)) return "";
        try {
            var entry = TwseQuoteCache.visible(cachePrefs(context).getAll().get(symbol), symbol, today);
            return entry == null ? "" : entry.display(today);
        } catch (RuntimeException unavailable) { return ""; }
    }

    private static Fetched readOnlyWithCache(Context context, String symbol, String message, LocalDate today) {
        String previous = cacheText(context, symbol, today);
        return failure(message + (previous.isEmpty() ? "" : "\n\n" + previous));
    }

    static String historyKey(String symbol) { return "history:" + symbol; }

    static TwseQuoteCache.HistoryStatus historyStatus(Context context, String symbol, LocalDate today) {
        try {
            return TwseQuoteCache.historyStatus(cachePrefs(context).getAll().get(historyKey(symbol)), symbol, today);
        } catch (RuntimeException unavailable) {
            return TwseQuoteCache.unavailableHistory();
        }
    }

    // Same descriptive JSON contract as the private Python exporter. No network,
    // no automatic publication, and no association to the portfolio.
    static InputStream historyInput(Context context, String symbol, LocalDate today) throws IOException {
        return new ByteArrayInputStream(historyBytes(context, symbol, today, false));
    }

    private static byte[] historyBytes(Context context, String symbol, LocalDate today,
                                       boolean requireUsableExport) throws IOException {
        try {
            var entries = TwseQuoteCache.history(cachePrefs(context).getAll().get(historyKey(symbol)), symbol, today);
            if (requireUsableExport && entries.size() < TwseQuoteCache.MIN_HISTORY)
                throw new IOException("Historique local insuffisant.");
            JSONArray bars = new JSONArray();
            for (var entry : entries) {
                TwseDailyQuote q = entry.quote();
                bars.put(new JSONObject().put("date", q.session().toString())
                        .put("open", q.open().doubleValue()).put("high", q.high().doubleValue())
                        .put("low", q.low().doubleValue()).put("close", q.close().doubleValue())
                        .put("csv_sha256", entry.hash())
                        .put("comparison_hint", q.comparison().name().toLowerCase(Locale.ROOT)));
            }
            JSONObject data = new JSONObject().put("symbol", "XTAI:" + symbol).put("currency", "TWD")
                    .put("source", PriceHistory.TWSE_ARCHIVE_SOURCE).put("adjusted", false).put("bars", bars);
            return data.toString().getBytes(StandardCharsets.UTF_8);
        } catch (JSONException | RuntimeException invalid) {
            throw new IOException("Historique local indisponible.");
        }
    }

    @FunctionalInterface interface HistoryOutput { OutputStream open() throws IOException; }

    // Validate and capture one bounded snapshot before opening the destination.
    // Success requires write, flush and close; a provider may leave a partial
    // file on failure. No access to positions or other preferences.
    static void writeHistory(Context context, String symbol, LocalDate today, HistoryOutput destination)
            throws IOException {
        writeHistory(context, symbol, today, destination, manualReadRevision());
    }

    static void writeHistory(Context context, String symbol, LocalDate today, HistoryOutput destination,
                             long revision) throws IOException {
        requireExportRevision(revision);
        byte[] payload = historyBytes(context, symbol, today, true);
        requireExportRevision(revision);
        try (OutputStream output = destination.open()) {
            if (output == null) throw new IOException("Destination indisponible.");
            requireExportRevision(revision);
            output.write(payload);
            requireExportRevision(revision);
            output.flush();
            requireExportRevision(revision);
        }
        // A provider may block in close or have already persisted bytes.
        // Never claim a successful export after revocation; no rollback is promised.
        requireExportRevision(revision);
    }

    private static void requireExportRevision(long revision) throws IOException {
        if (!manualReadCurrent(revision) || Thread.currentThread().isInterrupted())
            throw new IOException("Export interrompu ou archives effacées.");
    }

    // Only a primary response may enter the cache. Reading the cache never
    // returns a quote object to the association handler or the positions book.
    static synchronized Fetched withLocalCache(Context context, String symbol, Fetched value,
                                               LocalDate today, long lease) {
        if (!manualReadCurrent(lease) || Thread.currentThread().isInterrupted())
            return failure(MANUAL_READ_CANCELLED);
        return withLocalCache(context, symbol, value, today);
    }

    static synchronized Fetched withLocalCache(Context context, String symbol, Fetched value, LocalDate today) {
        if (value.quote() == null) return readOnlyWithCache(context, symbol, value.text(), today);
        TwseDailyQuote quote = value.quote();
        if (!symbol.equals(quote.code()) || quote.session().isAfter(today))
            return failure("Identité ou date de séance incohérente. Relire le flux officiel.");
        var incoming = new TwseQuoteCache.Entry(quote, value.hash());
        try {
            SharedPreferences store = cachePrefs(context);
            if (!TwseQuoteCache.canReplace(store.getAll().get(symbol), incoming, today))
                return readOnlyWithCache(context, symbol,
                        "Réponse principale antérieure à la copie conservée ou invalide. Vérifier la date et l’horloge.", today);
            var editor = store.edit().putString(symbol, incoming.encode());
            String note;
            try {
                String history = TwseQuoteCache.appendHistory(store.getAll().get(historyKey(symbol)), incoming, today);
                int count = TwseQuoteCache.history(history, symbol, today).size();
                editor.putString(historyKey(symbol), history);
                note = "\nHistorique local : " + count + " séance(s) conservée(s), 250 maximum.";
            } catch (IllegalArgumentException invalid) {
                // Preserve the last historical state on conflicts or corruption;
                // do not change the existing live quote and cache contract.
                note = "\nHistorique local non modifié : conflit, date ou données conservées invalides.";
            }
            if (editor.commit()) return new Fetched(quote, value.hash(), value.text() + note);
        } catch (RuntimeException unavailable) { /* Valid live quote remains usable. */ }
        return new Fetched(quote, value.hash(), value.text() + "\nCopie locale non confirmée.");
    }

    record Csv(String text, String hash) {}

    @FunctionalInterface interface QuoteReader { Csv get(String url, boolean primary) throws Exception; }

    static final class PrimaryUnavailable extends IOException {
        private static final long serialVersionUID = 1L;
        PrimaryUnavailable() { super("TWSE primary temporarily unavailable"); }
    }

    static Csv fetch(String url, boolean primary) throws Exception {
        HttpsURLConnection connection = (HttpsURLConnection) new URL(url).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(7_000);
        connection.setReadTimeout(7_000);
        connection.setUseCaches(false);
        connection.setRequestProperty("Accept", "text/csv, text/plain");
        try {
            int response = connection.getResponseCode();
            if (response != 200) {
                if (primary && TwseCloseOnly.canFallbackForHttp(response,
                        connection.getHeaderField("Retry-After") != null)) throw new PrimaryUnavailable();
                throw new IOException("TWSE HTTP " + response);
            }
            long deadline = SystemClock.elapsedRealtime() + 15_000;
            try (InputStream input = connection.getInputStream(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                for (int count; (count = input.read(buffer)) != -1;) {
                    if (Thread.currentThread().isInterrupted() || count > MAX_BYTES - output.size())
                        throw new IOException("TWSE response incomplete or oversized");
                    if (SystemClock.elapsedRealtime() > deadline) throw new SocketTimeoutException("TWSE body deadline");
                    output.write(buffer, 0, count);
                }
                byte[] bytes = output.toByteArray();
                String csv = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
                byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
                StringBuilder hex = new StringBuilder(64);
                for (byte b : digest) hex.append(Character.forDigit((b & 0xff) >>> 4, 16))
                        .append(Character.forDigit(b & 15, 16));
                return new Csv(csv, hex.toString());
            }
        } finally { connection.disconnect(); }
    }

    static Fetched lookup(String symbol, QuoteReader reader, Clock clock) {
        if (!TwseDailyQuote.hasVerifiedTwd(symbol)) return failure(TwseDailyQuote.UNVERIFIED_CURRENCY);
        try {
            Csv csv = reader.get(TwseDailyQuote.URL, true);
            LocalDate now = TwseDailyQuote.marketDate(clock.instant());
            TwseDailyQuote quote = TwseDailyQuote.lookup(new StringReader(csv.text()), symbol, now);
            return new Fetched(quote, csv.hash(), quote.display(now, csv.hash()));
        } catch (PrimaryUnavailable | SocketTimeoutException temporary) {
            if (Thread.currentThread().isInterrupted() || !TwseDailyQuote.isPositionPilot(symbol)) return failure(ERROR);
            try {
                Csv csv = reader.get(TwseCloseOnly.URL, false);
                TwseCloseOnly quote = TwseCloseOnly.lookup(new StringReader(csv.text()), symbol,
                        TwseDailyQuote.marketDate(clock.instant()));
                return failure("XTAI:" + quote.code() + " · Séance " + quote.session() + " (Taïwan)"
                        + "\nClôture publiée : " + quote.close().toPlainString() + " TWD"
                        + "\nJeu TWSE 11548 de secours : une clôture uniquement, pas d’association à une position."
                        + "\nSHA-256 de l’export : " + csv.hash());
            } catch (Exception unavailable) {
                return failure(ERROR);
            }
        } catch (IllegalArgumentException e) {
            return failure("Aucune clôture exploitable : " + e.getMessage());
        } catch (Exception e) {
            return failure(ERROR);
        }
    }

    private TextView label(LinearLayout root, String text) {
        TextView label = new TextView(this);
        label.setText(text);
        OrionUi.note(label);
        root.addView(label);
        return label;
    }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }
}
