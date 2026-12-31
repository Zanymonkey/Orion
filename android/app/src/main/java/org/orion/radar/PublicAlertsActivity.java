package org.orion.radar;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.time.Instant;
import java.util.Objects;

public final class PublicAlertsActivity extends Activity implements SharedPreferences.OnSharedPreferenceChangeListener {
    static final String LABEL = "Consulter les alertes publiques";
    static final String VERIFY_PREFIX = "Vérifier cette valeur : ";
    static final String SOURCES_PREFIX = "Sources de l’alerte : ";
    static final String HIDE_SOURCES = "Masquer les sources";
    private LinearLayout entries;
    private EditText search;
    private SharedPreferences cache, notificationPrefs;
    private TextView notificationStatus;
    private PublicAlertInbox.Bulletin renderedBulletin;
    private String renderedFailure = "";
    private TextView freshnessLabel;
    private final Handler foreground = new Handler(Looper.getMainLooper());
    private final Runnable freshnessTick = new Runnable() {
        @Override public void run() {
            refreshFreshness(Instant.now());
            foreground.postDelayed(this, 60_000);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(20 * getResources().getDisplayMetrics().density);
        root.setPadding(padding, padding, padding, padding);
        root.setBackgroundColor(OrionUi.INK);
        scroll.addView(root);
        label(root, "Alertes publiques ORION").setTextSize(23);
        Button refresh = OrionUi.button(this, "");
        refresh.setText("Actualiser le bulletin");
        refresh.setOnClickListener(v -> OrionWidget.requestRefresh(this));
        OrionUi.add(root, refresh, 12);
        label(root, "Actualisation ponctuelle du bulletin ; ne modifie pas les notifications automatiques.");
        notificationStatus = label(root, "");
        Button home = OrionUi.button(this, "");
        home.setText("Accueil ORION · réglages des notifications");
        home.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class).putExtra("orion_page", HomeDashboard.SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)));
        OrionUi.add(root, home, 8);
        search = new EditText(this);
        search.setHint("Filtrer titres, résumés et codes");
        search.setTextColor(Color.WHITE);
        search.setHintTextColor(0xffaebdcc);
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(RadarHeadlineSearch.MAX_QUERY)});
        // Local search terms may be private: do not save or request personalized learning.
        search.setImeOptions(search.getImeOptions() | android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        search.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        search.setSaveEnabled(false);
        root.setFocusableInTouchMode(true);
        root.requestFocus();
        search.setBackground(OrionUi.shape(this, OrionUi.SURFACE, 14, OrionUi.LINE));
        search.setTextSize(16);
        OrionUi.pad(search, 14, 14);
        OrionUi.add(root, search, 12);
        entries = new LinearLayout(this);
        entries.setOrientation(LinearLayout.VERTICAL);
        root.addView(entries);
        cache = PublicAlertInbox.prefs(this);
        notificationPrefs = LocalAlertNotifications.settings(this);
        OrionUi.install(this, scroll);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { render(); }
            @Override public void afterTextChanged(Editable s) {}
        });
    }

    @Override protected void onStart() {
        super.onStart();
        cache.registerOnSharedPreferenceChangeListener(this);
        notificationPrefs.registerOnSharedPreferenceChangeListener(this);
        renderNotificationStatus();
        render();
        foreground.removeCallbacks(freshnessTick);
        foreground.postDelayed(freshnessTick, 60_000);
    }

    @Override protected void onStop() {
        foreground.removeCallbacks(freshnessTick);
        cache.unregisterOnSharedPreferenceChangeListener(this);
        notificationPrefs.unregisterOnSharedPreferenceChangeListener(this);
        super.onStop();
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (prefs == notificationPrefs) {
            renderNotificationStatus();
        } else if (key == null || PublicAlertInbox.KEY.equals(key) || PublicAlertInbox.ERROR.equals(key)) {
            render();
        }
    }

    private void render() {
        renderAt(Instant.now(), false);
    }

    // Local display only: no fetch, scheduling, consent change or delivery.
    void refreshFreshness(Instant now) {
        renderNotificationStatus();
        renderAt(now, true);
    }

    private void renderNotificationStatus() {
        String status;
        try { status = LocalAlertNotifications.status(this); }
        catch (RuntimeException unavailable) { status = "État Android indisponible"; }
        String text = "Notifications automatiques : " + status;
        if (!text.contentEquals(notificationStatus.getText())) notificationStatus.setText(text);
    }

    private void renderAt(Instant now, boolean freshnessOnly) {
        var snapshot = cache.getAll();
        PublicAlertInbox.Bulletin bulletin = PublicAlertInbox.cachedSnapshot(snapshot, now);
        String failure = WidgetStatus.refreshFailureSuffix(snapshot.get(PublicAlertInbox.ERROR)).trim();
        if (freshnessOnly && failure.equals(renderedFailure) && Objects.equals(renderedBulletin, bulletin)) {
            if (bulletin != null && freshnessLabel != null) {
                String status = freshnessText(bulletin, now);
                if (!status.contentEquals(freshnessLabel.getText())) freshnessLabel.setText(status);
            }
            return;
        }
        // A clock correction can invalidate a previously visible future-dated bulletin.
        renderedBulletin = bulletin;
        renderedFailure = failure;
        freshnessLabel = null;
        entries.removeAllViews();
        if (!failure.isEmpty()) label(entries, failure + ".");
        if (bulletin == null) {
            label(entries, "Aucun bulletin disponible sur cet appareil.");
            return;
        }
        freshnessLabel = label(entries, freshnessText(bulletin, now));
        if (bulletin.entries().isEmpty()) label(entries, "Aucune alerte dans la copie locale.");
        else if (bulletin.entries().size() == PublicAlertInbox.CACHE_LIMIT) {
            label(entries, "50 alertes conservées : plafond du cache atteint. Le bulletin peut en contenir davantage. Les notifications ne concernent que les entrées retenues.");
        }
        RadarHeadlineSearch filter = new RadarHeadlineSearch(search.getText().toString());
        var results = filter.select(bulletin.entries(), PublicAlertInbox.Entry::title,
                e -> e.summary() + " " + String.join(" ", e.hints()));
        if (filter.active()) {
            label(entries, results.total() + " résultat(s) sur " + bulletin.entries().size() + " alertes en cache local.");
            if (results.total() == 0) label(entries, "Aucune alerte correspondant à ce filtre dans la copie locale.");
        }
        for (PublicAlertInbox.Entry e : results.visible()) {
            String priority;
            switch (e.priority()) {
                case "high": priority = "Priorité élevée"; break;
                case "medium": priority = "Priorité moyenne"; break;
                case "low": priority = "Priorité faible"; break;
                default: priority = "Priorité non précisée";
            }
            label(entries, "\n" + e.title()).setTextSize(18);
            label(entries, priority + " · Publiée " + e.date());
            if (!e.summary().isEmpty()) label(entries, e.summary());
            for (String hint : e.hints()) {
                Button verify = OrionUi.button(this, "");
                verify.setText(VERIFY_PREFIX + hint);
                verify.setOnClickListener(v -> startActivity(AssetSearchActivity.forAlertHint(this, hint)));
                entries.addView(verify);
            }
            if (!e.sources().isEmpty()) addSources(e);
        }
    }

    private static String freshnessText(PublicAlertInbox.Bulletin bulletin, Instant now) {
        return "Dernier bulletin enregistré : " + WidgetStatus.freshness(bulletin.date().toString(), now, 48);
    }

    private void addSources(PublicAlertInbox.Entry alert) {
        String title = SOURCES_PREFIX + alert.sources().size();
        Button toggle = OrionUi.button(this, "");
        toggle.setAllCaps(false);
        toggle.setText(title);
        // Distinguish repeated identical buttons for screen-reader navigation.
        toggle.setContentDescription(title + " · " + alert.title());
        entries.addView(toggle);
        LinearLayout links = new LinearLayout(this);
        links.setOrientation(LinearLayout.VERTICAL);
        links.setVisibility(View.GONE);
        entries.addView(links);
        label(links, "Liens du bulletin, non vérifiés ici. Ouverture externe.");
        int number = 0;
        for (AlertSourceLink source : alert.sources()) {
            Button open = OrionUi.button(this, "");
            open.setAllCaps(false);
            open.setText("Source " + ++number + " · " + source.host());
            open.setOnClickListener(v -> openSource(source));
            links.addView(open);
        }
        toggle.setOnClickListener(v -> {
            boolean show = links.getVisibility() == View.GONE;
            links.setVisibility(show ? View.VISIBLE : View.GONE);
            String next = show ? HIDE_SOURCES : title;
            toggle.setText(next);
            toggle.setContentDescription(next + " · " + alert.title());
        });
    }

    private void openSource(AlertSourceLink source) {
        Uri uri = Uri.parse(source.url());
        if (!"https".equals(uri.getScheme()) || !source.host().equalsIgnoreCase(uri.getHost())) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (ActivityNotFoundException | SecurityException ignored) {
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
