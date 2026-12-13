package org.orion.radar;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity implements SharedPreferences.OnSharedPreferenceChangeListener {
    private TextView radar, alerts, fx;
    private SharedPreferences cache;
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(24 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);
        root.setBackgroundColor(0xff101b2c);
        scroll.addView(root);
        TextView title = label(root, "ORION — Prototype Android");
        title.setTextSize(24);
        radar = label(root, "");
        alerts = label(root, "");
        fx = label(root, "");
        Button refresh = new Button(this);
        refresh.setText("Actualiser radar, alertes et devises");
        refresh.setOnClickListener(v -> OrionWidget.requestRefresh(this));
        root.addView(refresh);
        Button web = new Button(this);
        web.setText("Ouvrir les détails dans ORION Web");
        web.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://zanymonkey.github.io/Orion/"));
            try { startActivity(i); }
            catch (android.content.ActivityNotFoundException e) {
                android.widget.Toast.makeText(this, "Aucun navigateur disponible", android.widget.Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(web);
        label(root, "Widget système : sélectionner ORION dans les widgets de l'écran d'accueil. Les autres volets restent non intégrés.");
        setContentView(scroll);
        cache = getSharedPreferences(OrionWidget.CACHE, MODE_PRIVATE);
    }
    private TextView label(LinearLayout root, String value) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextColor(Color.WHITE);
        t.setTextSize(16);
        root.addView(t);
        return t;
    }
    private void render() {
        radar.setText("Radar public\n" + OrionWidget.body(this, 0));
        alerts.setText("Alertes publiques\n" + OrionWidget.body(this, 3));
        fx.setText("Devises\n" + OrionWidget.body(this, 5));
    }
    @Override protected void onStart() {
        super.onStart();
        cache.registerOnSharedPreferenceChangeListener(this);
        render();
        OrionWidget.requestRefresh(this);
    }
    @Override protected void onStop() {
        cache.unregisterOnSharedPreferenceChangeListener(this);
        super.onStop();
    }
    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) { render(); }
}
