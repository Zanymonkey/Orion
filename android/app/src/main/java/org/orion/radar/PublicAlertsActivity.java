package org.orion.radar;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.time.Instant;

public final class PublicAlertsActivity extends Activity implements SharedPreferences.OnSharedPreferenceChangeListener {
    static final String LABEL = "Consulter les alertes publiques";
    static final String VERIFY_PREFIX = "Vérifier cette valeur : ";
    private LinearLayout entries;
    private SharedPreferences cache;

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
    }

    @Override protected void onStop() {
        cache.unregisterOnSharedPreferenceChangeListener(this);
        super.onStop();
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        if (key == null || PublicAlertInbox.KEY.equals(key) || PublicAlertInbox.ERROR.equals(key)) render();
    }

    private void render() {
        entries.removeAllViews();
        Instant now = Instant.now();
        PublicAlertInbox.Bulletin bulletin = PublicAlertInbox.cached(this, now);
        boolean failed = !cache.getString(PublicAlertInbox.ERROR, "").isEmpty();
        if (failed) label(entries, "Dernière actualisation en échec.");
        if (bulletin == null) {
            label(entries, "Aucun bulletin disponible sur cet appareil.");
            return;
        }
        label(entries, "Dernier bulletin enregistré : " + WidgetStatus.freshness(bulletin.date().toString(), now, 48));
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
