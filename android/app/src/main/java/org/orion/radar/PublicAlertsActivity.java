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
import android.widget.Button;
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
    private SharedPreferences cache;
    private PublicAlertInbox.Bulletin renderedBulletin;
    private boolean renderedFailed;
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
        root.setBackgroundColor(0xff101b2c);
        scroll.addView(root);
        label(root, "Alertes publiques ORION").setTextSize(23);
        Button refresh = new Button(this);
        refresh.setText("Actualiser le bulletin");
        refresh.setOnClickListener(v -> OrionWidget.requestRefresh(this));
        root.addView(refresh);
        entries = new LinearLayout(this);
        entries.setOrientation(LinearLayout.VERTICAL);
        root.addView(entries);
        cache = PublicAlertInbox.prefs(this);
        setContentView(scroll);
    }

    @Override protected void onStart() {
        super.onStart();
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
        if (key == null || PublicAlertInbox.KEY.equals(key) || PublicAlertInbox.ERROR.equals(key)) render();
    }

    private void render() {
        renderAt(Instant.now(), false);
    }

    // Local display only: the timer neither fetches a bulletin nor evaluates notifications.
    void refreshFreshness(Instant now) {
        renderAt(now, true);
    }

    private void renderAt(Instant now, boolean freshnessOnly) {
        var snapshot = cache.getAll();
        PublicAlertInbox.Bulletin bulletin = PublicAlertInbox.cachedSnapshot(snapshot, now);
        boolean failed = AlertPolicy.hasRefreshError(snapshot.get(PublicAlertInbox.ERROR));
        if (freshnessOnly && failed == renderedFailed && Objects.equals(renderedBulletin, bulletin)) {
            if (bulletin != null && freshnessLabel != null) {
                String status = freshnessText(bulletin, now);
                if (!status.contentEquals(freshnessLabel.getText())) freshnessLabel.setText(status);
            }
            return;
        }
        // A clock correction can invalidate a previously visible future-dated bulletin.
        renderedBulletin = bulletin;
        renderedFailed = failed;
        freshnessLabel = null;
        entries.removeAllViews();
        if (failed) label(entries, "Dernière actualisation en échec.");
        if (bulletin == null) {
            label(entries, "Aucun bulletin disponible sur cet appareil.");
            return;
        }
        freshnessLabel = label(entries, freshnessText(bulletin, now));
        if (bulletin.entries().isEmpty()) label(entries, "Aucune alerte dans ce bulletin.");
        else if (bulletin.entries().size() == PublicAlertInbox.CACHE_LIMIT) {
            label(entries, "Les 50 alertes les plus récentes du bulletin sont affichées.");
        }
        for (PublicAlertInbox.Entry e : bulletin.entries()) {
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
                Button verify = new Button(this);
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
        Button toggle = new Button(this);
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
            Button open = new Button(this);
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
        view.setTextColor(Color.WHITE);
        view.setTextSize(16);
        view.setText(text);
        parent.addView(view);
        return view;
    }
}
