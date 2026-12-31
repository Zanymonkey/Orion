package org.orion.radar;

import android.Manifest;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import java.time.Instant;
import java.util.Map;
import android.content.pm.PackageManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity implements SharedPreferences.OnSharedPreferenceChangeListener {
    private static final int REQUEST_NOTIFICATIONS = 51;
    static final String PIN_WIDGET_LABEL = "Ajouter le widget à l’écran d’accueil";
    static final String NOTIFICATION_SETTINGS_LABEL = "Ouvrir les réglages Android des notifications";
    static final String NOTIFICATION_RETRY_LABEL = "Réessayer la planification des notifications";
    private static final String WIDGET_FALLBACK = "Depuis l’écran d’accueil, ouvre le sélecteur de widgets puis choisis ORION.";
    private TextView widgetHelp;
    private Button pinWidget;
    private TextView radar, radarDetails, alerts, fx;
    private CheckBox notifications;
    private TextView notificationState;
    private Button notificationRetry;
    private SharedPreferences cache, notificationPrefs;
    private CheckBox twseArchive;
    private TextView twseArchiveState;
    private final Handler foreground = new Handler(Looper.getMainLooper());
    private final Runnable freshnessTick = new Runnable() {
        @Override public void run() {
            render();
            renderNotificationState();
            renderTwseArchive();
            foreground.postDelayed(this, 60_000);
        }
    };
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
        pinWidget = new Button(this);
        pinWidget.setText(PIN_WIDGET_LABEL);
        pinWidget.setOnClickListener(v -> requestWidgetPin());
        root.addView(pinWidget);
        widgetHelp = label(root, WIDGET_FALLBACK);
        radar = label(root, "");
        radarDetails = label(root, "");
        alerts = label(root, "");
        fx = label(root, "");
        Button refresh = new Button(this);
        refresh.setText("Actualiser radar, alertes et devises");
        refresh.setOnClickListener(v -> OrionWidget.requestRefresh(this));
        root.addView(refresh);
        Button radarTitles = new Button(this);
        radarTitles.setText(PublicRadarActivity.LABEL);
        radarTitles.setOnClickListener(v -> startActivity(new Intent(this, PublicRadarActivity.class)));
        root.addView(radarTitles);
        notifications = new CheckBox(this);
        notifications.setText(LocalAlertNotifications.LABEL);
        notifications.setTextColor(Color.WHITE);
        notifications.setChecked(LocalAlertNotifications.enabled(this));
        notifications.setOnClickListener(v -> {
            if (!notifications.isChecked()) LocalAlertNotifications.disable(this);
            else if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                notifications.setChecked(false);
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
            } else enableNotifications();
            renderNotificationState();
        });
        root.addView(notifications);
        notificationState = label(root, LocalAlertNotifications.status(this));
        Button notificationSettings = new Button(this);
        notificationSettings.setText(NOTIFICATION_SETTINGS_LABEL);
        notificationSettings.setOnClickListener(v -> {
            if (!openNotificationSettings(this::startActivity))
                android.widget.Toast.makeText(this, "Réglages indisponibles : ouvrir les paramètres Android manuellement.",
                        android.widget.Toast.LENGTH_LONG).show();
        });
        root.addView(notificationSettings);
        notificationRetry = new Button(this);
        notificationRetry.setText(NOTIFICATION_RETRY_LABEL);
        notificationRetry.setEnabled(LocalAlertNotifications.enabled(this));
        notificationRetry.setOnClickListener(v -> {
            boolean restored = LocalAlertNotifications.restoreSchedule(this);
            renderNotificationState();
            if (!restored) android.widget.Toast.makeText(this,
                    "Planification non confirmée : vérifier l’état et les réglages Android.",
                    android.widget.Toast.LENGTH_LONG).show();
        });
        root.addView(notificationRetry);
        label(root, "Option désactivée par défaut. Vérifications par Android, pas de temps réel. Réessayer conserve le consentement et ne rejoue pas les anciennes alertes.");
        Button inbox = new Button(this);
        inbox.setText(PublicAlertsActivity.LABEL);
        inbox.setOnClickListener(v -> startActivity(new Intent(this, PublicAlertsActivity.class)));
        root.addView(inbox);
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
        Button research = new Button(this);
        research.setText("Analyser un historique de cours");
        research.setOnClickListener(v -> startActivity(new Intent(this, ResearchActivity.class)));
        root.addView(research);
        Button search = new Button(this);
        search.setText("Rechercher un actif par nom");
        search.setOnClickListener(v -> startActivity(new Intent(this, AssetSearchActivity.class)));
        root.addView(search);
        Button twse = new Button(this);
        twse.setText(TwseQuoteActivity.LABEL);
        twse.setOnClickListener(v -> startActivity(new Intent(this, TwseQuoteActivity.class)));
        root.addView(twse);
        twseArchive = new CheckBox(this);
        twseArchive.setText(TwseArchiveRefresh.LABEL);
        twseArchive.setTextColor(Color.WHITE);
        twseArchive.setChecked(TwseArchiveRefresh.enabled(this));
        twseArchive.setOnClickListener(v -> {
            boolean saved = TwseArchiveRefresh.setEnabled(this, twseArchive.isChecked());
            if (saved && twseArchive.isChecked()) TwseArchiveRefresh.restoreSchedule(this);
            renderTwseArchive();
            OrionWidget.renderAll(this);
            if (!saved) android.widget.Toast.makeText(this, "Réglage de collecte non confirmé.", android.widget.Toast.LENGTH_LONG).show();
        });
        root.addView(twseArchive);
        twseArchiveState = label(root, TwseArchiveRefresh.status(this));
        label(root, "Option désactivée par défaut. Une tentative officielle au plus par jour ouvré de Taipei, après 15 h 37. Planification Android indépendante du widget et des alertes publiques ; Android peut la différer. Utilise Internet ; aucune transmission de positions ou de données privées. Une vérification locale peut être activée séparément.");
        Button positions = new Button(this);
        positions.setText("Gérer les positions locales");
        positions.setOnClickListener(v -> startActivity(new Intent(this, PositionsActivity.class)));
        root.addView(positions);
        label(root, "Volets du widget (réglage commun à tous les widgets)");
        SharedPreferences settings = getSharedPreferences(OrionWidget.SETTINGS, MODE_PRIVATE);
        for (int i = 0; i < OrionWidget.PAGES.length; i++) {
            final int bit = 1 << i;
            CheckBox option = new CheckBox(this);
            option.setText(OrionWidget.PAGES[i]);
            option.setTextColor(Color.WHITE);
            option.setChecked((WidgetSettings.enabled(settings.getAll(), OrionWidget.PAGE_MASK) & bit) != 0);
            option.setOnCheckedChangeListener((button, checked) -> {
                int oldMask = WidgetSettings.enabled(settings.getAll(), OrionWidget.PAGE_MASK);
                int updated = checked ? oldMask | bit : oldMask & ~bit;
                if (updated == 0) {
                    button.setChecked(true);
                    android.widget.Toast.makeText(this, "Conserver au moins un volet", android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
                var editor = settings.edit().putInt(OrionWidget.PAGE_MASK, updated);
                if (bit == (1 << WidgetStatus.TWSE_PAGE)) editor.putBoolean(WidgetSettings.TWSE_PAGE_OPT_IN, checked);
                editor.apply();
                OrionWidget.renderAll(this);
            });
            root.addView(option);
        }
        label(root, "Le volet Collecte TWSE est désactivé par défaut. L’activer affiche les nombres et dernières dates de séances conservées sur l’écran d’accueil (TSMC, Hon Hai, MediaTek en lecture manuelle), sans prix ni positions.");
        CheckBox portfolio = new CheckBox(this);
        portfolio.setText("Afficher le résumé du portefeuille dans le widget");
        portfolio.setTextColor(Color.WHITE);
        portfolio.setChecked(WidgetSettings.consent(settings.getAll(), OrionWidget.PORTFOLIO_VISIBLE));
        portfolio.setOnCheckedChangeListener((button, checked) -> {
            settings.edit().putBoolean(OrionWidget.PORTFOLIO_VISIBLE, checked).apply();
            OrionWidget.renderAll(this);
        });
        root.addView(portfolio);
        label(root, "Option désactivée par défaut. Les nombres de positions et de seuils seront visibles par toute personne ayant accès à l’écran d’accueil. Aucun titre ni montant affiché.");
        label(root, "Assistant local : indisponible.");
        setContentView(scroll);
        cache = getSharedPreferences(OrionWidget.CACHE, MODE_PRIVATE);
        notificationPrefs = LocalAlertNotifications.settings(this);
    }
    private void requestWidgetPin() {
        AppWidgetManager manager = getSystemService(AppWidgetManager.class);
        try {
            if (manager != null && manager.isRequestPinAppWidgetSupported()
                    && manager.requestPinAppWidget(new ComponentName(this, OrionWidget.class), null, null)) {
                widgetHelp.setText("Confirme l’ajout dans le lanceur Android. " + WIDGET_FALLBACK);
                return;
            }
        } catch (IllegalStateException | SecurityException ignored) {
            // The launcher or foreground state may have changed since the button was shown.
        }
        widgetHelp.setText(WIDGET_FALLBACK);
    }

    // Only a deliberate user action opens settings. No permission or consent changes.
    boolean openNotificationSettings(java.util.function.Consumer<Intent> launch) {
        try {
            launch.accept(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
            return true;
        } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            // Some Android distributions lack the dedicated settings screen.
        }
        try {
            launch.accept(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null)));
            return true;
        } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            return false;
        }
    }

    private void enableNotifications() {
        boolean enabled = LocalAlertNotifications.enable(this);
        if (enabled) OrionWidget.requestRefresh(this);
        else {
            android.widget.Toast.makeText(this, "Notifications indisponibles : vérifier les réglages Android",
                    android.widget.Toast.LENGTH_LONG).show();
        }
        renderNotificationState();
    }

    private void renderTwseArchive() {
        Map<String, ?> snapshot;
        try { snapshot = TwseArchiveRefresh.prefs(this).getAll(); }
        catch (RuntimeException unavailable) { snapshot = null; }
        renderTwseArchiveAt(Instant.now(), snapshot);
    }

    // One snapshot and Taipei civil date; a clock change must not alter consent.
    // Called by the existing foreground tick, with no network or new job.
    void renderTwseArchiveAt(Instant now, Map<String, ?> snapshot) {
        twseArchive.setChecked(snapshot != null && Boolean.TRUE.equals(snapshot.get(TwseArchiveStatus.ENABLED)));
        setChanged(twseArchiveState, TwseArchiveRefresh.detail(this,
                TwseArchiveStatus.read(snapshot, TwseDailyQuote.marketDate(now))));
    }

    private void renderNotificationState() {
        boolean consent = LocalAlertNotifications.enabled(this);
        notifications.setChecked(consent);
        notificationRetry.setEnabled(consent);
        setChanged(notificationState, LocalAlertNotifications.status(this));
    }

    @Override protected void onResume() {
        super.onResume();
        LocalAlertNotifications.restoreSchedule(this);
        RadarWatch.restore(this);
        TwseArchiveRefresh.restoreSchedule(this);
        AppWidgetManager manager = getSystemService(AppWidgetManager.class);
        pinWidget.setVisibility(manager != null && manager.isRequestPinAppWidgetSupported()
                ? android.view.View.VISIBLE : android.view.View.GONE);
        renderNotificationState();
        renderTwseArchive();
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == REQUEST_NOTIFICATIONS) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED)
                enableNotifications();
            else renderNotificationState();
        }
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
        renderAt(Instant.now(), cache.getAll());
    }

    // One local snapshot and clock for all public summaries; no fetch or notifications.
    void renderAt(Instant now, Map<String, ?> snapshot) {
        setChanged(radar, "Radar public\n" + OrionWidget.body(this, 0, snapshot, now));
        setChanged(radarDetails, RadarHealth.details(snapshot.get("radar_sources"),
                snapshot.get("radar_date"), now));
        setChanged(alerts, "Alertes publiques\n" + OrionWidget.body(this, 3, snapshot, now));
        setChanged(fx, "Devises\n" + OrionWidget.body(this, 5, snapshot, now));
    }

    private static void setChanged(TextView view, String text) {
        if (!text.contentEquals(view.getText())) view.setText(text);
    }
    @Override protected void onStart() {
        super.onStart();
        cache.registerOnSharedPreferenceChangeListener(this);
        notificationPrefs.registerOnSharedPreferenceChangeListener(this);
        renderNotificationState();
        TwseArchiveRefresh.prefs(this).registerOnSharedPreferenceChangeListener(this);
        renderTwseArchive();
        render();
        foreground.removeCallbacks(freshnessTick);
        foreground.postDelayed(freshnessTick, 60_000);
        OrionWidget.requestRefresh(this);
    }
    @Override protected void onStop() {
        foreground.removeCallbacks(freshnessTick);
        cache.unregisterOnSharedPreferenceChangeListener(this);
        notificationPrefs.unregisterOnSharedPreferenceChangeListener(this);
        TwseArchiveRefresh.prefs(this).unregisterOnSharedPreferenceChangeListener(this);
        super.onStop();
    }
    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if (p == notificationPrefs) renderNotificationState();
        else if (p == TwseArchiveRefresh.prefs(this)) renderTwseArchive();
        else render();
    }
}
