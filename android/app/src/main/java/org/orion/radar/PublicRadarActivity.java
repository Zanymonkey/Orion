package org.orion.radar;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Offline access to the already collected public titles, never a financial recommendation. */
public final class PublicRadarActivity extends Activity implements SharedPreferences.OnSharedPreferenceChangeListener {
    static final String LABEL = "Consulter les titres du radar";
    private SharedPreferences cache;
    private LinearLayout entries;
    private EditText search;
    private Button watch;
    private Button fedConsent;
    private LinearLayout fedEntries;
    private boolean fedScheduled;
    private TextView watchStatus;
    private String pendingWatch;
    private static final int REQUEST_WATCH = 1054;
    private ScrollView scroll;
    private int page;
    private boolean expanded;
    private List<String> renderedStatus = List.of(), renderedDetails = List.of();
    private final Handler foreground = new Handler(Looper.getMainLooper());
    private final Runnable freshnessTick = new Runnable() {
        @Override public void run() {
            refreshFreshness(Instant.now());
            foreground.postDelayed(this, 60_000);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(20 * getResources().getDisplayMetrics().density);
        root.setPadding(padding, padding, padding, padding);
        root.setBackgroundColor(OrionUi.INK);
        scroll.addView(root);
        LinearLayout bar = OrionUi.add(root, OrionUi.box(this, true), 0);
        OrionUi.fill(bar, OrionUi.text(this, "Radar", 24, OrionUi.WHITE, true));
        Button refresh = OrionUi.button(this, "Actualiser le radar");
        refresh.setOnClickListener(v -> OrionWidget.requestRefresh(this));
        bar.addView(refresh, OrionUi.WRAP, OrionUi.WRAP);
        Button home = OrionUi.button(this, "Accueil ORION");
        home.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)));
        label(root, "Actualités publiques non vérifiées. Aucun signal de trading.");
        search = new EditText(this);
        search.setHint("Filtrer les titres et sources");
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(RadarHeadlineSearch.MAX_QUERY)});
        // Ask the input service not to learn private local search terms (best effort).
        search.setImeOptions(search.getImeOptions() | android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        search.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        search.setSaveEnabled(false);
        root.setFocusableInTouchMode(true);
        root.requestFocus();
        OrionUi.input(search);
        OrionUi.add(root, search, 12);
        watch = OrionUi.button(this, "");
        watch.setOnClickListener(v -> toggleWatch());
        OrionUi.add(root, watch, 8);
        watchStatus = label(root, "");
        if (getIntent().getBooleanExtra("show_private_watch", false))
            search.setText(RadarWatch.query(this));
        LinearLayout fedPanel = OrionUi.fold(root, "Source directe · Fed");
        fedConsent = OrionUi.button(this, "");
        fedConsent.setOnClickListener(v -> {
            boolean enable = !FedDirect.enabled(cache.getAll());
            fedScheduled = enable && FedDirect.setEnabled(this, true);
            if (!enable) FedDirect.setEnabled(this, false);
            renderFed(Instant.now());
            OrionWidget.renderAll(this);
        });
        OrionUi.add(fedPanel, fedConsent, 8);
        fedEntries = OrionUi.add(fedPanel, OrionUi.box(this, false), 0);
        entries = new LinearLayout(this);
        entries.setOrientation(LinearLayout.VERTICAL);
        root.addView(entries);
        OrionUi.add(root, home, 8);
        cache = getSharedPreferences(OrionWidget.CACHE, MODE_PRIVATE);
        OrionUi.install(this, scroll);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                page = 0;
                render();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
    }

    private void updateWatch() {
        String active = RadarWatch.query(this);
        watch.setText(active.isEmpty() ? "Surveiller ce filtre" : "Arrêter la veille et effacer le filtre");
        watchStatus.setText(active.isEmpty()
                ? "Filtre local · Notifications pour les titres de moins de 3 h."
                : (RadarWatch.restore(this) ? "Veille locale demandée, rythme horaire selon Android. Filtre : "
                    : "Veille interrompue. Vérifie les notifications Android. Filtre : ") + active);
    }

    private void toggleWatch() {
        if (!RadarWatch.query(this).isEmpty()) {
            RadarWatch.disable(this);
            updateWatch();
            return;
        }
        String q = search.getText().toString().trim();
        if (!new RadarHeadlineSearch(q).active()) {
            watchStatus.setText("Saisis un mot ou une source à surveiller.");
            return;
        }
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pendingWatch = q;
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, REQUEST_WATCH);
            return;
        }
        startWatch(q);
    }

    private void startWatch(String q) {
        if (RadarWatch.enable(this, q)) updateWatch();
        else watchStatus.setText("Veille non activée. Vérifie les notifications Android et réessaie.");
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != REQUEST_WATCH) return;
        String q = pendingWatch;
        pendingWatch = null;
        if (q != null && results.length == 1 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED)
            startWatch(q);
        else updateWatch();
    }

    @Override protected void onStart() {
        super.onStart();
        updateWatch();
        fedScheduled = FedDirect.restore(this);
        cache.registerOnSharedPreferenceChangeListener(this);
        render();
        foreground.removeCallbacks(freshnessTick);
        foreground.postDelayed(freshnessTick, 60_000);
    }

    @Override protected void onStop() {
        foreground.removeCallbacks(freshnessTick);
        cache.unregisterOnSharedPreferenceChangeListener(this);
        super.onStop();
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (key == null || key.startsWith("radar_")) render();
    }

    private void render() {
        Instant now = Instant.now();
        renderFed(now);
        renderAt(now, false);
    }

    // Only re-evaluate the local display: no network request or background job.
    // Avoid replacing article views on ordinary ticks, preserving reading and focus.
    void refreshFreshness(Instant now) {
        renderFed(now);
        renderAt(now, true);
    }

    private void renderFed(Instant now) {
        var snapshot = cache.getAll();
        boolean enabled = FedDirect.enabled(snapshot);
        fedConsent.setText(enabled ? "Arrêter la collecte Fed et effacer ses titres" : "Activer la collecte Fed directe");
        fedEntries.removeAllViews();
        if (!enabled) {
            label(fedEntries, "Option : consulter les titres de politique monétaire de la Fed directement sur cet appareil, au plus une fois par heure. Aucun filtre privé envoyé. La Fed reçoit les métadonnées réseau habituelles (dont l’adresse IP).");
            return;
        }
        label(fedEntries, "Source officielle directe · indépendante du bulletin hébergé · aucun signal financier.");
        label(fedEntries, fedScheduled ? "Collecte horaire demandée à Android (non garantie)." : "Planification non confirmée.");
        label(fedEntries, FedDirect.summary(snapshot, now));
        for (var row : FedDirect.cached(snapshot, now)) {
            label(fedEntries, "\n" + row.title()).setTextSize(18);
            label(fedEntries, "Publié : " + OrionUi.local(row.published()));
            Button link = OrionUi.button(this, "Lire sur federalreserve.gov");
            link.setContentDescription("Lire sur federalreserve.gov · " + row.title());
            link.setOnClickListener(v -> open(AlertSourceLink.parse(row.url())));
            OrionUi.add(fedEntries, link, 8);
        }
    }

    private void renderAt(Instant now, boolean onlyIfStatusChanged) {
        var snapshot = cache.getAll();
        List<String> status = new ArrayList<>(), detail = new ArrayList<>();
        status.add(WidgetStatus.radarCachedSummary(snapshot, now)
                + WidgetStatus.refreshFailureSuffix(snapshot.get("radar_error")));
        detail.add(WidgetStatus.radarReception(snapshot, now));
        detail.add(RadarAttempt.summary(snapshot, now));
        detail.add(RadarHealth.details(snapshot.get("radar_sources"), snapshot.get("radar_date"), now));
        detail.add(RadarTpexCoverage.text(snapshot, now));
        if (AlertPolicy.hasRefreshError(snapshot.get(RadarHeadlines.ERROR)))
            status.add("Dernière mise à jour des titres en échec ; copie précédente si disponible.");
        RadarHeadlines.Bulletin bulletin = RadarHeadlines.cached(snapshot, now);
        var sourceAvailability = bulletin == null ? java.util.Collections.<String, Boolean>emptyMap()
                : RadarHealth.headlineSources(snapshot, bulletin.checked(), now);
        if (bulletin == null) {
            status.add("Aucune copie de titres exploitable sur cet appareil.");
        } else {
            status.add("Copie locale du bulletin : " + WidgetStatus.freshness(bulletin.checked().toString(), now, 3));
            detail.add(RadarHeadlines.reception(snapshot, now));
            String notice = WidgetStatus.radarHeadlineCoverageNotice(bulletin.checked(), snapshot, now, !sourceAvailability.isEmpty());
            if (!notice.isEmpty()) status.add(notice);
        }
        if (onlyIfStatusChanged && status.equals(renderedStatus) && detail.equals(renderedDetails)) return;
        renderedDetails = detail;
        renderedStatus = status;
        entries.removeAllViews();
        Button toggle = OrionUi.add(entries, OrionUi.button(this, expanded ? "Masquer les détails" : "Détails des sources"), 10);
        LinearLayout diagnostics = OrionUi.add(entries, OrionUi.box(this, false), 0);
        diagnostics.setVisibility(expanded ? android.view.View.VISIBLE : android.view.View.GONE);
        toggle.setOnClickListener(v -> {
            expanded = !expanded;
            diagnostics.setVisibility(expanded ? android.view.View.VISIBLE : android.view.View.GONE);
            toggle.setText(expanded ? "Masquer les détails" : "Détails des sources");
        });
        // Keep failures and freshness visible, with verbose provenance one tap away.
        for (String line : detail) label(diagnostics, line);
        for (String line : status) label(entries, line);
        if (bulletin == null) {
            page = 0;
            return;
        }
        if (bulletin.headlines().isEmpty()) label(entries, "Aucun titre dans cette copie du bulletin.");
        else label(diagnostics, bulletin.headlines().size() + " titres disponibles en cache (maximum 500, dans la limite de taille). Les dates de publication sont distinctes du contrôle ; les dates inconnues sont classées après les titres datés.");
        RadarHeadlineSearch filter = new RadarHeadlineSearch(search.getText().toString());
        var results = filter.select(bulletin.headlines(), RadarHeadlines.Headline::title, RadarHeadlines.Headline::source, page);
        page = results.page();
        if (filter.active()) {
            label(entries, results.total() + " résultat(s) sur " + bulletin.headlines().size() + " titres en cache local.");
            if (results.total() == 0) label(entries, "Aucun titre correspondant dans cette copie locale.");
        }
        if (results.total() > RadarHeadlineSearch.MAX_VISIBLE) {
            int start = page * RadarHeadlineSearch.MAX_VISIBLE;
            int end = start + results.visible().size();
            label(entries, "Titres " + (start + 1) + " à " + end + " sur " + results.total());
            addPageControls(end, results.total(), false);
        }
        for (RadarHeadlines.Headline row : results.visible()) {
            label(entries, "\n" + row.title()).setTextSize(18);
            String date = row.published() == null ? RadarHeadlines.publicationLabel(null) : OrionUi.local(row.published());
            label(entries, row.source() + " · " + date
                    + "\n" + RadarHealth.headlineSourceNotice(sourceAvailability, row.source()));
            if (row.link() != null) {
                Button link = OrionUi.button(this, "");
                link.setAllCaps(false);
                link.setText("Lien externe · " + row.link().host());
                link.setContentDescription("Lien externe · " + row.link().host() + " · " + row.title());
                link.setOnClickListener(v -> open(row.link()));
                entries.addView(link);
            }
        }
        if (results.total() > RadarHeadlineSearch.MAX_VISIBLE)
            addPageControls(page * RadarHeadlineSearch.MAX_VISIBLE + results.visible().size(), results.total(), true);
    }

    private void addPageControls(int end, int total, boolean bottom) {
        String suffix = bottom ? " (bas de page)" : "";
        LinearLayout navigation = new LinearLayout(this);
        navigation.setOrientation(LinearLayout.HORIZONTAL);
        Button previous = OrionUi.button(this, "Page précédente" + suffix);
        previous.setEnabled(page > 0);
        previous.setOnClickListener(v -> movePage(-1));
        navigation.addView(previous, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        Button next = OrionUi.button(this, "Page suivante" + suffix);
        next.setEnabled(end < total);
        next.setOnClickListener(v -> movePage(1));
        navigation.addView(next, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        entries.addView(navigation);
    }

    private void movePage(int delta) {
        page = Math.max(0, page + delta);
        render();
        scroll.scrollTo(0, 0);
    }

    private void open(AlertSourceLink source) {
        Uri uri = Uri.parse(source.url());
        if (!"https".equals(uri.getScheme()) || !source.host().equalsIgnoreCase(uri.getHost())) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            android.widget.Toast.makeText(this, "Aucune application pour ouvrir ce lien.",
                    android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private TextView label(LinearLayout parent, String text) {
        TextView view = new TextView(this);
        boolean headline = text.startsWith("\n");
        OrionUi.type(view, 14, headline ? OrionUi.WHITE : OrionUi.SOFT, headline);
        view.setText(headline ? text.substring(1) : text);
        if (headline) {
            view.setBackground(OrionUi.shape(this, OrionUi.SURFACE, 14, 0));
            OrionUi.pad(view, 14, 14);
        }
        OrionUi.add(parent, view, headline ? 18 : 8);
        return view;
    }
}
