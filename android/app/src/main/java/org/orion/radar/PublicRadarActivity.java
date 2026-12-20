package org.orion.radar;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.time.Instant;

/** Offline access to the already collected public titles, never a financial recommendation. */
public final class PublicRadarActivity extends Activity implements SharedPreferences.OnSharedPreferenceChangeListener {
    static final String LABEL = "Consulter les titres du radar";
    private SharedPreferences cache;
    private LinearLayout entries;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(20 * getResources().getDisplayMetrics().density);
        root.setPadding(padding, padding, padding, padding);
        root.setBackgroundColor(0xff101b2c);
        scroll.addView(root);
        label(root, "Radar mondial ORION").setTextSize(23);
        label(root, "Titres publics non analysés. Source déclarée, sans vérification indépendante ni recommandation.");
        Button refresh = new Button(this);
        refresh.setText("Actualiser le radar");
        refresh.setOnClickListener(v -> OrionWidget.requestRefresh(this));
        root.addView(refresh);
        Button home = new Button(this);
        home.setText("Accueil ORION");
        home.setOnClickListener(v -> startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)));
        root.addView(home);
        entries = new LinearLayout(this);
        entries.setOrientation(LinearLayout.VERTICAL);
        root.addView(entries);
        cache = getSharedPreferences(OrionWidget.CACHE, MODE_PRIVATE);
        setContentView(scroll);
    }

    @Override protected void onStart() {
        super.onStart();
        cache.registerOnSharedPreferenceChangeListener(this);
        render();
    }

    @Override protected void onStop() {
        cache.unregisterOnSharedPreferenceChangeListener(this);
        super.onStop();
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (key == null || key.startsWith("radar_")) render();
    }

    private void render() {
        entries.removeAllViews();
        Instant now = Instant.now();
        var snapshot = cache.getAll();
        label(entries, WidgetStatus.radarCachedSummary(snapshot, now)
                + WidgetStatus.refreshFailureSuffix(snapshot.get("radar_error")));
        label(entries, RadarHealth.details(snapshot.get("radar_sources"), snapshot.get("radar_date"), now));
        if (AlertPolicy.hasRefreshError(snapshot.get(RadarHeadlines.ERROR)))
            label(entries, "Dernière mise à jour des titres en échec ; copie précédente si disponible.");
        RadarHeadlines.Bulletin bulletin = RadarHeadlines.cached(snapshot, now);
        if (bulletin == null) {
            label(entries, "Aucune copie de titres exploitable sur cet appareil.");
            return;
        }
        label(entries, "Copie locale du bulletin : " + WidgetStatus.freshness(bulletin.checked().toString(), now, 3));
        if (bulletin.headlines().isEmpty()) label(entries, "Aucun titre dans cette copie du bulletin.");
        else label(entries, bulletin.headlines().size() + " titres affichés (maximum 50). Les dates de publication sont distinctes du contrôle ; les dates inconnues sont classées après les titres datés.");
        for (RadarHeadlines.Headline row : bulletin.headlines()) {
            label(entries, "\n" + row.title()).setTextSize(18);
            label(entries, row.source() + " · " + RadarHeadlines.publicationLabel(row.published()));
            if (row.link() != null) {
                Button link = new Button(this);
                link.setAllCaps(false);
                link.setText("Lien externe · " + row.link().host());
                link.setContentDescription("Lien externe · " + row.link().host() + " · " + row.title());
                link.setOnClickListener(v -> open(row.link()));
                entries.addView(link);
            }
        }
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
        view.setTextColor(Color.WHITE);
        view.setTextSize(16);
        view.setText(text);
        parent.addView(view);
        return view;
    }
}
