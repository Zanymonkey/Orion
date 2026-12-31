package org.orion.radar;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import static org.orion.radar.OrionUi.*;

/** A local overview. The detailed diagnostics and consent controls stay reachable in one tap. */
final class HomeDashboard {
    static final String SETTINGS = "Réglages";
    static final String SOURCES = "Sources et données";
    private static final String HOME = "Accueil";
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM · HH:mm", Locale.FRANCE);
    private static final DateTimeFormatter YEAR = DateTimeFormatter.ofPattern("dd/MM/yy · HH:mm", Locale.FRANCE);
    private final Activity host;
    private final LinearLayout frame, feed, focus;
    private PublicAlertInbox.Entry shownAlert;
    private final Button follow;
    final LinearLayout settings, details;
    private final ScrollView dashboard, options, report;
    private final TextView count, caption, timestamp, warning;
    private final Button health;
    private String current = HOME;
    private List<Story> rendered;
    private record Story(String title, String source, String time, String notice) {}

    HomeDashboard(Activity host) {
        this.host = host;
        frame = box(host, false);
        dashboard = page();
        LinearLayout main = column(dashboard);
        options = page();
        settings = subpage(options, SETTINGS);
        report = page();
        details = subpage(report, SOURCES);

        LinearLayout header = add(main, box(host, true), 0);
        TextView brand = text(host, "ORION", 21, WHITE, true);
        brand.setLetterSpacing(.15f);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.setCompoundDrawables(icon(host, Icon.ORBIT, MINT, 34), null, null, null);
        brand.setCompoundDrawablePadding(dp(host, 9));
        fill(header, brand);
        action(header, Icon.REFRESH, "Actualiser radar, alertes et devises", v -> refresh());
        action(header, Icon.SETTINGS, SETTINGS, v -> show(SETTINGS));

        RadarPanel panel = add(main, new RadarPanel(host), 14);
        LinearLayout upper = add(panel, box(host, false), 0);
        upper.setBackground(tap(host, 0, 0, 0));
        upper.setOnClickListener(v -> open(PublicRadarActivity.class));
        pad(upper, 20, 18);
        TextView title = add(upper, text(host, "RADAR MONDIAL", 12, MINT, true), 0);
        title.setLetterSpacing(.13f);
        count = add(upper, text(host, "—", 48, WHITE, true), 8);
        count.setLetterSpacing(-.04f);
        caption = add(upper, text(host, "", 15, WHITE, true), 0);
        timestamp = add(upper, text(host, "", 13, 0xffb4d7da, false), 6);
        warning = add(upper, text(host, "", 13, AMBER, true), 7);
        health = add(panel, button(host, SOURCES), 0);
        health.setBackground(tap(host, 0x4803101b, 0, 0));
        health.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        health.setTextSize(14);
        health.setCompoundDrawables(null, null, icon(host, Icon.NEXT, WHITE, 18), null);
        pad(health, 20, 12);
        health.setOnClickListener(v -> show(SOURCES));

        Button search = add(main, button(host, "Rechercher un actif par nom"), 16);
        search.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        search.setTextColor(SOFT);
        search.setTypeface(android.graphics.Typeface.DEFAULT);
        search.setCompoundDrawablePadding(dp(host, 12));
        search.setCompoundDrawables(icon(host, Icon.SEARCH, SOFT, 20), null, null, null);
        search.setOnClickListener(v -> open(AssetSearchActivity.class));

        follow = add(main, button(host, "Mes positions"), 10);
        follow.setTextColor(InvestmentCard.SKY);
        follow.setOnClickListener(v -> open(PositionsActivity.class));
        focus = add(main, box(host, false), 0);
        LinearLayout news = add(main, box(host, true), 14);
        fill(news, text(host, "Fil du radar", 21, WHITE, true));
        Button all = button(host, "Tout voir");
        all.setTextColor(MINT);
        all.setBackground(tap(host, 0, 12, 0));
        all.setCompoundDrawables(null, null, icon(host, Icon.NEXT, MINT, 16), null);
        pad(all, 4, 8);
        all.setOnClickListener(v -> open(PublicRadarActivity.class));
        news.addView(all, WRAP, WRAP);
        feed = add(main, box(host, false), 0);
        add(main, text(host, "Titres publics non vérifiés, sans recommandation.", 12, SOFT, false), 12);
        Button quote = add(main, button(host, TwseQuoteActivity.LABEL), 22);
        quote.setOnClickListener(v -> open(TwseQuoteActivity.class));

        LinearLayout dock = add(frame, box(host, true), 0);
        dock.setBackgroundColor(0xff0f1825);
        pad(dock, 3, 5);
        tab(dock, HOME, Icon.HOME, v -> { show(HOME); dashboard.smoothScrollTo(0, 0); });
        tab(dock, "Analyse", Icon.CHART, v -> open(ResearchActivity.class));
        tab(dock, "Alertes", Icon.BELL, v -> open(PublicAlertsActivity.class));
        tab(dock, "Positions", Icon.WALLET, v -> open(PositionsActivity.class));
        show(HOME);
    }

    private ScrollView page() {
        ScrollView scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        frame.addView(scroll, new LinearLayout.LayoutParams(FULL, 0, 1));
        return scroll;
    }

    private LinearLayout column(ScrollView scroll) {
        LinearLayout root = box(host, false);
        int edge = dp(host, host.getResources().getConfiguration().screenWidthDp < 360 ? 14 : 20);
        root.setPadding(edge, dp(host, 12), edge, dp(host, 32));
        scroll.addView(root);
        return root;
    }

    private LinearLayout subpage(ScrollView scroll, String title) {
        LinearLayout root = column(scroll);
        LinearLayout bar = add(root, box(host, true), 0);
        action(bar, Icon.BACK, "Retour à l’accueil", v -> show(HOME));
        fill(bar, text(host, title, 22, WHITE, true));
        return root;
    }

    private void action(LinearLayout row, Icon glyph, String name, View.OnClickListener tapAction) {
        ImageButton b = new ImageButton(host);
        b.setImageDrawable(icon(host, glyph, WHITE, 22));
        b.setContentDescription(name);
        b.setTooltipText(name);
        b.setBackground(tap(host, 0, 24, 0));
        b.setOnClickListener(tapAction);
        row.addView(b, dp(host, 48), dp(host, 48));
    }

    private void tab(LinearLayout dock, String label, Icon glyph, View.OnClickListener tapAction) {
        Button item = button(host, label);
        int color = glyph == Icon.HOME ? MINT : SOFT;
        item.setTextColor(color);
        item.setTextSize(12);
        item.setBackground(tap(host, 0, 14, 0));
        item.setCompoundDrawables(null, icon(host, glyph, color, 23), null, null);
        item.setCompoundDrawablePadding(dp(host, 6));
        pad(item, 1, 8);
        item.setOnClickListener(tapAction);
        fill(dock, item);
    }

    void install(String page) {
        show(page);
        OrionUi.install(host, frame);
    }

    String pageName() { return current; }

    boolean back() {
        if (HOME.equals(current)) return false;
        show(HOME);
        return true;
    }

    void show(String name) {
        current = SETTINGS.equals(name) ? SETTINGS : SOURCES.equals(name) ? SOURCES : HOME;
        dashboard.setVisibility(current.equals(HOME) ? View.VISIBLE : View.GONE);
        options.setVisibility(current.equals(SETTINGS) ? View.VISIBLE : View.GONE);
        report.setVisibility(current.equals(SOURCES) ? View.VISIBLE : View.GONE);
        if (!HOME.equals(current)) (current.equals(SETTINGS) ? options : report).scrollTo(0, 0);
        host.setTitle("ORION · " + current);
    }

    private void open(Class<? extends Activity> screen) {
        host.startActivity(new Intent(host, screen));
    }

    void refresh() {
        OrionWidget.requestRefresh(host);
        android.widget.Toast.makeText(host, "Actualisation demandée", android.widget.Toast.LENGTH_SHORT).show();
    }

    private static String time(Instant date, Instant now) {
        if (date == null) return "Date inconnue";
        ZoneId zone = ZoneId.systemDefault();
        var local = date.atZone(zone);
        var today = now.atZone(zone).toLocalDate();
        return local.format(local.toLocalDate().equals(today) ? CLOCK :
                local.getYear() == today.getYear() ? DATE : YEAR);
    }

    private static void set(TextView target, String value) {
        if (!value.contentEquals(target.getText())) target.setText(value);
    }

    void render(Instant now, Map<String, ?> cache) {
        RadarHeadlines.Bulletin bulletin = RadarHeadlines.cached(cache, now);
        Instant control = null;
        if (cache.get("radar_date") instanceof String raw) {
            try { control = Instant.parse(raw); } catch (RuntimeException invalid) { /* Unverified. */ }
        }
        Map<String, Boolean> checked = RadarHealth.headlineSources(cache, control, now);
        boolean matched = bulletin != null && WidgetStatus.radarControlMatches(bulletin.checked(), control, now);
        int ok = java.util.Collections.frequency(checked.values(), true);
        String status = "Sources à vérifier";
        if (!checked.isEmpty()) status = ok + "/" + checked.size() + " sources  ·  "
                + (ok == 0 ? "Indisponibles" : ok < checked.size() ? "Contrôle partiel" : "Contrôle complet");
        else if (control != null && !control.isAfter(now) && !WidgetStatus.radarControlFresh(control, now))
            status = "Contrôle périmé";
        set(health, status);
        health.setContentDescription(status + ". " + SOURCES);
        health.setTextColor(checked.isEmpty() || ok < checked.size() ? AMBER : MINT);
        int n = bulletin == null ? 0 : bulletin.headlines().size();
        set(count, bulletin == null ? "—" : Integer.toString(n));
        set(caption, bulletin == null ? "Titres indisponibles" : n == 1 ? "titre en mémoire" : "titres en mémoire");
        set(timestamp, bulletin == null ? "Actualise le radar" :
                (matched ? "Contrôle · " : "Copie · ") + time(bulletin.checked(), now));
        String notice = "";
        if (bulletin != null && !WidgetStatus.radarControlFresh(bulletin.checked(), now)) notice = "Copie périmée";
        else if (bulletin != null && (!matched || checked.isEmpty() || ok == 0)) notice = "Couverture non confirmée";
        if (AlertPolicy.hasRefreshError(cache.get("radar_error")) || AlertPolicy.hasRefreshError(cache.get(RadarHeadlines.ERROR)))
            notice += (notice.isEmpty() ? "" : " · ") + "Actualisation en échec";
        set(warning, notice);
        warning.setVisibility(notice.isEmpty() ? View.GONE : View.VISIBLE);

        int held;
        try { held = new PositionBook(host).keys().size(); }
        catch (RuntimeException unavailable) { held = -1; }
        follow.setVisibility(held == 0 ? View.GONE : View.VISIBLE);
        set(follow, held < 0 ? "Suivi local à vérifier" : held + (held == 1 ? " position enregistrée" : " positions enregistrées") + "  ·  Voir le suivi");
        var bulletinAlerts = PublicAlertInbox.cachedSnapshot(cache, now);
        PublicAlertInbox.Entry event = null;
        if (bulletinAlerts != null && !bulletinAlerts.entries().isEmpty()
                && !AlertPolicy.hasRefreshError(cache.get(PublicAlertInbox.ERROR))) {
            var latest = bulletinAlerts.entries().get(0);
            if (java.time.Duration.between(latest.date(), now).compareTo(java.time.Duration.ofHours(48)) <= 0)
                event = latest;
        }
        if (!java.util.Objects.equals(event, shownAlert)) {
            shownAlert = event;
            focus.removeAllViews();
            if (event != null) {
                LinearLayout card = InvestmentCard.event(focus, event);
                Button read = add(card, button(host, "Voir les alertes et les sources"), 10);
                read.setOnClickListener(v -> open(PublicAlertsActivity.class));
            }
        }
        List<Story> stories = new java.util.ArrayList<>();
        for (int i = 0; i < Math.min(n, 3); i++) {
            var h = bulletin.headlines().get(i);
            String source = !matched || !checked.containsKey(h.source()) ? "Source non confirmée"
                    : Boolean.TRUE.equals(checked.get(h.source())) ? "" : "Source indisponible au contrôle";
            stories.add(new Story(h.title(), h.source(), time(h.published(), now), source));
        }
        if (stories.equals(rendered)) return;
        rendered = stories;
        feed.removeAllViews();
        if (stories.isEmpty()) {
            add(feed, text(host, "Aucun titre à afficher pour le moment.", 15, SOFT, false), 8);
            Button retry = add(feed, button(host, "Actualiser le radar"), 16);
            retry.setOnClickListener(v -> refresh());
        }
        for (Story story : stories) addStory(story);
    }

    private void addStory(Story story) {
        LinearLayout card = add(feed, box(host, false), feed.getChildCount() == 0 ? 2 : 10);
        card.setBackground(tap(host, SURFACE, 18, 0));
        pad(card, 16, 15);
        LinearLayout byline = add(card, box(host, true), 0);
        TextView source = text(host, story.source(), 13, MINT, true);
        source.setSingleLine();
        source.setEllipsize(TextUtils.TruncateAt.END);
        fill(byline, source);
        byline.addView(text(host, "  " + story.time(), 13, SOFT, false), WRAP, WRAP);
        TextView headline = add(card, text(host, story.title(), 17, WHITE, true), 8);
        headline.setMaxLines(3);
        headline.setEllipsize(TextUtils.TruncateAt.END);
        if (!story.notice().isEmpty()) add(card, text(host, story.notice(), 13, AMBER, true), 7);
        card.setOnClickListener(v -> new AlertDialog.Builder(host)
                .setTitle(story.source() + " · " + story.time())
                .setMessage(story.title() + "\n\n" + (story.notice().isEmpty() ? "" : story.notice() + "\n")
                        + "Titre public non vérifié, sans recommandation.")
                .setPositiveButton("Voir le radar", (d, which) -> open(PublicRadarActivity.class))
                .setNegativeButton("Fermer", null).show());
    }
}
