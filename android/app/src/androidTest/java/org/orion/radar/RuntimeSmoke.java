package org.orion.radar;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.NotificationManager;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;


/** No external test dependencies; only runs in the separate test APK. */
public final class RuntimeSmoke extends Instrumentation {
    private String upgradePhase;
    private String expectedVersion;
    private boolean launcherOnly;
    private String runtimePhase;
    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        upgradePhase = args == null ? null : args.getString("orionUpgrade");
        expectedVersion = args == null ? null : args.getString("orionVersion");
        launcherOnly = args != null && "1".equals(args.getString("orionLauncher"));
        runtimePhase = args == null ? null : args.getString("orionRuntimePhase");
        start();
    }
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static boolean containsText(View v, String expected) {
        if (v instanceof TextView && ((TextView) v).getText().toString().contains(expected)) return true;
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++)
                if (containsText(group.getChildAt(i), expected)) return true;
        }
        return false;
    }
    private static boolean containsShownText(View v, String expected) {
        if (!v.isShown()) return false;
        if (v instanceof TextView text && text.getText().toString().contains(expected)) return true;
        if (v instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++)
                if (containsShownText(group.getChildAt(i), expected)) return true;
        }
        return false;
    }

    private static CheckBox findOption(View v, String label) {
        if (v instanceof CheckBox && label.contentEquals(((CheckBox) v).getText())) return (CheckBox) v;
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i = 0; i < group.getChildCount(); i++) {
                CheckBox found = findOption(group.getChildAt(i), label);
                if (found != null) return found;
            }
        }
        return null;
    }
    private static android.widget.Button findButton(View v, String label) {
        if (v instanceof android.widget.Button && label.contentEquals(((android.widget.Button) v).getText()))
            return (android.widget.Button) v;
        if (v instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                android.widget.Button button = findButton(group.getChildAt(i), label);
                if (button != null) return button;
            }
        }
        return null;
    }
    private static boolean awaitWidgetProvider(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        ComponentName expected = new ComponentName(context, OrionWidget.class);
        long deadline = SystemClock.elapsedRealtime() + 20_000;
        do {
            if (manager.getInstalledProviders().stream().anyMatch(provider -> expected.equals(provider.provider))) {
                return true;
            }
            SystemClock.sleep(250);
        } while (SystemClock.elapsedRealtime() < deadline);
        return false;
    }

    private static void checkPublicFeedJson() throws Exception {
        JSONObject valid = PublicFeedJson.parse(" \t{\"items\":[{\"id\":\"a\"},{\"id\":\"b\"}],\"n\":0,\"ok\":true,\"v\":null}\r\n");
        check(valid.getJSONArray("items").length() == 2 && valid.getInt("n") == 0
                && valid.getBoolean("ok") && valid.isNull("v"),
                "Public JSON preserves valid independent records and value types");
        StringBuilder nested = new StringBuilder("{\"v\":");
        for (int i = 0; i < 32; i++) nested.append('[');
        nested.append('0');
        for (int i = 0; i < 32; i++) nested.append(']');
        nested.append('}');
        for (String invalid : new String[]{
                "{}{}", "{} true", "{} /* trailing */", "[]",
                "{\"sources\":{},\"sources\":{}}",
                "{\"sources\":{\"A\":{},\"\\u0041\":{}}}",
                "{\"items\":[{\"id\":\"a\",\"id\":\"b\"}]}",
                "{\"x\":", nested.toString()}) {
            boolean rejected = false;
            try { PublicFeedJson.parse(invalid); }
            catch (java.io.IOException | JSONException | IllegalStateException expected) { rejected = true; }
            check(rejected, "Ambiguous or incomplete public JSON must be rejected");
        }
    }

    private static void checkRadarSourceHealth() throws Exception {
        Instant now = Instant.parse("2026-12-14T20:00:00Z");
        JSONObject data = new JSONObject("""
                {"B":{"ok":true,"entries":0,"title":"Do not copy this article"},
                 "A":{"ok":false,"entries":99,"last_ok_at":"2026-12-14T17:00:00+01:00","retry_after":"2026-12-14T21:00:00+00:00"},
                 "C":{"ok":false,"last_ok_at":"2026-12-15T00:00:00Z"},
                 "D":{"ok":true,"entries":"0","retry_after":"2026-12-14T21:00:00Z"}}
                """);
        String snapshot = RadarHealth.snapshot(data, now);
        String details = RadarHealth.details(snapshot, now.toString(), now);
        check(!snapshot.contains("article"), "Only source metadata cached");
        check(details.contains("A — en échec") && details.contains("périmée")
                && details.contains("B — accessible") && details.contains("dernière réussite inconnue"),
                "Partial outage and invalid date shown separately");
        check(details.indexOf("A —") < details.indexOf("B —"), "Stable source order");
        check(details.contains("B — accessible au contrôle ; dernière réussite : " + now
                    + " ; entrées renvoyées au contrôle : 0")
                && details.contains("D — accessible au contrôle ; dernière réussite : " + now
                    + " ; nombre d’entrées non renseigné")
                && !details.contains(" : 99"), "Explicit zero differs from failure or unknown count");
        check(details.contains("dernière réussite : 2026-12-14T16:00:00Z"), "Explicit source offset normalized");
        check(details.contains("reprise non confirmée") && details.contains("2026-12-14T21:00:00Z (en cours)"),
                "Published retry delay visible during outage");
        String expired = RadarHealth.details(snapshot, now.toString(), now.plusSeconds(3600));
        check(expired.contains("2026-12-14T21:00:00Z (échu)") && expired.contains("A — en échec"),
                "Expired delay is not proof of recovery");
        org.json.JSONArray sourceRows = new org.json.JSONArray(snapshot);
        check(sourceRows.getJSONObject(0).has("retry_after") && !sourceRows.getJSONObject(3).has("retry_after"),
                "Retry delay retained only for failed source");
        check(RadarHealth.details("", "", now).contains("indisponible"), "Legacy cache");
        check(RadarHealth.details("invalid", now.toString(), now).contains("illisible"), "Invalid cache");
        check(RadarHealth.details(42, now.toString(), now).contains("illisible"), "Wrong detail type");
        check(RadarHealth.details(snapshot, 42L, now).contains("illisible"), "Wrong control date type");
        check(RadarHealth.details(snapshot, null, now).contains("illisible"), "Missing control date");
        check(RadarHealth.details(null, null, now).contains("indisponible"), "Missing cache");
        check(RadarHealth.details(snapshot, now.plusSeconds(301).toString(), now).contains("illisible"),
                "Future check not trusted");
        check(RadarHealth.details(new String(new char[524289]), now.toString(), now).contains("illisible"),
                "Oversized source detail never parsed");
        JSONArray ambiguous = new JSONArray(snapshot);
        ambiguous.getJSONObject(1).put("name", " A ");
        check(RadarHealth.details(ambiguous.toString(), now.toString(), now).contains("illisible"),
                "Ambiguous cached source labels never displayed as reliable");
    }

    private static JSONObject healthBulletin(Instant date, String sources) throws JSONException {
        return new JSONObject().put("checked_at", date.toString()).put("sources", new JSONObject(sources));
    }

    private static void checkTpexCoverage(Context context) throws Exception {
        android.content.SharedPreferences store =
                context.getSharedPreferences("runtime_smoke_tpex_coverage", Context.MODE_PRIVATE);
        Instant first = Instant.parse("2026-12-27T03:59:54Z");
        Instant later = first.plusSeconds(4 * 3600);
        String catalog = "https://data.gov.tw/en/datasets/18418";
        String license = "https://data.gov.tw/en/license";
        JSONObject valid = new JSONObject().put("ok", true).put("url", catalog).put("license", license)
                .put("edition_date", "2026-12-27").put("last_ok_at", first.toString())
                .put("distinct_issuer_codes", 4);
        try {
            store.edit().clear().commit();
            JSONObject falseFresh = new JSONObject(valid.toString()).put("ok", false);
            RadarHealth.accept(store, healthBulletin(first, "{\"A\":{\"ok\":true}}")
                    .put("tpex_coverage", falseFresh), first, () -> true);
            check(RadarTpexCoverage.text(store.getAll(), first).contains("Métadonnées invalides")
                    && RadarTpexCoverage.text(store.getAll(), first).contains("Aucune édition validée")
                    && !RadarTpexCoverage.compact(store.getAll(), first).contains("4 codes"),
                    "A failed first control cannot fabricate a success at its own time");
            store.edit().clear().commit();
            RadarHealth.accept(store, healthBulletin(later, "{\"A\":{\"ok\":true}}")
                    .put("tpex_coverage", falseFresh), later, () -> true);
            check(RadarTpexCoverage.compact(store.getAll(), later).contains("collecte indisponible")
                    && RadarTpexCoverage.compact(store.getAll(), later).contains("4 codes distincts")
                    && RadarTpexCoverage.compact(store.getAll(), later).contains("Périmé"),
                    "Cold cache can recover a genuinely historical edition from a failed bulletin");
            store.edit().clear().commit();
            RadarHealth.accept(store, healthBulletin(first, "{\"A\":{\"ok\":true}}")
                    .put("tpex_coverage", valid), first, () -> true);
            String displayed = RadarTpexCoverage.text(store.getAll(), first);
            check(displayed.contains("4 codes émetteurs distincts") && displayed.contains("Accessible")
                    && displayed.contains(catalog) && displayed.contains(license)
                    && displayed.contains("ni toutes les sociétés"), "TPEx validated coverage and attribution");
            check(store.getInt("radar_total", -1) == 1, "TPEx is not an RSS source count");
            String widget = OrionWidget.body(context, 0, store.getAll(), first);
            check(widget.contains("1/1 sources") && widget.contains("TPEx : accessible au contrôle")
                    && widget.contains("4 codes distincts · édition 2026-12-27")
                    && !widget.contains("https://"), "Widget adds descriptive TPEx separately from RSS");
            View rendered = OrionWidget.views(context, 100011, 0, store.getAll(), first)
                    .apply(context, new FrameLayout(context));
            check(((android.widget.TextView) rendered.findViewById(R.id.body)).getText().toString().equals(widget),
                    "TPEx diagnostic is in the actual widget RemoteViews");
            RadarHealth.accept(store, healthBulletin(first, "{\"A\":{\"ok\":true}}")
                    .put("tpex_coverage", falseFresh), first, () -> true);
            check(RadarTpexCoverage.compact(store.getAll(), first).contains("collecte indisponible")
                    && RadarTpexCoverage.compact(store.getAll(), first).contains("4 codes distincts"),
                    "Identical previously observed edition survives a failed replay");
            JSONObject down = new JSONObject().put("ok", false).put("url", catalog).put("license", license);
            RadarHealth.accept(store, healthBulletin(later, "{\"A\":{\"ok\":true}}")
                    .put("tpex_coverage", down), later, () -> true);
            displayed = RadarTpexCoverage.text(store.getAll(), later);
            check(displayed.contains("indisponible") && displayed.contains("Dernière édition validée")
                    && displayed.contains("4 codes") && displayed.contains("Périmé"),
                    "TPEx outage preserves dated previous edition without claiming success");
            widget = OrionWidget.body(context, 0, store.getAll(), later);
            check(widget.contains("TPEx : collecte indisponible") && widget.contains("4 codes distincts")
                    && widget.contains("Périmé") && !widget.contains("TPEx : accessible"),
                    "Widget retains stale TPEx edition without claiming recovery");
            Instant next = later.plusSeconds(60);
            for (JSONObject invalid : new JSONObject[]{
                    new JSONObject(valid.toString()).put("distinct_issuer_codes", "9"),
                    new JSONObject(valid.toString()).put("distinct_issuer_codes", 5001),
                    new JSONObject(valid.toString()).put("url", "https://example.org"),
                    new JSONObject(valid.toString()).put("edition_date", "2026-12-28"),
                    new JSONObject(valid.toString()).put("last_ok_at", next.plusSeconds(1).toString()),
                    new JSONObject(valid.toString()).put("edition_date", "2026-12-26")
                            .put("last_ok_at", next.toString()),
                    new JSONObject(valid.toString()).put("distinct_issuer_codes", 9),
                    new JSONObject(valid.toString()).put("ok", false)
                            .put("last_ok_at", next.toString()).put("distinct_issuer_codes", 9)}) {
                RadarHealth.accept(store, healthBulletin(next, "{\"A\":{\"ok\":true}}")
                        .put("tpex_coverage", invalid), next, () -> true);
                displayed = RadarTpexCoverage.text(store.getAll(), next);
                check(displayed.contains("invalides") && displayed.contains("4 codes")
                        && !displayed.contains("Accessible"), "Invalid TPEx does not replace valid cache");
                check(store.getInt("radar_ok", -1) == 1, "TPEx failure does not invalidate RSS");
                check(RadarTpexCoverage.compact(store.getAll(), next).contains("métadonnées invalides")
                        && RadarTpexCoverage.compact(store.getAll(), next).contains("4 codes distincts"),
                        "Widget retains the last valid TPEx edition on malformed input");
            }
            RadarHealth.accept(store, healthBulletin(next, "{\"A\":{\"ok\":true}}"), next, () -> true);
            check(RadarTpexCoverage.text(store.getAll(), next).contains("non confirmée")
                    && RadarTpexCoverage.text(store.getAll(), next).contains("4 codes"),
                    "Legacy bulletin retains earlier edition as unconfirmed");
            JSONObject restored = new JSONObject(valid.toString()).put("last_ok_at", next.toString())
                    .put("distinct_issuer_codes", 5);
            RadarHealth.accept(store, healthBulletin(next, "{\"A\":{\"ok\":true}}")
                    .put("tpex_coverage", restored), next, () -> true);
            check(RadarTpexCoverage.text(store.getAll(), next).contains("5 codes")
                    && RadarTpexCoverage.text(store.getAll(), next).contains("Accessible"),
                    "Valid TPEx recovery replaces previous count");
            check(RadarTpexCoverage.text(store.getAll(), first).contains("indisponibles"),
                    "Future local TPEx cache suppressed");
            check(RadarTpexCoverage.compact(store.getAll(), next).contains("5 codes distincts")
                    && RadarTpexCoverage.compact(store.getAll(), next).contains("accessible au contrôle")
                    && !RadarTpexCoverage.compact(store.getAll(), first).contains("5 codes"),
                    "Widget reflects recovery and rejects a future control");
            check(RadarTpexCoverage.compact(java.util.Collections.emptyMap(), first).isEmpty(),
                    "Legacy widget remains unchanged without TPEx metadata");
        } finally { store.edit().clear().commit(); }
    }

    private static void checkRadarCacheRecovery(Context context) throws Exception {
        android.content.SharedPreferences store =
                context.getSharedPreferences("runtime_smoke_radar_recovery", Context.MODE_PRIVATE);
        Instant initial = Instant.parse("2026-12-14T16:00:00Z");
        Instant outage = initial.plusSeconds(4 * 3600);
        Instant recovered = outage.plusSeconds(60);
        try {
            store.edit().clear().commit();
            RadarHealth.accept(store, healthBulletin(initial, "{}").put("sources", new JSONObject()
                    .put("A", new JSONObject().put("ok", false).put("last_ok_at", initial.toString()))),
                    initial, () -> true);
            check("".equals(store.getAll().get("radar_success"))
                    && WidgetStatus.radarCachedSummary(store.getAll(), initial).contains("inconnue"),
                    "First failed control cannot invent a fresh widget success");
            RadarHealth.accept(store, healthBulletin(initial, """
                    {"A":{"ok":true,"entries":7},"B":{"ok":true}}
                    """), initial, () -> true);
            check(store.getInt("radar_ok", -1) == 2, "Initial radar success cached");
            String validSourceCache = store.getString("radar_sources", "");
            JSONObject failedSources = new JSONObject("{\"A\":{\"ok\":false},\"B\":{\"ok\":false}}");
            for (Object bad : new Object[]{null, JSONObject.NULL, 42, "", "invalid",
                    initial.minusSeconds(1).toString(), initial.plusSeconds(1).toString()}) {
                JSONArray broken = new JSONArray(validSourceCache);
                for (int i = 0; i < broken.length(); i++) {
                    JSONObject row = broken.getJSONObject(i);
                    if ("A".equals(row.getString("name"))) row.put("last", bad);
                }
                String repaired = RadarHealth.snapshot(failedSources, outage, broken.toString(), initial.toString());
                String repairedDetails = RadarHealth.details(repaired, outage.toString(), outage);
                check(repairedDetails.contains("A — en échec au contrôle ; dernière réussite inconnue")
                        && repairedDetails.contains("B — en échec au contrôle ; dernière réussite : " + initial),
                        "Recovery rejects corrupt date without erasing independently valid source");
            }
            for (Object bad : new Object[]{null, JSONObject.NULL, 1, "true", "false"}) {
                JSONArray badStatus = new JSONArray(validSourceCache);
                for (int i = 0; i < badStatus.length(); i++) {
                    JSONObject row = badStatus.getJSONObject(i);
                    if ("A".equals(row.getString("name"))) row.put("ok", bad);
                }
                // Exercise actual preferences reconciliation, not just formatting.
                store.edit().putString("radar_sources", badStatus.toString())
                        .putString("radar_date", initial.toString())
                        .remove("radar_success").putInt("radar_ok", 0).commit();
                RadarHealth.accept(store, healthBulletin(outage,
                        "{\"A\":{\"ok\":false},\"B\":{\"ok\":false}}"), outage, () -> true);
                var repairedCache = store.getAll();
                String statusDetails = RadarHealth.details(repairedCache.get("radar_sources"),
                        repairedCache.get("radar_date"), outage);
                check(statusDetails.contains("A — en échec au contrôle ; dernière réussite inconnue")
                        && statusDetails.contains("B — en échec au contrôle ; dernière réussite : " + initial)
                        && initial.toString().equals(repairedCache.get("radar_success"))
                        && WidgetStatus.radarCachedSummary(repairedCache, outage).contains("Périmé"),
                        "Invalid cached status cannot erase other sources or freshen the widget");
            }
            // Restore the original snapshot for the existing outage tests.
            store.edit().putString("radar_sources", validSourceCache)
                    .putString("radar_date", initial.toString())
                    .putString("radar_success", initial.toString())
                    .putInt("radar_ok", 2).putInt("radar_total", 2).commit();
            JSONArray ambiguous = new JSONArray(validSourceCache);
            ambiguous.put(new JSONObject().put("name", " A ").put("ok", "true")
                    .put("last", initial.toString()));
            String ambiguousResult = RadarHealth.snapshot(failedSources, outage,
                    ambiguous.toString(), initial.toString());
            String ambiguousDetails = RadarHealth.details(ambiguousResult, outage.toString(), outage);
            check(ambiguousDetails.contains("A — en échec au contrôle ; dernière réussite inconnue")
                    && ambiguousDetails.contains("B — en échec au contrôle ; dernière réussite inconnue"),
                    "Ambiguous identity still invalidates the historical snapshot");
            JSONObject failedWithHistory = new JSONObject("{\"A\":{\"ok\":false},\"B\":{\"ok\":false}}");
            failedWithHistory.getJSONObject("A").put("last_ok_at", initial.minusSeconds(2).toString());
            JSONArray broken = new JSONArray(validSourceCache);
            for (int i = 0; i < broken.length(); i++) {
                JSONObject row = broken.getJSONObject(i);
                if ("A".equals(row.getString("name"))) row.put("last", initial.minusSeconds(1).toString());
            }
            String repaired = RadarHealth.snapshot(failedWithHistory, outage, broken.toString(), initial.toString());
            String repairedDetails = RadarHealth.details(repaired, outage.toString(), outage);
            check(repairedDetails.contains("A — en échec au contrôle ; dernière réussite : " + initial.minusSeconds(2))
                    && repairedDetails.contains("B — en échec au contrôle ; dernière réussite : " + initial),
                    "Valid declared history remains usable instead of corrupt cached success");
            // Simulate a damaged aggregate while separately cached source dates remain valid.
            store.edit().putInt("radar_success", 42).putString("radar_error", "fetch").commit();
            RadarHealth.accept(store, healthBulletin(outage, """
                    {"A":{"ok":false},"B":{"ok":false,"last_ok_at":"2026-12-14T15:00:00Z"},
                     "C":{"ok":false,"last_ok_at":"2026-12-14T20:00:00Z"}}
                    """), outage, () -> true);
            var cached = store.getAll();
            String summary = WidgetStatus.radarCachedSummary(cached, outage);
            String details = RadarHealth.details(cached.get("radar_sources"), cached.get("radar_date"), outage);
            check(summary.contains("Aucune source") && summary.contains("Périmé")
                    && summary.contains(initial.toString()), "Outage recovers historical aggregate from source cache");
            check(details.contains("A — en échec au contrôle ; dernière réussite : " + initial)
                    && details.contains("B — en échec au contrôle ; dernière réussite : " + initial)
                    && details.contains("C — en échec au contrôle ; dernière réussite inconnue"),
                    "Per-source missing and regressed dates preserved; failing C cannot establish a new success");
            check(!cached.containsKey("radar_error"), "Valid outage bulletin clears device fetch error");
            check(!details.contains("entrées renvoyées") && !details.contains("non renseigné"),
                    "Outage never presents earlier counts as current or as zero");
            for (JSONObject invalid : new JSONObject[]{
                    healthBulletin(recovered, "{\"A\":{\"ok\":\"true\"}}"),
                    healthBulletin(recovered, "{\" \":{\"ok\":true}}"),
                    healthBulletin(recovered, "{\"A\":{\"ok\":true},\" A \":{\"ok\":false}}"),
                    healthBulletin(recovered, "{}").put("sources", new JSONObject()
                            .put(new String(new char[101]).replace('\0', 'x'), new JSONObject().put("ok", true))
                            .put(new String(new char[100]).replace('\0', 'x') + "y", new JSONObject().put("ok", false))),
                    healthBulletin(recovered, "{\"A\":{\"ok\":true}}").put("checked_at", 42),
                    healthBulletin(initial, "{\"A\":{\"ok\":true}}"),
                    healthBulletin(recovered.plusSeconds(301), "{\"A\":{\"ok\":true}}")}) {
                boolean rejected = false;
                try { RadarHealth.accept(store, invalid, recovered, () -> true); }
                catch (JSONException | IllegalArgumentException expected) { rejected = true; }
                check(rejected && cached.equals(store.getAll()), "Bad health bulletin leaves cache unchanged");
            }
            JSONObject valid = healthBulletin(recovered, """
                    {"A":{"ok":true},"C":{"ok":false}}
                    """);
            RadarHealth.accept(store, valid, recovered, () -> false);
            check(cached.equals(store.getAll()), "Cancelled refresh does not replace cache");
            RadarHealth.accept(store, valid, recovered, () -> true);
            var after = store.getAll();
            String finalDetails = RadarHealth.details(after.get("radar_sources"), after.get("radar_date"), recovered);
            check(WidgetStatus.radarCachedSummary(after, recovered).contains("1/2 sources")
                    && recovered.toString().equals(after.get("radar_success")), "Partial recovery updates widget summary");
            check(finalDetails.contains("A — accessible") && !finalDetails.contains("B —")
                    && finalDetails.contains("C — en échec"), "Recovered and removed source states stay distinct");
            RadarHealth.accept(store, healthBulletin(recovered, "{}").put("sources", new JSONObject()
                    .put("A", new JSONObject().put("ok", false).put("last_ok_at", recovered.toString()))),
                    recovered, () -> true);
            check(store.getInt("radar_ok", -1) == 0
                    && recovered.toString().equals(store.getAll().get("radar_success")),
                    "Same-instant failed replay preserves locally observed success, not availability");
        } finally { store.edit().clear().commit(); }
    }

    private static void checkFxWidgetCache(Context context) {
        android.content.SharedPreferences cache = context.getSharedPreferences(OrionWidget.CACHE, Context.MODE_PRIVATE);
        String[] keys = {"fx_date", "fx_summary", "fx_error"};
        String[] before = new String[keys.length];
        for (int i = 0; i < keys.length; i++) before[i] = cache.getString(keys[i], null);
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Europe/Paris"));
        String fixture = "1 EUR = 1.2345 USD · 0.8 GBP · 0.9 CHF · 150.0 JPY";
        try {
            check(cache.edit().putString("fx_summary", fixture).remove("fx_error")
                    .putString("fx_date", "0000-01-01").commit(), "Invalid FX date fixture");
            check(OrionWidget.body(context, 5).contains("Date inconnue")
                    && !OrionWidget.body(context, 5).contains(fixture), "Invalid year hidden");
            check(cache.edit().putInt("fx_date", 42).commit(), "Invalid FX type fixture");
            check(OrionWidget.body(context, 5).contains("Date inconnue")
                    && !OrionWidget.body(context, 5).contains(fixture), "Invalid type hidden");
            check(cache.edit().putString("fx_date", today.plusDays(2).toString()).commit(), "Future FX fixture");
            check(OrionWidget.body(context, 5).contains("Date invalide")
                    && !OrionWidget.body(context, 5).contains(fixture), "Future fixing hidden");
            check(cache.edit().putString("fx_date", today.minusDays(5).toString())
                    .putString("fx_error", "fetch").commit(), "Last valid stale FX fixture");
            String stale = OrionWidget.body(context, 5);
            check(stale.contains(fixture) && stale.contains("Périmé")
                    && stale.contains("Dernière actualisation en échec"), "Stale cache and failure shown");
            check(cache.edit().putInt("fx_error", 42).commit(), "Corrupt FX error marker");
            String retained = OrionWidget.body(context, 5);
            check(retained.contains(fixture) && retained.contains("Périmé")
                    && retained.contains("état illisible"), "Unreadable FX marker preserves stale fixing");
            check(cache.edit().putString("fx_date", today.toString()).remove("fx_error").commit(), "Valid FX fixture");
            String valid = OrionWidget.body(context, 5);
            check(valid.contains(fixture) && valid.contains("Fixing du")
                    && !valid.contains("Dernière actualisation en échec"), "Recovered cache displayed");
            check(cache.edit().remove("fx_summary").commit(), "Missing FX summary fixture");
            String missing = OrionWidget.body(context, 5);
            check(missing.contains("Fixing local incomplet ou illisible") && !missing.contains("Fixing du"),
                    "Missing rates never look like a current fixing");
            check(cache.edit().putString("fx_summary", fixture.replace("1.2345", "0")).commit(),
                    "Invalid FX summary fixture");
            String invalid = OrionWidget.body(context, 5);
            check(invalid.contains("Fixing local incomplet ou illisible") && !invalid.contains("0 USD"),
                    "Corrupt rates are hidden");
            check(cache.edit().putInt("fx_summary", 42).commit(), "Invalid FX summary type");
            check(OrionWidget.body(context, 5).contains("Fixing local incomplet ou illisible"),
                    "Wrong rate type is isolated");
            check(cache.edit().putString("fx_summary", fixture).commit(), "Restore valid synthetic fixing");
            View recovered = OrionWidget.views(context, 100009, 5).apply(context, new FrameLayout(context));
            check(((TextView) recovered.findViewById(R.id.body)).getText().toString().contains(fixture),
                    "Valid rates recover in the real widget");
        } finally {
            android.content.SharedPreferences.Editor restore = cache.edit();
            for (int i = 0; i < keys.length; i++) {
                if (before[i] == null) restore.remove(keys[i]); else restore.putString(keys[i], before[i]);
            }
            restore.commit();
        }
    }

    private static void checkWidgetClockRedraw(Context context) {
        var count = new java.util.concurrent.atomic.AtomicInteger();
        check(OrionWidget.handleClockChange(Intent.ACTION_TIME_CHANGED, count::incrementAndGet)
                && count.get() == 1, "Clock correction redraws exactly once");
        check(!OrionWidget.handleClockChange(null, count::incrementAndGet)
                && !OrionWidget.handleClockChange(Intent.ACTION_TIMEZONE_CHANGED, count::incrementAndGet)
                && !OrionWidget.handleClockChange(AppWidgetManager.ACTION_APPWIDGET_UPDATE, count::incrementAndGet)
                && !OrionWidget.handleClockChange("org.orion.radar.NEXT", count::incrementAndGet)
                && count.get() == 1, "Other widget actions do not enter clock-only routing");
        var settings = context.getSharedPreferences(OrionWidget.SETTINGS, Context.MODE_PRIVATE);
        var cache = context.getSharedPreferences(OrionWidget.CACHE, Context.MODE_PRIVATE);
        var beforeSettings = settings.getAll();
        var beforeCache = cache.getAll();
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        check(scheduler != null, "Job scheduler available");
        var beforeJobs = new java.util.HashSet<Integer>();
        for (var job : scheduler.getAllPendingJobs()) beforeJobs.add(job.getId());
        // Direct receiver invocation; does not change the emulator clock or spoof a system broadcast.
        new OrionWidget().onReceive(context, new Intent(Intent.ACTION_TIME_CHANGED));
        var afterJobs = new java.util.HashSet<Integer>();
        for (var job : scheduler.getAllPendingJobs()) afterJobs.add(job.getId());
        check(beforeSettings.equals(settings.getAll()) && beforeCache.equals(cache.getAll())
                && beforeJobs.equals(afterJobs), "Clock-only redraw preserves cache, consent and pending jobs");
    }

    private static void checkWidgetSettingsIsolation(Context context) {
        var settings = context.getSharedPreferences(OrionWidget.SETTINGS, Context.MODE_PRIVATE);
        var cache = context.getSharedPreferences(OrionWidget.CACHE, Context.MODE_PRIVATE);
        // Use separate keys and restore the original typed values, even after a failure.
        var old = settings.getAll();
        var oldCache = cache.getAll();
        try {
            check(settings.edit().putString(OrionWidget.PAGE_MASK, "63")
                    .putString(OrionWidget.PORTFOLIO_VISIBLE, "true")
                    .putInt(StrategyWidgetSummary.KEY, 42).commit(), "Corrupt settings fixture");
            check(cache.edit().remove(PublicAlertInbox.KEY).putInt("alerts_error", 42).commit(), "Corrupt alert marker without bulletin");
            check(WidgetSettings.enabled(settings.getAll(), OrionWidget.PAGE_MASK) == 1, "Only radar on corrupt mask");
            check(OrionWidget.body(context, 1).equals("Ouvrir les positions locales dans ORION."), "Consent fails closed");
            check(OrionWidget.body(context, 2).equals(StrategyWidgetSummary.EMPTY), "Unreadable strategy snapshot hidden");
            String missing = OrionWidget.body(context, 3);
            check(missing.contains("Alertes non synchronisées") && missing.contains("état illisible"),
                    "Unreadable refresh marker does not imply a cached bulletin");
            String stamp = Instant.now().minusSeconds(60).toString();
            String bulletin = "{\"schema_version\":1,\"updated_at\":\"" + stamp + "\",\"alerts\":["
                    + "{\"id\":\"isolation-fixture\",\"published_at\":\"" + stamp
                    + "\",\"title\":\"Synthetic retained alert\"}]}";
            check(cache.edit().putString(PublicAlertInbox.KEY, bulletin).commit(), "Seed valid alert cache");
            View alertView = OrionWidget.views(context, 100008, 3).apply(context, new FrameLayout(context));
            String retained = ((TextView) alertView.findViewById(R.id.body)).getText().toString();
            check(retained.contains("Synthetic retained alert") && retained.contains(stamp)
                    && retained.contains("état illisible") && retained.contains("1 alerte en cache"),
                    "Alert failure isolated without hiding the validated cached bulletin");
            check(cache.edit().putInt(PublicAlertInbox.KEY, 42).commit(), "Corrupt alert bulletin");
            String invalid = OrionWidget.body(context, 3);
            check(invalid.contains("Bulletin local illisible") && invalid.contains("état illisible")
                    && !invalid.contains("Synthetic retained alert"), "Invalid payload is still refused");
            check(OrionWidget.body(context, 4).equals("Assistant local non intégré."), "Unrelated page remains accessible");
            check(settings.getString(OrionWidget.PORTFOLIO_VISIBLE, "").equals("true"), "No implicit consent repair");
            check(cache.getInt("alerts_error", 0) == 42, "Cache not silently overwritten");
        } finally {
            var restore = settings.edit();
            for (String key : new String[] {OrionWidget.PAGE_MASK, OrionWidget.PORTFOLIO_VISIBLE, StrategyWidgetSummary.KEY}) {
                Object value = old.get(key);
                if (value == null) restore.remove(key);
                else if (value instanceof Integer n) restore.putInt(key, n);
                else if (value instanceof Boolean b) restore.putBoolean(key, b);
                else if (value instanceof String v) restore.putString(key, v);
            }
            restore.commit();
            var restoreCache = cache.edit();
            for (String key : new String[] {PublicAlertInbox.KEY, "alerts_error"}) {
                Object value = oldCache.get(key);
                if (value == null) restoreCache.remove(key);
                else if (value instanceof String v) restoreCache.putString(key, v);
                else if (value instanceof Integer n) restoreCache.putInt(key, n);
                else if (value instanceof Boolean v) restoreCache.putBoolean(key, v);
                else if (value instanceof Long v) restoreCache.putLong(key, v);
                else if (value instanceof Float v) restoreCache.putFloat(key, v);
                else if (value instanceof java.util.Set<?> v) {
                    java.util.Set<String> strings = new java.util.HashSet<>();
                    for (Object element : v) strings.add((String) element);
                    restoreCache.putStringSet(key, strings);
                }
            }
            restoreCache.commit();
        }
    }

    private static void checkHistoryImport() throws Exception {
        LocalDate start = LocalDate.of(2026, 1, 1);
        StringBuilder json = new StringBuilder("{\"symbol\":\"TEST\",\"currency\":\"EUR\","
                + "\"source\":\"Test fixture\",\"adjusted\":true,\"bars\":[");
        for (int i = 0; i < 62; i++) {
            if (i > 0) json.append(',');
            json.append("{\"date\":\"").append(start.plusDays(i))
                .append("\",\"open\":100,\"high\":101,\"low\":99,\"close\":100}");
        }
        byte[] bytes = json.append("]}").toString().getBytes(StandardCharsets.UTF_8);
        PriceHistory history = PriceHistory.read(new ByteArrayInputStream(bytes));
        check(history.bars().size() == 62 && history.sha256().matches("[0-9a-f]{64}"), "OHLC import");
        JSONObject metadata = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        metadata.put("symbol", "XPAR:TEST");
        metadata.put("price_basis", "raw");
        try {
            PriceHistory.read(new ByteArrayInputStream(metadata.toString().getBytes(StandardCharsets.UTF_8)));
            throw new AssertionError("Contradictory adjusted/raw JSON accepted");
        } catch (IllegalArgumentException expected) {
            // Neither analysis nor association may trust contradictory declarations.
        }
        metadata.remove("adjusted");
        try {
            PriceHistory.read(new ByteArrayInputStream(metadata.toString().getBytes(StandardCharsets.UTF_8)));
            throw new AssertionError("Raw JSON missing its boolean declaration accepted");
        } catch (IllegalArgumentException expected) {
            // An explicit false boolean is required for raw.
        }
        metadata.put("adjusted", false);
        check(PriceHistory.read(new ByteArrayInputStream(metadata.toString().getBytes(StandardCharsets.UTF_8)))
                .canAssociatePosition(), "JSON explicitly documented raw is eligible");
        metadata.put("symbol", "NYSE American:FA");
        PriceHistory namedMarket = PriceHistory.read(new ByteArrayInputStream(
                metadata.toString().getBytes(StandardCharsets.UTF_8)));
        check(!namedMarket.canAssociatePosition() && namedMarket.bars().size() == 62,
                "Raw JSON with a literal market remains descriptive but cannot route to a position");
        String rawReport = ResearchActivity.summarize(namedMarket, start.plusDays(61));
        check(rawReport.contains("identifiant PLACE:SYMBOLE incompatible")
                && rawReport.contains("Base de prix déclarée : brute · déclaration non authentifiée.")
                && rawReport.contains("Plan indisponible. Série non déclarée ajustée")
                && !rawReport.contains("Backtest historique"), "Explain raw basis independently of position key eligibility");
        metadata.put("symbol", "XPAR:TEST");
        metadata.remove("price_basis");
        check(!PriceHistory.read(new ByteArrayInputStream(metadata.toString().getBytes(StandardCharsets.UTF_8)))
                .canAssociatePosition(), "Legacy false flag alone does not confirm the close is raw");
        metadata.put("adjusted", true);
        metadata.put("price_basis", "unrecognized");
        PriceHistory unknown = PriceHistory.read(new ByteArrayInputStream(metadata.toString().getBytes(StandardCharsets.UTF_8)));
        check(!unknown.adjusted() && !unknown.canAssociatePosition()
                && !ResearchActivity.summarize(unknown, start.plusDays(61)).contains("Backtest historique")
                && ResearchActivity.summarize(unknown, start.plusDays(61))
                    .contains("Base de prix déclarée : non confirmée · déclaration non authentifiée."),
                "Unrecognized basis remains readable but cannot enable analysis requiring adjustment");
        String report = ResearchActivity.summarize(history, start.plusDays(61));
        check(report.contains("Test fixture") && report.contains("Trades clôturés : 0")
                && report.contains("Base de prix déclarée : ajustée · déclaration non authentifiée."), "OHLC report");
        check(report.contains("Plan indisponible. La moyenne mobile des 20 séances ne dépasse pas celle des 50 séances."),
                "Report explains the actual rejected technical criterion");
        String boundary = ResearchActivity.summarize(history, start.plusDays(68));
        check(boundary.contains("Plan indisponible. La moyenne mobile des 20 séances")
                && boundary.contains("Backtest historique"), "Seven-day boundary retains technical explanation");
        String stale = ResearchActivity.summarize(history, start.plusDays(69));
        check(stale.contains("Plan indisponible. Dernière clôture vieille de 8 jours (maximum 7)")
                && stale.contains("Backtest historique"), "Stale plan explains age while retaining historical backtest");
        check(report.contains("Période simulée : du " + start.plusDays(60) + " au " + start.plusDays(61))
                && report.contains("Capital final simulé : 10000 EUR")
                && report.contains("position ouverte valorisée, frais de sortie simulés inclus"),
                "Backtest dates exclude warmup and final equity includes marked open positions");
        check(report.contains("Trades gagnants / perdants / neutres : 0 / 0 / 0")
                && report.contains("Résultat net des trades clôturés : 0 ")
                && report.contains("Taux de réussite (sur tous les trades clôturés) : —")
                && report.contains("Facteur de profit : —")
                && report.contains("position finale ouverte exclue"), "No closed trades have undefined ratios");
        check(report.contains("Journal des trades simulés : aucun trade clôturé."), "Empty simulated trade journal visible");
        check(report.contains("Volatilité / risque baissier par observation importée")
                && report.contains("Sharpe / Sortino par observation importée")
                && report.contains("Non annualisés ; n = 2")
                && report.contains("1 % de risque brut, hors frais et écarts de cours"), "OHLC risk report");
        // A numerically unrepresentable benchmark must not erase a valid OHLC analysis.
        var extreme = new java.util.ArrayList<PriceResearch.Bar>();
        for (int i = 0; i < 62; i++) {
            double price = i == 61 ? 1e200 : 1e-200;
            extreme.add(new PriceResearch.Bar(start.plusDays(i), price, price, price, price));
        }
        var extremeHistory = new PriceHistory("XPAR:TEST", "EUR", "Synthetic overflow fixture",
                true, extreme, history.sha256(), false);
        String partialReport = ResearchActivity.summarize(extremeHistory, start.plusDays(61));
        check(partialReport.contains("Synthetic overflow fixture") && partialReport.contains("MM20 / MM50 / MM200")
                && partialReport.contains("Backtest indisponible : calcul hors plage numérique")
                && !partialReport.contains("Capital final simulé") && !partialReport.contains("Rendement :"),
                "Simulation overflow keeps independent analysis without fabricated performance");
        // A finite benchmark can overflow only when converted to a percentage.
        var large = new java.util.ArrayList<PriceResearch.Bar>();
        for (int i = 0; i < 62; i++) {
            double price = i == 61 ? 1e307 : 1;
            large.add(new PriceResearch.Bar(start.plusDays(i), price, price, price, price));
        }
        var largeHistory = new PriceHistory("XPAR:TEST", "EUR", "Synthetic percentage fixture",
                true, large, history.sha256(), false);
        String largeReport = ResearchActivity.summarize(largeHistory, start.plusDays(61));
        check(largeReport.contains("Achat-conservation : ")
                && largeReport.contains("E+308 %")
                && !largeReport.contains("Infinity") && !largeReport.contains("∞")
                && largeReport.contains("Capital final simulé"),
                "Representable simulation keeps a finite percentage presentation");
        String future = ResearchActivity.summarize(history, start.plusDays(60));
        check(!future.contains("Backtest historique")
                && future.contains("Plan indisponible. Dernière clôture datée dans le futur"), "Future prices excluded and explained");
        LocalDate today = start.plusDays(61);
        check(PriceHistory.read(new ByteArrayInputStream(bytes), today).bars().size() == 62,
                "JSON accepts the declared current UTC date");
        rejectHistory(bytes, today.minusDays(1));
        String valid = new String(bytes, StandardCharsets.UTF_8);
        rejectHistory(valid.replace(start.toString(), "0000-01-01").getBytes(StandardCharsets.UTF_8), today);
        rejectHistory(valid.replace(start.plusDays(1).toString(), start.toString())
                .getBytes(StandardCharsets.UTF_8), today);
        rejectHistory(valid.replace("\"high\":101", "\"high\":98").getBytes(StandardCharsets.UTF_8), today);
        // The private analysis/position boundary must reject ambiguous JSON before
        // domain validation, rather than let JSONObject silently pick a field.
        for (String invalid : new String[]{
                valid.replace("\"adjusted\":true", "\"adjusted\":false,\"adjusted\":true"),
                valid.replace("\"adjusted\":true", "\"\\u0061djusted\":false,\"adjusted\":true"),
                valid.replace("\"currency\":\"EUR\"", "\"currency\":\"USD\",\"currency\":\"EUR\""),
                valid.replace("\"close\":100", "\"close\":99,\"close\":100"),
                valid + "{}",
                valid + " /* trailing */",
                valid.replace("\"symbol\":\"TEST\"", "'symbol':'TEST'"),
                valid.substring(0, valid.length() - 1) + ",\"extra\":" +
                        "[[[[[[[[[[[[[[[[[[[[[[[[[[[[[[[[0]]]]]]]]]]]]]]]]]]]]]]]]]]]]]]]]}"}) {
            rejectHistory(invalid.getBytes(StandardCharsets.UTF_8), today);
        }
        check(PriceHistory.read(new ByteArrayInputStream((" \t" + valid + "\r\n")
                .getBytes(StandardCharsets.UTF_8)), today).bars().equals(history.bars()),
                "Strict JSON accepts ordinary whitespace without modifying the data");
        byte[] malformed = valid.replace("Test fixture", "A").getBytes(StandardCharsets.UTF_8);
        int invalidByte = valid.replace("Test fixture", "A").indexOf("\"A\"") + 1;
        malformed[invalidByte] = (byte) 0xff;
        rejectHistory(malformed, today);
        byte[] bom = ("\ufeff" + valid).getBytes(StandardCharsets.UTF_8);
        PriceHistory withBom = PriceHistory.read(new ByteArrayInputStream(bom), today);
        check(withBom.bars().equals(history.bars()) && !withBom.sha256().equals(history.sha256()),
                "JSON BOM accepted without changing the original bytes digest");
    }

    private static void rejectHistory(byte[] raw, LocalDate today) throws Exception {
        try {
            PriceHistory.read(new ByteArrayInputStream(raw), today);
            throw new AssertionError("Invalid OHLC JSON accepted at import boundary");
        } catch (java.io.IOException | org.json.JSONException | IllegalArgumentException expected) {
            // Required before a report, position handoff or widget can use the history.
        }
    }
    private static void checkCsvHistoryImport() throws Exception {
        LocalDate start = LocalDate.of(2026, 1, 1);
        StringBuilder csv = new StringBuilder("date,open,high,low,close\n");
        for (int i = 0; i < 62; i++) csv.append(start.plusDays(i)).append(",100,101,99,100\n");
        byte[] raw = csv.toString().getBytes(StandardCharsets.UTF_8);
        LocalDate today = start.plusDays(61);
        PriceHistory adjusted = PriceHistory.readCsv(new ByteArrayInputStream(raw), "TEST:CSV", "EUR", "Fixture CSV", true, today);
        PriceHistory unadjusted = PriceHistory.readCsv(new ByteArrayInputStream(raw), "TEST:CSV", "EUR", "Fixture CSV", false, today);
        check(adjusted.sha256().equals(unadjusted.sha256()) && adjusted.bars().size() == 62,
                "CSV provenance hashes original bytes");
        String adjustedReport = ResearchActivity.summarize(adjusted, today);
        String unadjustedReport = ResearchActivity.summarize(unadjusted, today);
        check(adjustedReport.contains("Backtest historique")
                && adjustedReport.contains("Base de prix déclarée : ajustée"), "Adjusted CSV backtest");
        check(!unadjustedReport.contains("Backtest historique")
                && unadjustedReport.contains("Base de prix déclarée : non confirmée"), "Unadjusted CSV excludes backtest");
        check(adjustedReport.contains(adjusted.sha256()) && unadjustedReport.contains(adjusted.sha256())
                && adjustedReport.contains("les métadonnées saisies séparément ne sont pas couvertes")
                && unadjustedReport.contains("les métadonnées saisies séparément ne sont pas couvertes"),
                "Identical CSV hashes do not authenticate separately declared price basis");

        StringBuilder trending = new StringBuilder("date,open,high,low,close\n");
        for (int i = 0; i < 65; i++) {
            double mid = 100 + i / 5.0;
            trending.append(start.plusDays(i)).append(',').append(mid).append(',')
                    .append(i == 5 ? 250 : mid + 1).append(',').append(mid - 1).append(',')
                    .append(mid).append('\n');
        }
        byte[] trendingBytes = trending.toString().getBytes(StandardCharsets.UTF_8);
        LocalDate latest = start.plusDays(64);
        PriceHistory candidate = PriceHistory.readCsv(new ByteArrayInputStream(trendingBytes),
                "TEST:CSV", "EUR", "Fixture CSV", true, latest);
        var plan = PriceResearch.analyze(candidate.bars()).candidate();
        check(plan != null, "Trending fixture has a genuine technical candidate");
        String candidateReport = ResearchActivity.summarize(candidate, latest);
        check(candidateReport.contains("Candidat technique expérimental")
                && candidateReport.contains(PriceResearchAudit.describeRisk(plan))
                && candidateReport.contains("Rapport gain/risque brut : ")
                && candidateReport.contains(PriceResearchAudit.describeResistance(plan))
                && candidateReport.contains("Seuil du filtre : 2"), "CSV to report distinguishes target and resistance ratios");
        PriceHistory rawCandidate = PriceHistory.readCsv(new ByteArrayInputStream(trendingBytes),
                "TEST:CSV", "EUR", "Fixture CSV", false, latest);
        check(!ResearchActivity.summarize(candidate, latest.plusDays(8)).contains("Rapport gain/risque")
                && !ResearchActivity.summarize(rawCandidate, latest).contains("Rapport gain/risque")
                && !ResearchActivity.summarize(candidate, latest.plusDays(8)).contains("Marge jusqu’à la résistance")
                && !ResearchActivity.summarize(rawCandidate, latest).contains("Marge jusqu’à la résistance"),
                "CSV report does not expose current ratios on stale or unadjusted data");

        StringBuilder rejectedCsv = new StringBuilder("date,open,high,low,close\n");
        for (int i = 0; i < 65; i++) {
            double mid = 100 + i / 5.0;
            rejectedCsv.append(start.plusDays(i)).append(',').append(mid).append(',')
                    .append(mid + 1).append(',').append(mid - 1).append(',').append(mid).append('\n');
        }
        byte[] rejectedBytes = rejectedCsv.toString().getBytes(StandardCharsets.UTF_8);
        PriceHistory rejectedHistory = PriceHistory.readCsv(new ByteArrayInputStream(rejectedBytes),
                "TEST:CSV", "EUR", "Fixture CSV", true, latest);
        var decision = PriceResearch.analyze(rejectedHistory.bars());
        String rejectedReport = ResearchActivity.summarize(rejectedHistory, latest);
        check(decision.reason() == PriceResearch.CandidateReason.LOW_REWARD_TO_RISK
                && decision.candidate() == null && rejectedReport.contains("Plan indisponible")
                && rejectedReport.contains("Ratio du filtre rejeté")
                && !rejectedReport.contains("Candidat technique expérimental"),
                "Fresh adjusted CSV explains the numerical rejection without offering a plan");
        PriceHistory rawRejected = PriceHistory.readCsv(new ByteArrayInputStream(rejectedBytes),
                "TEST:CSV", "EUR", "Fixture CSV", false, latest);
        check(!ResearchActivity.summarize(rejectedHistory, latest.plusDays(8)).contains("Ratio du filtre rejeté")
                && !ResearchActivity.summarize(rawRejected, latest).contains("Ratio du filtre rejeté"),
                "Rejected filter levels are not presented as current for stale or raw data");
    }


    private void awaitHistoryImport(ResearchActivity activity) {
        long deadline = SystemClock.elapsedRealtime() + 15_000;
        boolean[] ready = {false};
        do {
            runOnMainSync(() -> ready[0] = findButton(activity.getWindow().getDecorView(),
                    "Importer un historique OHLC").isEnabled());
            if (ready[0]) return;
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError("Local history import did not finish");
    }

    private static final class StalledHistory extends java.io.FilterInputStream {
        final java.util.concurrent.CountDownLatch started = new java.util.concurrent.CountDownLatch(1);
        final java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        final java.util.concurrent.CountDownLatch closed = new java.util.concurrent.CountDownLatch(1);

        StalledHistory(byte[] data) { super(new ByteArrayInputStream(data)); }

        @Override public int read(byte[] bytes, int offset, int count) throws java.io.IOException {
            started.countDown();
            // Simulate a provider that ignores worker interruption during read.
            for (;;) {
                try {
                    if (!release.await(20, java.util.concurrent.TimeUnit.SECONDS))
                        throw new java.io.IOException("Stalled fixture deadline");
                    return super.read(bytes, offset, count);
                } catch (InterruptedException ignored) { }
            }
        }

        @Override public void close() throws java.io.IOException {
            super.close();
            closed.countDown();
        }
    }

    private void checkHistoryRecovery(ResearchActivity activity, byte[] valid, String published,
                                      android.content.SharedPreferences prefs) throws Exception {
        byte[] late = new String(valid, StandardCharsets.UTF_8)
                .replace("Synthetic flow fixture", "Late import fixture").getBytes(StandardCharsets.UTF_8);
        for (boolean timeout : new boolean[]{false, true}) {
            StalledHistory stalled = new StalledHistory(late);
            try {
                runOnMainSync(() -> activity.readHistory(() -> stalled, null, timeout ? 1_500 : 10_000));
                check(stalled.started.await(5, java.util.concurrent.TimeUnit.SECONDS), "Stalled stream began reading");
                if (!timeout) runOnMainSync(() -> check(findButton(activity.getWindow().getDecorView(),
                        "Annuler l’import").performClick(), "Cancel stalled import"));
                awaitHistoryImport(activity);
                runOnMainSync(() -> {
                    View screen = activity.getWindow().getDecorView();
                    check(containsText(screen, timeout ? "Lecture trop longue" : "Import annulé"),
                            "Stalled import stops blocking the screen");
                    check(activity.showShareConfirmation() == null, "Abandoned read cannot be shared");
                    check(!findButton(screen, ResearchActivity.AUDIT_LABEL).isShown(),
                            "Abandoned read cannot leave a previous explanation visible");
                    activity.readHistory(() -> new ByteArrayInputStream(valid), null);
                });
                awaitHistoryImport(activity);
                stalled.release.countDown();
                check(stalled.closed.await(5, java.util.concurrent.TimeUnit.SECONDS), "Late stream closed after release");
                // Allow a late result to reach the main loop, then inspect the retry.
                SystemClock.sleep(150);
                waitForIdleSync();
                runOnMainSync(() -> {
                    View screen = activity.getWindow().getDecorView();
                    check(containsText(screen, "Synthetic flow fixture") && !containsText(screen, "Late import fixture"),
                            "Late worker cannot overwrite successful retry");
                    check(findButton(screen, ResearchActivity.AUDIT_LABEL).isShown()
                                    && !containsShownText(screen, "pas une preuve d’exactitude"),
                            "A correct retry restores only a collapsed explanation");
                });
                check(published.equals(prefs.getString(StrategyWidgetSummary.KEY, "")),
                        "Cancel, timeout and retry do not change the consented widget");
            } finally { stalled.release.countDown(); }
        }
    }

    private void checkHistoryProviderFailures(ResearchActivity activity, byte[] valid, String published,
                                             android.content.SharedPreferences prefs) {
        final String privateMarker = "PRIVATE synthetic provider detail";
        for (int stage = 0; stage < 4; stage++) {
            final int failureStage = stage;
            runOnMainSync(() -> activity.readHistory(() -> {
                if (failureStage == 0) throw new IllegalStateException(privateMarker);
                if (failureStage == 1) return null;
                return new java.io.FilterInputStream(new ByteArrayInputStream(valid)) {
                    @Override public int read(byte[] bytes, int offset, int count) throws java.io.IOException {
                        if (failureStage == 2) throw new UnsupportedOperationException(privateMarker);
                        return super.read(bytes, offset, count);
                    }
                    @Override public int read() throws java.io.IOException {
                        if (failureStage == 2) throw new UnsupportedOperationException(privateMarker);
                        return super.read();
                    }
                    @Override public void close() throws java.io.IOException {
                        super.close();
                        if (failureStage == 3) throw new IllegalStateException(privateMarker);
                    }
                };
            }, null, 5_000));
            awaitHistoryImport(activity);
            runOnMainSync(() -> {
                View root = activity.getWindow().getDecorView();
                check(containsText(root, "Lecture impossible"), "Provider failure gives immediate generic error");
                check(!containsText(root, privateMarker), "Provider error detail stays private");
                check(!findButton(root, ResearchActivity.AUDIT_LABEL).isShown(), "Failed import clears audit");
                check(!findButton(root, "Associer la clôture à une position").isEnabled(),
                        "Failed import cannot associate a position");
                check(activity.showShareConfirmation() == null, "Failed import cannot share a strategy");
                activity.readHistory(() -> new ByteArrayInputStream(valid), null);
            });
            awaitHistoryImport(activity);
            runOnMainSync(() -> {
                View root = activity.getWindow().getDecorView();
                check(containsText(root, "Synthetic flow fixture"), "Successful retry restores report");
                check(findButton(root, ResearchActivity.AUDIT_LABEL).isShown(), "Successful retry restores audit");
            });
            check(published.equals(prefs.getString(StrategyWidgetSummary.KEY, "")),
                    "Provider failure and retry preserve prior explicit widget consent");
        }
    }

    private void checkLicensedHistoryFiles() throws Exception {
        android.content.res.AssetManager assets = getContext().getAssets();
        String symbol = "XNAS:AAPL";
        String source = "Quandl WIKI via Bokeh - historique brut archivé";
        LocalDate today = LocalDate.now(java.time.ZoneOffset.UTC);
        PriceHistory csv, json;
        try (java.io.InputStream input = assets.open("aapl-wiki-90.csv")) {
            csv = PriceHistory.readCsv(input, symbol, "USD", source, false, true, today);
        }
        try (java.io.InputStream input = assets.open("aapl-wiki-90.json")) {
            json = PriceHistory.read(input, today);
        }
        check(csv.bars().equals(json.bars()) && !csv.sha256().equals(json.sha256()),
                "Archival raw CSV and converted JSON preserve OHLC and their own file digests");
        List<PriceResearch.Bar> bars = csv.bars();
        check(bars.size() == 90 && bars.get(0).date().equals(LocalDate.of(2012, 10, 18))
                && bars.get(89).date().equals(LocalDate.of(2013, 3, 1))
                && Math.abs(bars.get(89).close() - 430.47) < 1e-10,
                "Pinned AAPL dates and raw close, not the adjusted-close column");
        check(csv.canAssociatePosition() && json.canAssociatePosition() && !csv.adjusted() && !json.adjusted()
                && symbol.equals(json.symbol()) && "USD".equals(json.currency()) && source.equals(json.source()),
                "Both imports retain explicit raw provenance and exact security identity");
        PositionBook.Asset asset = new PositionBook.Asset(symbol, "USD");
        PositionBook.Quote archived = new PositionBook.Quote(new BigDecimal("430.47"), bars.get(89).date(),
                source, csv.sha256(), TwseDailyQuote.ComparisonHint.UNKNOWN, true);
        PositionBook.Position hypothetical = new PositionBook.Position(asset, BigDecimal.ONE,
                new BigDecimal("500"), new BigDecimal("450"), new BigDecimal("550"), archived);
        check(hypothetical.status(atNoonUtc(today)).contains("hors fenêtre"),
                "Old raw close below stop still produces no current threshold observation");
        Context context = getTargetContext();
        ResearchActivity screen = (ResearchActivity) startActivitySync(ResearchActivity.forSelection(context, symbol)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            for (boolean nativeCsv : new boolean[]{true, false}) {
                runOnMainSync(() -> screen.readHistory(() ->
                        assets.open(nativeCsv ? "aapl-wiki-90.csv" : "aapl-wiki-90.json"),
                        nativeCsv ? new ResearchActivity.CsvMetadata(symbol, "USD", source, false, true) : null));
                awaitHistoryImport(screen);
                runOnMainSync(() -> {
                    View root = screen.getWindow().getDecorView();
                    check(containsText(root, "Séances : 90") && containsText(root, "Clôture : 430,47")
                            && containsText(root, source) && containsText(root, "Plan indisponible")
                            && !containsText(root, "Backtest historique") && screen.showShareConfirmation() == null,
                            "Historical import is readable but not a current strategy or adjusted backtest");
                });
            }
        } finally { runOnMainSync(screen::finish); }
        ResearchActivity other = (ResearchActivity) startActivitySync(ResearchActivity.forSelection(context, "XPAR:AAPL")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            runOnMainSync(() -> other.readHistory(() -> assets.open("aapl-wiki-90.json"), null));
            awaitHistoryImport(other);
            runOnMainSync(() -> {
                View root = other.getWindow().getDecorView();
                check(containsText(root, "Historique refusé") && !containsText(root, "Clôture :"),
                        "The same ticker on the wrong exchange is refused");
            });
        } finally { runOnMainSync(other::finish); }
    }

    private void checkTwseArchiveMetadata(android.content.res.AssetManager assets, String fixture) throws Exception {
        byte[] raw;
        try (java.io.InputStream input = assets.open(fixture);
             java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            for (int n; (n = input.read(buffer)) != -1;) output.write(buffer, 0, n);
            raw = output.toByteArray();
        }
        LocalDate today = LocalDate.of(2026, 12, 15);
        String original = new String(raw, StandardCharsets.UTF_8);
        PriceHistory valid = PriceHistory.read(new ByteArrayInputStream(raw), today);
        check(!valid.adjusted() && !valid.canAssociatePosition()
                && ResearchActivity.summarize(valid, today).contains("origine et exactitude non authentifiées"),
                "Recognized archive remains descriptive and identifies the limit of provenance checks");
        // Synthetic symbol substitution tests the metadata contract, not actual MediaTek data.
        JSONObject third = new JSONObject(original).put("symbol", "XTAI:2454");
        PriceHistory mediatek = PriceHistory.read(new ByteArrayInputStream(
                third.toString().getBytes(StandardCharsets.UTF_8)), today);
        check("XTAI:2454".equals(mediatek.symbol()) && "TWD".equals(mediatek.currency())
                && !mediatek.adjusted() && !mediatek.canAssociatePosition(),
                "Explicit MediaTek archive is descriptive only");
        third.put("currency", "USD");
        rejectHistory(third.toString().getBytes(StandardCharsets.UTF_8), today);
        for (String mutation : new String[]{"adjusted", "raw", "currency", "symbol", "hash", "hint", "date"}) {
            JSONObject obj = new JSONObject(original);
            JSONObject first = obj.getJSONArray("bars").getJSONObject(0);
            switch (mutation) {
                case "adjusted": obj.put("adjusted", true); break;
                case "raw": obj.put("price_basis", "raw"); break;
                case "currency": obj.put("currency", "USD"); break;
                case "symbol": obj.put("symbol", "XTAI:9999"); break;
                case "hash": first.remove("csv_sha256"); break;
                case "hint": first.put("comparison_hint", "certified"); break;
                case "date": first.put("date", "2017-05-22"); break;
            }
            rejectHistory(obj.toString().getBytes(StandardCharsets.UTF_8), today);
        }
    }

    private void checkSyntheticTwseHistoryExport() throws Exception {
        android.content.res.AssetManager assets = getContext().getAssets();
        String fixture = "twse-synthetic-export.json";
        checkTwseArchiveMetadata(assets, fixture);
        PriceHistory history;
        try (java.io.InputStream input = assets.open(fixture)) {
            history = PriceHistory.read(input, LocalDate.of(2026, 12, 15));
        }
        List<PriceResearch.Bar> bars = history.bars();
        check("XTAI:2330".equals(history.symbol()) && "TWD".equals(history.currency())
                && bars.size() == 15 && bars.get(0).date().equals(LocalDate.of(2021, 1, 4))
                && bars.get(14).date().equals(LocalDate.of(2021, 1, 25))
                && bars.get(14).close() == 125
                && bars.stream().noneMatch(bar -> bar.date().equals(LocalDate.of(2021, 1, 11))),
                "Python-exported synthetic TWSE series preserves ID, dates, gaps and closes");
        check(!history.adjusted() && !history.canAssociatePosition(),
                "Python TWSE export cannot change portfolio mark or derive adjusted strategies");
        Context context = getTargetContext();
        ResearchActivity screen = (ResearchActivity) startActivitySync(
                ResearchActivity.forSelection(context, history.symbol()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        byte[] wrong;
        byte[] csvBytes;
        try {
            boolean verifySelectedUri = android.os.Build.VERSION.SDK_INT >= 35;
            if (verifySelectedUri) {
                selectSyntheticHistoryInSystemPicker(screen);
            } else {
                // Older CI retains the direct byte-stream test and independent
                // real picker cancellation coverage, not a selected-URI claim.
                runOnMainSync(() -> screen.readHistory(() -> assets.open(fixture), null));
            }
            awaitHistoryImport(screen);
            runOnMainSync(() -> {
                View root = screen.getWindow().getDecorView();
                check(containsText(root, "Devise requise : TWD")
                        && containsText(root, "Séances : 15") && containsText(root, "Plan indisponible")
                        && !containsText(root, "Backtest historique")
                        && !findButton(root, "Associer la clôture à une position").isEnabled()
                        && screen.showShareConfirmation() == null,
                        "A selected synthetic exchange archive is read but stays descriptive");
                var audit = findButton(root, ResearchActivity.AUDIT_LABEL);
                // The report now shares the rejection reason; only the audit has this full provenance caveat.
                String auditOnly = "pas une preuve d’exactitude";
                String reportReason = "Plan indisponible. Série non déclarée ajustée";
                check(audit != null && audit.isShown()
                                && containsShownText(root, reportReason)
                                && containsText(root, auditOnly) && !containsShownText(root, auditOnly),
                        "Local audit is collapsed by default while the report explains rejection");
                check(audit.performClick() && containsShownText(root, auditOnly)
                                && containsShownText(root, reportReason)
                                && !containsShownText(root, "Stop ="),
                        "Expand audit for raw history without exposing a plan");
                var closeAudit = findButton(root, ResearchActivity.AUDIT_CLOSE);
                check(closeAudit != null && closeAudit.isShown() && closeAudit.performClick()
                                && containsText(root, auditOnly) && !containsShownText(root, auditOnly)
                                && containsShownText(root, reportReason)
                                && findButton(root, ResearchActivity.AUDIT_LABEL).isShown(),
                        "Collapse audit again without hiding the report rejection");
            });
            if (verifySelectedUri) {
                Bundle evidence = new Bundle();
                evidence.putInt("ORION_SYSTEM_PICKER_JSON_OK", android.os.Build.VERSION.SDK_INT);
                sendStatus(0, evidence);
            }
            // Same exact symbol but an incompatible price unit must not yield an actionable result.
            StringBuilder wrongJson = new StringBuilder("{\"symbol\":\"XTAI:2330\",\"currency\":\"USD\","
                    + "\"source\":\"Synthetic currency mismatch\",\"adjusted\":true,\"bars\":[");
            StringBuilder csv = new StringBuilder("date,open,high,low,close\n");
            LocalDate today = LocalDate.now(java.time.ZoneOffset.UTC);
            for (int i = 0; i < 62; i++) {
                String day = today.minusDays(61 - i).toString();
                if (i > 0) wrongJson.append(',');
                wrongJson.append("{\"date\":\"").append(day)
                        .append("\",\"open\":100,\"high\":101,\"low\":99,\"close\":100}");
                csv.append(day).append(",100,101,99,100\n");
            }
            wrong = wrongJson.append("]}").toString().getBytes(StandardCharsets.UTF_8);
            csvBytes = csv.toString().getBytes(StandardCharsets.UTF_8);
            runtimeStage("twse.wrongJson.importStart");
            runOnMainSync(() -> screen.readHistory(() -> new ByteArrayInputStream(wrong), null));
            runtimeStage("twse.wrongJson.awaitStart");
            awaitHistoryImport(screen);
            runtimeStage("twse.wrongJson.assertStart");
            runOnMainSync(() -> {
                View root = screen.getWindow().getDecorView();
                check(containsText(root, "Historique refusé : la devise")
                        && !containsText(root, "Backtest historique")
                        && !findButton(root, "Associer la clôture à une position").isEnabled()
                        && !findButton(root, "Afficher le résumé de cette analyse dans le widget").isEnabled(),
                        "Pilot JSON currency mismatch clears actionable results");
            });
            runtimeStage("twse.wrongJson.assertDone");
            runtimeStage("twse.wrongCsv.importStart");
            runOnMainSync(() -> screen.readHistory(() -> new ByteArrayInputStream(csvBytes),
                    new ResearchActivity.CsvMetadata("XTAI:2330", "USD", "Synthetic CSV", true, false)));
            runtimeStage("twse.wrongCsv.awaitStart");
            awaitHistoryImport(screen);
            runtimeStage("twse.wrongCsv.assertStart");
            runOnMainSync(() -> {
                View root = screen.getWindow().getDecorView();
                check(containsText(root, "Historique refusé : la devise")
                        && !findButton(root, "Afficher le résumé de cette analyse dans le widget").isEnabled(),
                        "Pilot CSV currency mismatch is refused at import boundary");
            });
            runtimeStage("twse.wrongCsv.assertDone");
            runtimeStage("twse.compatibleCsv.importStart");
            runOnMainSync(() -> screen.readHistory(() -> new ByteArrayInputStream(csvBytes),
                    new ResearchActivity.CsvMetadata("XTAI:2330", "TWD", "Synthetic CSV", true, false)));
            runtimeStage("twse.compatibleCsv.awaitStart");
            awaitHistoryImport(screen);
            runtimeStage("twse.compatibleCsv.assertStart");
            runOnMainSync(() -> {
                View root = screen.getWindow().getDecorView();
                check(containsText(root, "Backtest historique")
                        && findButton(root, "Afficher le résumé de cette analyse dans le widget").isEnabled()
                        && !findButton(root, "Associer la clôture à une position").isEnabled(),
                        "Compatible adjusted synthetic CSV recovers the local analysis and opt-in widget route");
            });
            runtimeStage("twse.compatibleCsv.assertDone");
        } finally {
            runtimeStage("twse.finish.start");
            runOnMainSync(screen::finish);
            runtimeStage("twse.finish.done");
        }
        // Finish the selected-listing screen before launching a separate unselected
        // ResearchActivity. Do not nest two instances across the real picker lifecycle.
        waitForIdleSync();
        runtimeStage("twse.freeCurrency.start");
        checkFreeHistoryCurrency(wrong, csvBytes);
        runtimeStage("twse.freeCurrency.done");
    }

    private void checkHonHaiHistoryExport() throws Exception {
        android.content.res.AssetManager assets = getContext().getAssets();
        String fixture = "twse-hon-hai-synthetic-export.json";
        checkTwseArchiveMetadata(assets, fixture);
        PriceHistory history;
        try (java.io.InputStream input = assets.open(fixture)) {
            history = PriceHistory.read(input, LocalDate.of(2026, 12, 15));
        }
        List<PriceResearch.Bar> bars = history.bars();
        check("XTAI:2317".equals(history.symbol()) && "TWD".equals(history.currency())
                && bars.size() == 15 && bars.get(0).date().equals(LocalDate.of(2021, 1, 4))
                && bars.get(14).date().equals(LocalDate.of(2021, 1, 25))
                && bars.get(14).close() == 225
                && bars.stream().noneMatch(bar -> bar.date().equals(LocalDate.of(2021, 1, 11))),
                "Hon Hai Python export preserves the independent listing, dates and synthetic prices");
        check(!history.adjusted() && !history.canAssociatePosition(),
                "Raw Hon Hai history is descriptive only");
        ResearchActivity screen = (ResearchActivity) startActivitySync(
                ResearchActivity.forPilotSelection(getTargetContext(), "XTAI:2317")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            // Use the real imported byte stream on both APIs, not a second picker claim.
            runOnMainSync(() -> screen.readHistory(() -> assets.open(fixture), null));
            awaitHistoryImport(screen);
            runOnMainSync(() -> {
                View root = screen.getWindow().getDecorView();
                check(containsText(root, "Devise requise : TWD")
                        && containsText(root, "Séances : 15") && containsText(root, "Clôture : 225")
                        && containsText(root, "Plan indisponible")
                        && !containsText(root, "Backtest historique")
                        && !findButton(root, "Associer la clôture à une position").isEnabled()
                        && screen.showShareConfirmation() == null,
                        "Hon Hai selected history stays descriptive in the research screen");
            });
            runOnMainSync(() -> screen.readHistory(() -> assets.open("twse-synthetic-export.json"), null));
            awaitHistoryImport(screen);
            runOnMainSync(() -> {
                View root = screen.getWindow().getDecorView();
                check(containsText(root, "Historique refusé : le titre")
                        && !containsText(root, "Clôture :")
                        && !findButton(root, "Associer la clôture à une position").isEnabled()
                        && !findButton(root, "Afficher le résumé de cette analyse dans le widget").isEnabled(),
                        "A TSMC file in the Hon Hai selection clears the prior result");
            });
            runOnMainSync(() -> screen.readHistory(() -> assets.open(fixture), null));
            awaitHistoryImport(screen);
            runOnMainSync(() -> {
                View root = screen.getWindow().getDecorView();
                check(containsText(root, "Clôture : 225") && containsText(root, "Plan indisponible")
                        && !findButton(root, "Associer la clôture à une position").isEnabled(),
                        "Correct Hon Hai file restores only the descriptive result");
            });
        } finally { runOnMainSync(screen::finish); }
    }

    private void checkFreeHistoryCurrency(byte[] wrong, byte[] csv) throws Exception {
        runtimeStage("freeCurrency.parse.start");
        LocalDate today = LocalDate.now(java.time.ZoneOffset.UTC);
        PriceHistory incompatible = PriceHistory.readCsv(new ByteArrayInputStream(csv),
                "XTAI:2330", "USD", "Synthetic CSV", false, true, today);
        check(!incompatible.canAssociatePosition(), "Known wrong currency cannot feed a position directly");
        runtimeStage("freeCurrency.launch.start");
        ResearchActivity screen = (ResearchActivity) startActivitySync(
                new Intent(getTargetContext(), ResearchActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        runtimeStage("freeCurrency.launch.done");
        try {
            runtimeStage("freeCurrency.json.start");
            runOnMainSync(() -> screen.readHistory(() -> new ByteArrayInputStream(wrong), null));
            awaitHistoryImport(screen);
            runOnMainSync(() -> {
                View root = screen.getWindow().getDecorView();
                check(containsText(root, "Historique refusé : la devise")
                        && !containsText(root, "Backtest historique")
                        && !findButton(root, "Associer la clôture à une position").isEnabled()
                        && !findButton(root, "Afficher le résumé de cette analyse dans le widget").isEnabled(),
                        "Free JSON cannot bypass the known price unit");
            });
            runtimeStage("freeCurrency.wrongCsv.start");
            runOnMainSync(() -> screen.readHistory(() -> new ByteArrayInputStream(csv),
                    new ResearchActivity.CsvMetadata("xtai:2317", "EUR", "Synthetic CSV", false, true)));
            awaitHistoryImport(screen);
            runOnMainSync(() -> {
                View root = screen.getWindow().getDecorView();
                check(containsText(root, "Historique refusé : la devise")
                        && !findButton(root, "Associer la clôture à une position").isEnabled(),
                        "Free CSV cannot bypass the known unit with lower-case key");
            });
            runtimeStage("freeCurrency.compatibleCsv.start");
            runOnMainSync(() -> screen.readHistory(() -> new ByteArrayInputStream(csv),
                    new ResearchActivity.CsvMetadata("XTAI:2317", "TWD", "Synthetic CSV", true, false)));
            awaitHistoryImport(screen);
            runOnMainSync(() -> {
                View root = screen.getWindow().getDecorView();
                check(containsText(root, "Backtest historique")
                        && findButton(root, "Afficher le résumé de cette analyse dans le widget").isEnabled(),
                        "Free CSV with compatible currency remains usable");
            });
            runtimeStage("freeCurrency.namedMarket.start");
            PriceHistory namedMarket = PriceHistory.readCsv(new ByteArrayInputStream(csv),
                    "NYSE American:FA", "USD", "Synthetic CSV", false, true, today);
            check(!namedMarket.canAssociatePosition(), "Raw CSV with a named market cannot feed a position");
            try {
                PositionsActivity.forHistory(getTargetContext(), namedMarket);
                throw new AssertionError("Incompatible named market accepted by position handoff");
            } catch (IllegalArgumentException expectedRefusal) { /* Required. */ }
            runOnMainSync(() -> screen.readHistory(() -> new ByteArrayInputStream(csv),
                    new ResearchActivity.CsvMetadata("NYSE American:FA", "USD", "Synthetic CSV", false, true)));
            awaitHistoryImport(screen);
            runOnMainSync(() -> {
                View root = screen.getWindow().getDecorView();
                check(containsText(root, "Clôture :") && containsText(root, "identifiant PLACE:SYMBOLE incompatible")
                        && !findButton(root, "Associer la clôture à une position").isEnabled(),
                        "Unsupported position key stays readable without offering association");
            });
            runtimeStage("freeCurrency.asciiKey.start");
            runOnMainSync(() -> screen.readHistory(() -> new ByteArrayInputStream(csv),
                    new ResearchActivity.CsvMetadata("xpar:ef", "EUR", "Synthetic CSV", false, true)));
            awaitHistoryImport(screen);
            runOnMainSync(() -> check(findButton(screen.getWindow().getDecorView(),
                    "Associer la clôture à une position").isEnabled(), "Compatible ASCII key restores association"));
        } finally { runOnMainSync(screen::finish); }
    }

    private void checkResearchToOfficialQuote() throws Exception {
        Context context = getTargetContext();
        for (String key : new String[]{"XTAI:2330", "XTAI:2317", "XTAI:2454", "XPAR:EF", "XTAI:9999"}) {
            ResearchActivity research = (ResearchActivity) startActivitySync(
                    ResearchActivity.forSelection(context, key).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            ActivityMonitor monitor = addMonitor(TwseQuoteActivity.class.getName(), null, false);
            Activity quote = null;
            try {
                String code = TwseDailyQuote.codeForRegistryKey(key);
                runOnMainSync(() -> {
                    var route = findButton(research.getWindow().getDecorView(), ResearchActivity.TWSE_QUOTE_LABEL);
                    check((route != null) == !code.isEmpty(), "Official quote requires an exact verified listing");
                    if (route != null) check(route.performClick(), "Open the separate quote screen explicitly");
                });
                if (!code.isEmpty()) {
                    quote = waitForMonitorWithTimeout(monitor, 10_000);
                    check(quote != null, "Native quote screen opens from research");
                    Activity opened = quote;
                    runOnMainSync(() -> {
                        View root = opened.getWindow().getDecorView();
                        var field = (android.widget.EditText) root.findViewById(R.id.twse_quote_code);
                        check(field != null && code.contentEquals(field.getText()), "Same exact listing on quote screen");
                        check(containsText(root, "Aucune lecture avant votre action.")
                                && !findButton(root, "Associer cette clôture à une position locale").isEnabled(),
                                "Navigation alone never reads or authorizes a position");
                    });
                }
            } finally {
                removeMonitor(monitor);
                if (quote != null) { Activity opened = quote; runOnMainSync(opened::finish); }
                runOnMainSync(research::finish);
                waitForIdleSync();
            }
        }
    }

    private void checkSelectedHistoryFlow() throws Exception {
        Context context = getTargetContext();
        ResearchActivity activity = (ResearchActivity) startActivitySync(
                ResearchActivity.forSelection(context, "XPAR:EF").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        LocalDate today = LocalDate.now(java.time.ZoneOffset.UTC);
        StringBuilder json = new StringBuilder("{\"symbol\":\"XPAR:EF\",\"currency\":\"EUR\","
                + "\"source\":\"Synthetic flow fixture\",\"adjusted\":true,\"bars\":[");
        for (int i = 0; i < 62; i++) {
            if (i > 0) json.append(',');
            json.append("{\"date\":\"").append(today.minusDays(61 - i))
                    .append("\",\"open\":100,\"high\":101,\"low\":99,\"close\":100}");
        }
        String fixture = json.append("]}").toString();
        byte[] valid = fixture.getBytes(StandardCharsets.UTF_8);
        byte[] wrong = fixture.replace("XPAR:EF", "XBRU:EF").getBytes(StandardCharsets.UTF_8);
        android.content.SharedPreferences prefs = context.getSharedPreferences(OrionWidget.SETTINGS, Context.MODE_PRIVATE);
        String before = prefs.getString(StrategyWidgetSummary.KEY, null);
        try {
            runOnMainSync(() -> activity.readHistory(() -> new ByteArrayInputStream(valid), null));
            awaitHistoryImport(activity);
            runOnMainSync(() -> {
                View screen = activity.getWindow().getDecorView();
                check(containsText(screen, "Backtest historique") && containsText(screen, "Synthetic flow fixture")
                                && containsText(screen, "Résultat net des trades clôturés"),
                        "Selected JSON reaches local analytics");
                check(!findButton(screen, "Associer la clôture à une position").isEnabled()
                        && findButton(screen, "Afficher le résumé de cette analyse dans le widget").isEnabled(),
                        "Adjusted JSON keeps research widget but not portfolio association");
            });
            runOnMainSync(() -> activity.readHistory(() -> new ByteArrayInputStream(wrong), null));
            awaitHistoryImport(activity);
            runOnMainSync(() -> {
                View screen = activity.getWindow().getDecorView();
                check(containsText(screen, "Historique refusé") && !containsText(screen, "Backtest historique"),
                        "Wrong market replaces previous report with refusal");
                check(!findButton(screen, "Associer la clôture à une position").isEnabled()
                        && !findButton(screen, "Afficher le résumé de cette analyse dans le widget").isEnabled(),
                        "Wrong market clears previous actionable result");
            });
            runOnMainSync(() -> activity.readHistory(() -> { throw new java.io.IOException("Private path fixture"); }, null));
            awaitHistoryImport(activity);
            runOnMainSync(() -> {
                View screen = activity.getWindow().getDecorView();
                check(containsText(screen, "Lecture impossible") && !containsText(screen, "Private path fixture"),
                        "Read failure does not expose private provider details");
                check(!findButton(screen, "Associer la clôture à une position").isEnabled()
                        && !findButton(screen, "Afficher le résumé de cette analyse dans le widget").isEnabled(),
                        "Failed import does not reactivate actions");
            });
            StringBuilder csv = new StringBuilder("date,open,high,low,close\n");
            for (int i = 0; i < 62; i++)
                csv.append(today.minusDays(61 - i)).append(",100,101,99,100\n");
            byte[] raw = csv.toString().getBytes(StandardCharsets.UTF_8);
            runOnMainSync(() -> activity.readHistory(() -> new ByteArrayInputStream(raw),
                    new ResearchActivity.CsvMetadata("XPAR:EF", "EUR", "Synthetic CSV flow", true, false)));
            awaitHistoryImport(activity);
            runOnMainSync(() -> {
                View screen = activity.getWindow().getDecorView();
                check(containsText(screen, "Synthetic CSV flow") && containsText(screen, "Backtest historique"),
                        "Compatible CSV recovers local analytics after failure");
                check(!findButton(screen, "Associer la clôture à une position").isEnabled()
                        && findButton(screen, "Afficher le résumé de cette analyse dans le widget").isEnabled(),
                        "Adjusted CSV recovery enables research summary only");
            });
            PositionBook book = new PositionBook(context);
            PositionBook.Asset asset = new PositionBook.Asset("XPAR:EF", "EUR");
            PositionBook.Position original = new PositionBook.Position(asset, new BigDecimal("2"),
                    new BigDecimal("110"), new BigDecimal("105"), new BigDecimal("120"), null);
            check(book.get(asset.key()) == null, "Synthetic history fixture requires absent position");
            boolean portfolioVisible = prefs.getBoolean(OrionWidget.PORTFOLIO_VISIBLE, false);
            PriceHistory adjusted = PriceHistory.readCsv(new ByteArrayInputStream(raw),
                    "XPAR:EF", "EUR", "Synthetic CSV flow", true, today);
            try {
                PositionsActivity.forHistory(context, adjusted);
                throw new AssertionError("Adjusted close accepted by position handoff");
            } catch (IllegalArgumentException expectedRefusal) { /* Required. */ }
            byte[] unadjusted = csv.toString().replace(",100,101,99,100", ",110,111,109,110")
                    .getBytes(StandardCharsets.UTF_8);
            PriceHistory undeclared = PriceHistory.readCsv(new ByteArrayInputStream(unadjusted),
                    "XPAR:EF", "EUR", "Synthetic raw CSV", false, today);
            check(!undeclared.canAssociatePosition(), "Unchecked CSV is not confirmed raw");
            runOnMainSync(() -> activity.readHistory(() -> new ByteArrayInputStream(unadjusted),
                    new ResearchActivity.CsvMetadata("XPAR:EF", "EUR", "Synthetic raw CSV", false, true)));
            awaitHistoryImport(activity);
            runOnMainSync(() -> {
                check(findButton(activity.getWindow().getDecorView(),
                        "Associer la clôture à une position").isEnabled(), "Documented raw CSV enables association");
                check(!findButton(activity.getWindow().getDecorView(),
                        "Afficher le résumé de cette analyse dans le widget").isEnabled()
                        && activity.showShareConfirmation() == null,
                        "Raw close may update a position but cannot publish an adjusted strategy");
            });
            checkSystemPickerCancellation(activity, prefs);
            PriceHistory expected = PriceHistory.readCsv(new ByteArrayInputStream(unadjusted),
                    "XPAR:EF", "EUR", "Synthetic raw CSV", false, true, today);
            ActivityMonitor monitor = addMonitor(PositionsActivity.class.getName(), null, false);
            Activity position = null;
            try {
                check(book.save(original), "Seed synthetic position without close");
                runOnMainSync(() -> findButton(activity.getWindow().getDecorView(),
                        "Associer la clôture à une position").performClick());
                position = waitForMonitorWithTimeout(monitor, 10_000);
                check(position != null, "Position activity launched from imported CSV");
                Activity opened = position;
                runOnMainSync(() -> check(containsText(opened.getWindow().getDecorView(), "XPAR:EF EUR")
                        && containsText(opened.getWindow().getDecorView(), "Synthetic raw CSV"),
                        "Position route retains title, currency and declared provenance"));
                check(original.equals(book.get(asset.key())), "Opening history association does not persist");
                runOnMainSync(() -> check(findButton(opened.getWindow().getDecorView(),
                        "Enregistrer la position").performClick(), "Explicit history association save"));
                PositionBook.Position saved = new PositionBook(context).get(asset.key());
                check(saved != null && saved.quote() != null, "Reloaded position retains imported close");
                check(saved.asset().equals(original.asset()) && saved.quantity().equals(original.quantity())
                        && saved.entry().equals(original.entry()) && saved.stop().equals(original.stop())
                        && saved.target().equals(original.target()), "History save preserves identity and thresholds");
                check(saved.quote().close().compareTo(new BigDecimal("110")) == 0
                        && saved.quote().date().equals(today)
                        && saved.quote().source().equals("Synthetic raw CSV")
                        && saved.quote().sha256().equals(expected.sha256()), "Stored close retains date and file provenance");
                check(saved.unrealized(atNoonUtc(today)).signum() == 0
                        && saved.status(atNoonUtc(today)).contains("entre le stop")
                        && book.widgetSummary(atNoonUtc(today)).contains("0 stop / 0 objectif / 1 entre seuils"),
                        "Raw close gives zero P/L and no stop on the paired fixture");
                runOnMainSync(() -> activity.readHistory(() -> new ByteArrayInputStream(raw),
                        new ResearchActivity.CsvMetadata("XPAR:EF", "EUR", "Synthetic CSV flow", true, false)));
                awaitHistoryImport(activity);
                runOnMainSync(() -> check(!findButton(activity.getWindow().getDecorView(),
                        "Associer la clôture à une position").isEnabled(), "Adjusted import cannot replace the raw mark"));
                check(saved.equals(book.get(asset.key())), "Adjusted import leaves confirmed raw position intact");
                // A later explicit same-session correction must not be overwritten by a consumed import.
                PositionBook.Quote corrected = new PositionBook.Quote(new BigDecimal("111"), today,
                        "Synthetic corrected close", hexFixture('c'),
                        TwseDailyQuote.ComparisonHint.UNKNOWN, true);
                PositionBook.Position revised = new PositionBook.Position(asset, saved.quantity(), saved.entry(),
                        saved.stop(), saved.target(), corrected);
                check(book.save(revised), "Seed later same-session correction");
                runOnMainSync(() -> check(findButton(opened.getWindow().getDecorView(),
                        "Enregistrer la position").performClick(), "Save again after consumed import"));
                check(revised.equals(book.get(asset.key())), "Consumed history must not replace corrected close");
                position = recreatePositions(opened);
                saveRecreatedPosition(position, revised);
                check(revised.equals(book.get(asset.key())), "Recreated consumed import must preserve corrected close");
                Activity pending = startActivitySync(PositionsActivity.forHistory(context, expected)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                try {
                    Activity beforeCancel = pending;
                    checkUi(() -> {
                        View screen = beforeCancel.getWindow().getDecorView();
                        check(findButton(screen, "Modifier " + asset.key()).performClick(), "Edit cancels pending association");
                        check(containsText(screen, "Association en attente annulée"), "Cancellation is visible");
                    });
                    pending = recreatePositions(beforeCancel);
                    saveRecreatedPosition(pending, revised);
                    check(revised.equals(book.get(asset.key())), "Recreated cancelled association must preserve corrected close");
                } finally {
                    Activity current = pending;
                    runOnMainSync(current::finish);
                }
                check(prefs.getBoolean(OrionWidget.PORTFOLIO_VISIBLE, false) == portfolioVisible,
                        "History association does not change portfolio widget consent");
            } finally {
                removeMonitor(monitor);
                if (position != null) {
                    Activity opened = position;
                    runOnMainSync(opened::finish);
                }
                check(book.remove(asset.key()), "Remove synthetic history position");
            }
            check(java.util.Objects.equals(before, prefs.getString(StrategyWidgetSummary.KEY, null)),
                    "No widget disclosure without explicit confirmation");
            runOnMainSync(() -> {
                View researchRoot = activity.getWindow().getDecorView();
                check(containsText(researchRoot, "Analyse calculée le " + today + " (UTC)"),
                        "Report identifies its calculation date");
                activity.refreshResearchClock(atNoonUtc(today.plusDays(8)));
                check(!findButton(researchRoot, "Afficher le résumé de cette analyse dans le widget").isEnabled(),
                        "Expired snapshot disables sharing on the open research screen");
                activity.refreshResearchClock(atNoonUtc(today.minusDays(1)));
                check(!findButton(researchRoot, "Afficher le résumé de cette analyse dans le widget").isEnabled(),
                        "Future snapshot cannot be shared after a clock rollback");
                check(java.util.Objects.equals(before, prefs.getString(StrategyWidgetSummary.KEY, null)),
                        "Freshness check leaves previous consent unchanged");
                activity.refreshResearchClock(atNoonUtc(today));
                check(findButton(researchRoot, "Afficher le résumé de cette analyse dans le widget").isEnabled(),
                        "Corrected UTC date restores the recent snapshot's share action");
                android.app.AlertDialog cancel = activity.showShareConfirmation();
                check(cancel != null && cancel.isShowing(), "Eligible import opens consent dialog");
                check(java.util.Objects.equals(before, prefs.getString(StrategyWidgetSummary.KEY, null)),
                        "Opening consent does not disclose anything");
                check(cancel.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick(), "Cancel consent");
            });
            waitForIdleSync();
            check(java.util.Objects.equals(before, prefs.getString(StrategyWidgetSummary.KEY, null)),
                    "Cancellation leaves previous summary unchanged");
            runOnMainSync(() -> {
                android.app.AlertDialog confirm = activity.showShareConfirmation();
                check(confirm != null && confirm.isShowing(), "Consent can be reopened");
                check(confirm.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick(), "Confirm sharing");
            });
            waitForIdleSync();
            String published = prefs.getString(StrategyWidgetSummary.KEY, "");
            check(published.equals(today + "|none"), "Only date and status persisted after consent");
            runOnMainSync(() -> {
                View rendered = OrionWidget.views(context, 100003, 2).apply(context, new FrameLayout(context));
                String body = ((TextView) rendered.findViewById(R.id.body)).getText().toString();
                check(body.contains(today.toString()) && body.contains("Aucun candidat technique")
                        && !body.contains("XPAR:EF") && !body.contains("Synthetic CSV flow")
                        && !body.contains("100"), "Consent renders minimal strategy data");
            });
            checkHistoryRecovery(activity, valid, published, prefs);
            checkHistoryProviderFailures(activity, valid, published, prefs);
            runOnMainSync(() -> activity.readHistory(() -> new ByteArrayInputStream(wrong), null));
            awaitHistoryImport(activity);
            runOnMainSync(() -> check(activity.showShareConfirmation() == null,
                    "Rejected import cannot open consent dialog"));
            check(published.equals(prefs.getString(StrategyWidgetSummary.KEY, "")),
                    "Failed import does not overwrite previously consented summary");
            runOnMainSync(() -> check(findButton(activity.getWindow().getDecorView(),
                    "Masquer le résumé Stratégies du widget").performClick(), "Revoke sharing"));
            check(!prefs.contains(StrategyWidgetSummary.KEY)
                    && OrionWidget.body(context, 2).equals(StrategyWidgetSummary.EMPTY),
                    "Revocation removes stored summary and rendered content");
            runOnMainSync(() -> activity.readHistory(() -> new ByteArrayInputStream(valid), null));
            awaitHistoryImport(activity);
            runOnMainSync(() -> {
                android.app.AlertDialog obsolete = activity.showShareConfirmation();
                check(obsolete != null && obsolete.isShowing(), "Consent available after recovery");
                activity.readHistory(() -> new ByteArrayInputStream(wrong), null);
                check(obsolete.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick(),
                        "Attempt confirmation after a new import has begun");
            });
            awaitHistoryImport(activity);
            waitForIdleSync();
            check(!prefs.contains(StrategyWidgetSummary.KEY), "Obsolete dialog cannot publish a summary");
        } finally {
            android.content.SharedPreferences.Editor restore = prefs.edit();
            if (before == null) restore.remove(StrategyWidgetSummary.KEY);
            else restore.putString(StrategyWidgetSummary.KEY, before);
            restore.commit();
            runOnMainSync(() -> {
                OrionWidget.renderAll(context);
                activity.finish();
            });
        }
    }

    private static void checkStrategyWidget(Context context) {
        android.content.SharedPreferences settings = context.getSharedPreferences(OrionWidget.SETTINGS, Context.MODE_PRIVATE);
        LocalDate today = LocalDate.now(java.time.ZoneOffset.UTC);
        try {
            check(OrionWidget.body(context, 2).equals(StrategyWidgetSummary.EMPTY), "Strategy summary private by default");
            String snapshot = StrategyWidgetSummary.snapshot(today, today, true, 62, false);
            check(settings.edit().putString(StrategyWidgetSummary.KEY, snapshot).commit(), "Persist only date and status");
            View rendered = OrionWidget.views(context, 100002, 2).apply(context, new FrameLayout(context));
            TextView body = rendered.findViewById(R.id.body);
            check(body.getText().toString().contains("Aucun candidat technique")
                    && body.getText().toString().contains(today.toString()), "Strategy RemoteViews summary");
            check(settings.edit().putString(StrategyWidgetSummary.KEY, today.minusDays(8) + "|candidate").commit(), "Old summary fixture");
            check(OrionWidget.body(context, 2).contains("périmée")
                    && !OrionWidget.body(context, 2).contains("Candidat technique"), "Stale candidate suppressed");
            // Exercise the real RemoteViews at fixed instants, independent of the emulator clock.
            Instant lastValid = Instant.parse("2026-01-12T23:59:59Z");
            var publicSnapshot = java.util.Map.<String, Object>of(
                    "radar_date", lastValid.toString(), "radar_success", lastValid.toString(),
                    "radar_ok", 1, "radar_total", 2, "radar_error", "fetch");
            check(settings.edit().putString(StrategyWidgetSummary.KEY, "2026-01-05|candidate").commit(),
                    "Seed synthetic opt-in strategy");
            View dated = OrionWidget.views(context, 100002, 2, publicSnapshot, lastValid)
                    .apply(context, new FrameLayout(context));
            String datedBody = ((TextView) dated.findViewById(R.id.body)).getText().toString();
            check(datedBody.contains("Candidat technique") && datedBody.contains("2026-01-05"),
                    "Strategy uses rendering instant on last eligible UTC day");
            View expired = OrionWidget.views(context, 100002, 2, publicSnapshot, lastValid.plusSeconds(1))
                    .apply(context, new FrameLayout(context));
            String expiredBody = ((TextView) expired.findViewById(R.id.body)).getText().toString();
            check(expiredBody.contains("périmée") && !expiredBody.contains("Candidat technique"),
                    "Strategy expires at UTC midnight without a fetch");
            View radar = OrionWidget.views(context, 100003, 0, publicSnapshot, lastValid)
                    .apply(context, new FrameLayout(context));
            String radarBody = ((TextView) radar.findViewById(R.id.body)).getText().toString();
            check(radarBody.contains("1/2 sources") && radarBody.contains("Dernière actualisation en échec"),
                    "RemoteViews uses supplied public cache and retains partial failure");
            check(settings.edit().remove(StrategyWidgetSummary.KEY).commit(), "Revoke synthetic sharing");
            View revoked = OrionWidget.views(context, 100002, 2, publicSnapshot, lastValid)
                    .apply(context, new FrameLayout(context));
            check(((TextView) revoked.findViewById(R.id.body)).getText().toString().equals(StrategyWidgetSummary.EMPTY),
                    "Same public snapshot cannot restore revoked private sharing");
        } finally {
            settings.edit().remove(StrategyWidgetSummary.KEY).commit();
        }
        check(OrionWidget.body(context, 2).equals(StrategyWidgetSummary.EMPTY), "Summary removed");
    }

    private static LocalAssetRegistry localRegistryFixture() throws Exception {
        String fixture = """
                {"source":"Fixture synthétique","updated_at":"2026-12-14T12:00:00Z","assets":[
                 {"name":"Énergie fictive","ticker":"EF","market":"XPAR","cik":123},
                 {"name":"Énergie fictive","ticker":"EF","market":"XBRU","isin":"ZZ0000000000"}]}
                """;
        return LocalAssetRegistry.read(new ByteArrayInputStream(fixture.getBytes(StandardCharsets.UTF_8)));
    }
    private static void checkLocalRegistry() throws Exception {
        LocalDate report = LocalDate.now(java.time.ZoneId.of("Asia/Taipei"));
        String stamp = report.format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
        String header = "出表日期,公司代號,公司名稱,產業別,上市日期,電子郵件信箱\n";
        String companies = header + stamp + ",4567,Fixture industrie,24,20200101,private@example.invalid\n"
                + stamp + ",4568,Fixture inconnue,99,20200101,private@example.invalid\n";
        LocalAssetRegistry companyRegistry = LocalAssetRegistry.read(new ByteArrayInputStream(
                companies.getBytes(StandardCharsets.UTF_8)));
        var company = companyRegistry.index().search("XTAI:4567").entries().get(0);
        check(companyRegistry.classification(company, report).contains("Semi-conducteurs")
                && companyRegistry.classification(company, report.plusDays(46)).contains("non confirmé")
                && companyRegistry.classification(companyRegistry.index().search("4568").entries().get(0), report)
                .contains("Secteur inconnu"), "Dated declared classification and unknown fallback");
        check(!company.toString().contains("example.invalid") && !companyRegistry.description().contains("example.invalid")
                && companyRegistry.index().analysisKey(company).equals("XTAI:4567")
                && TwseDailyQuote.codeForRegistryKey("XTAI:4567").isEmpty(),
                "Company import discards contacts and creates no quote route");
        for (String invalidCompanies : new String[]{companies + stamp + ",4567,Duplicate,24,20200101,\n",
                header + stamp + ",4567,Fixture,xx,20200101,\n", header + "20991231,4567,Fixture,24,20200101,\n"}) {
            boolean refused = false;
            try { LocalAssetRegistry.read(new ByteArrayInputStream(invalidCompanies.getBytes(StandardCharsets.UTF_8))); }
            catch (java.io.IOException | IllegalArgumentException expected) { refused = true; }
            check(refused, "Malformed company snapshot rejected");
        }
        // A shared header alone is not evidence of which exchange declared the row.
        String otcCompanies = companies.replace("上市日期", "上櫃日期")
                .replace("Fixture industrie,24", "Fixture culture,32");
        LocalAssetRegistry tpex = LocalAssetRegistry.read(new ByteArrayInputStream(
                otcCompanies.getBytes(StandardCharsets.UTF_8)));
        var otcCompany = tpex.index().exactEntry("ROCO:4567");
        check(otcCompany != null && tpex.index().exactEntry("XTAI:4567") == null
                && companyRegistry.index().exactEntry("ROCO:4567") == null
                && tpex.classification(otcCompany, report).contains("Industries culturelles")
                && tpex.classification(company, report).isEmpty()
                && companyRegistry.classification(otcCompany, report).isEmpty()
                && tpex.description().contains("25036")
                && TwseDailyQuote.codeForRegistryKey("ROCO:4567").isEmpty(),
                "TPEx uses its own exact market, attribution and sector vocabulary, not TWSE quotes");
        var bothMarkets = new LocalAssetIndex(java.util.List.of(company, otcCompany));
        check(bothMarkets.search("4567").total() == 2
                && bothMarkets.exactEntry("XTAI:4567").equals(company)
                && bothMarkets.exactEntry("ROCO:4567").equals(otcCompany),
                "A numeric collision remains two distinct market-qualified identities");
        for (String ambiguous : new String[]{companies.replace("上市日期", "date"),
                companies.replace("上市日期", "上市日期,上櫃日期").replace("20200101,", "20200101,20200101,")}) {
            boolean refused = false;
            try { LocalAssetRegistry.read(new ByteArrayInputStream(ambiguous.getBytes(StandardCharsets.UTF_8))); }
            catch (java.io.IOException expected) { refused = true; }
            check(refused, "Company CSV needs exactly one market marker");
        }
        // Synthetic fixture matching official JSON field names including the listing marker and ROC report date.
        String roc = String.format(java.util.Locale.ROOT, "%03d%02d%02d",
                report.getYear() - 1911, report.getMonthValue(), report.getDayOfMonth());
        String jsonRow = "{\"出表日期\":\"" + roc
                + "\",\"公司代號\":\"4567\",\"公司名稱\":\"Fixture industrie\",\"產業別\":\"24\","
                + "\"上市日期\":\"20200101\",\"電子郵件信箱\":\"private@example.invalid\"}";
        LocalAssetRegistry jsonCompanies = LocalAssetRegistry.read(new ByteArrayInputStream(
                ("[" + jsonRow + "]").getBytes(StandardCharsets.UTF_8)));
        var jsonCompany = jsonCompanies.index().exactEntry("XTAI:4567");
        check(company.equals(jsonCompany) && !jsonCompany.toString().contains("example.invalid")
                && !jsonCompanies.description().contains("example.invalid")
                && jsonCompanies.description().contains("Open Government Data License v1.0")
                && TwseDailyQuote.codeForRegistryKey("XTAI:4567").isEmpty(),
                "Official-schema JSON and CSV agree without contacts or quote permission");
        for (String invalidJson : new String[]{"[]", "[" + jsonRow + "," + jsonRow + "]",
                "[" + jsonRow.replace("\"4567\"", "4567") + "]",
                "[" + jsonRow.replace(roc, "20991231") + "]",
                "[" + jsonRow.replace("\"24\"", "null") + "]",
                "[" + jsonRow.replace("上市日期", "上櫃日期") + "]",
                "[" + jsonRow.replace("上市日期", "date") + "]",
                "[" + jsonRow.replace("\"上市日期\"", "\"上櫃日期\":\"20200101\",\"上市日期\"") + "]",
                "[" + jsonRow + "," + jsonRow.replace("上市日期", "上櫃日期").replace("4567", "4569") + "]",
                "[" + jsonRow + "] trailing"}) {
            boolean refused = false;
            try { LocalAssetRegistry.read(new ByteArrayInputStream(invalidJson.getBytes(StandardCharsets.UTF_8))); }
            catch (java.io.IOException | org.json.JSONException | IllegalArgumentException expected) { refused = true; }
            check(refused, "Malformed JSON company snapshot rejected");
        }
        LocalAssetRegistry registry = localRegistryFixture();
        check(registry.index().search("energie").total() == 2, "Local accent-insensitive search preserves markets");
        check(registry.index().search("ZZ0000000000").total() == 1, "Local exact ISIN");
        check(registry.description().contains("Fixture synthétique"), "Declared registry provenance");
        String invalid = "{\"assets\":[{\"name\":\"Test\",\"ticker\":2,\"market\":\"X\"}]}";
        boolean rejected = false;
        try { LocalAssetRegistry.read(new ByteArrayInputStream(invalid.getBytes(StandardCharsets.UTF_8))); }
        catch (org.json.JSONException | IllegalArgumentException e) { rejected = true; }
        check(rejected, "Invalid registry rejected");
        String timestampFixture = "{\"updated_at\":\"%s\",\"assets\":[{\"name\":\"Fixture\",\"ticker\":\"0050\",\"market\":\"XTAI\"}]}";
        String[][] dates = {
                {"2026-12-18T06:56:31.341597+00:00", "2026-12-18T06:56:31.341597Z"},
                {"2026-12-18T00:15:00.123456+05:30", "2026-12-17T18:45:00.123456Z"},
                {"2026-12-17T23:45:00-03:30", "2026-12-18T03:15:00Z"},
                {"2026-12-18T06:56:31Z", "2026-12-18T06:56:31Z"}
        };
        for (String[] pair : dates) {
            String input = String.format(java.util.Locale.ROOT, timestampFixture, pair[0]);
            LocalAssetRegistry parsed = LocalAssetRegistry.read(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));
            check(parsed.updated().equals(pair[1]), "Registry timestamp offset and precision preserved: " + pair[0]);
        }
        for (String date : new String[]{"2026-12-18T06:56:31+25:00", "2026-12-18T06:56:31", "2026-02-30T06:56:31+00:00"}) {
            boolean badDate = false;
            try {
                String input = String.format(java.util.Locale.ROOT, timestampFixture, date);
                LocalAssetRegistry.read(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)));
            } catch (java.time.DateTimeException e) { badDate = true; }
            check(badDate, "Invalid registry timestamp rejected");
        }
    }
    private static void checkSearchInputPrivacy(android.widget.EditText field) {
        check(!field.isSaveEnabled(), "Private search state saving disabled");
        check(field.getImportantForAutofill() == View.IMPORTANT_FOR_AUTOFILL_NO,
                "Private search not marked important for autofill");
        int options = field.getImeOptions();
        check((options & android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0,
                "Private search requests no keyboard personalized learning");
        check((options & android.view.inputmethod.EditorInfo.IME_MASK_ACTION)
                        == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH,
                "Search keyboard action preserved");
    }

    private void checkHistoryPickerRecreation() throws Exception {
        Activity original = startActivitySync(new Intent(getTargetContext(), ResearchActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Activity current = original;
        android.content.IntentFilter filter = new android.content.IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
        filter.addCategory(Intent.CATEGORY_OPENABLE);
        filter.addDataType("application/json");
        ActivityMonitor picker = addMonitor(filter, null, true);
        try {
            checkUi(() -> {
                View root = original.getWindow().getDecorView();
                check(findButton(root, "Importer un historique OHLC").performClick(),
                        "Explicit history picker request");
                check(!findButton(root, "Importer un CSV de cours").isEnabled(),
                        "Cannot open a second history picker");
            });
            check(picker.getHits() == 1, "History picker launch intercepted");
            current = recreateActivity(original, ResearchActivity.class);
            Activity recreated = current;
            checkUi(() -> {
                ResearchActivity a = (ResearchActivity) recreated;
                View root = a.getWindow().getDecorView();
                var json = findButton(root, "Importer un historique OHLC");
                var csv = findButton(root, "Importer un CSV de cours");
                check(!json.isEnabled() && !csv.isEnabled(), "Pending history picker survives recreation");
                a.onActivityResult(2, Activity.RESULT_CANCELED, null);
                check(!json.isEnabled(), "Other picker result cannot consume the JSON request");
                a.onActivityResult(1, Activity.RESULT_OK,
                        new Intent().setData(android.net.Uri.parse("file:///synthetic.json")));
                check(json.isEnabled() && csv.isEnabled(), "Invalid URI consumes only the matching request");
                a.onActivityResult(1, Activity.RESULT_OK,
                        new Intent().setData(android.net.Uri.parse("content://invalid.synthetic/history")));
                check(json.isEnabled() && csv.isEnabled(), "Unsolicited duplicate cannot start a worker");
                check(!findButton(root, "Associer la clôture à une position").isEnabled(),
                        "No position association on an unsolicited result");
                check(a.showShareConfirmation() == null, "No widget consent on an unsolicited result");
                check(json.performClick(), "History picker usable again");
                a.onActivityResult(1, Activity.RESULT_CANCELED, null);
                check(json.isEnabled() && csv.isEnabled(), "Cancellation unlocks both pickers");
            });
            check(picker.getHits() == 2, "Second explicit history picker launch intercepted");
        } finally {
            removeMonitor(picker);
            Activity finish = current;
            runOnMainSync(finish::finish);
        }
    }

    private static void collectCsvFields(View view, java.util.List<android.widget.EditText> fields) {
        if (view instanceof android.widget.EditText edit) fields.add(edit);
        if (view instanceof android.view.ViewGroup group)
            for (int i = 0; i < group.getChildCount(); i++)
                collectCsvFields(group.getChildAt(i), fields);
    }

    private void checkCsvMetadataLifecycle() throws Exception {
        Activity original = startActivitySync(new Intent(getTargetContext(), ResearchActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Activity current = original;
        android.content.IntentFilter filter = new android.content.IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
        filter.addCategory(Intent.CATEGORY_OPENABLE);
        filter.addDataType("*/*");
        ActivityMonitor picker = addMonitor(filter, null, true);
        try {
            checkUi(() -> {
                ResearchActivity a = (ResearchActivity) original;
                View root = a.getWindow().getDecorView();
                check(findButton(root, "Importer un CSV de cours").performClick(), "Explicit CSV picker");
                a.onActivityResult(2, Activity.RESULT_OK,
                        new Intent().setData(android.net.Uri.parse("content://invalid.synthetic/csv")));
                android.app.AlertDialog dialog = a.currentCsvMetadataDialog();
                check(dialog != null && dialog.isShowing(), "CSV metadata dialog visible");
                check(!findButton(root, "Importer un historique OHLC").isEnabled()
                        && !findButton(root, "Importer un CSV de cours").isEnabled(),
                        "No second picker during metadata confirmation");
                java.util.List<android.widget.EditText> fields = new java.util.ArrayList<>();
                collectCsvFields(dialog.getWindow().getDecorView(), fields);
                check(fields.size() == 3, "Three CSV metadata fields");
                for (android.widget.EditText field : fields) {
                    check(!field.isSaveEnabled(), "CSV metadata state saving disabled");
                    check(field.getImportantForAutofill() == View.IMPORTANT_FOR_AUTOFILL_NO,
                            "CSV metadata autofill discouraged");
                    check((field.getImeOptions() & android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0,
                            "CSV metadata keyboard learning discouraged");
                    field.setText("SYNTHETIC");
                }
            });
            check(picker.getHits() == 1, "CSV picker intercepted");
            current = recreateActivity(original, ResearchActivity.class);
            Activity recreated = current;
            checkUi(() -> {
                ResearchActivity a = (ResearchActivity) recreated;
                View root = a.getWindow().getDecorView();
                check(a.currentCsvMetadataDialog() == null, "Private CSV metadata dialog not restored");
                check(findButton(root, "Importer un CSV de cours").isEnabled(),
                        "CSV picker usable after recreation");
                check(!findButton(root, "Associer la clôture à une position").isEnabled(),
                        "Unconfirmed CSV cannot be associated");
                check(a.showShareConfirmation() == null, "Unconfirmed CSV cannot be shared");
            });
        } finally {
            removeMonitor(picker);
            Activity finish = current;
            runOnMainSync(finish::finish);
        }
    }

    private void checkRegistryPickerRecreation() throws Exception {
        LocalAssetRegistry fixture = localRegistryFixture();
        Activity original = startActivitySync(new Intent(getTargetContext(), AssetSearchActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Activity current = original;
        // Intercept the external launch, then deliver a synthetic result after actual recreation.
        android.content.IntentFilter filter = new android.content.IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
        filter.addCategory(Intent.CATEGORY_OPENABLE);
        filter.addDataType("application/json");
        ActivityMonitor picker = addMonitor(filter, null, true);
        try {
            checkUi(() -> {
                AssetSearchActivity a = (AssetSearchActivity) original;
                a.installRegistry(fixture);
                var field = (android.widget.EditText) a.findViewById(R.id.asset_search_query);
                checkSearchInputPrivacy(field);
                field.setText("Private synthetic query");
                check(findButton(a.getWindow().getDecorView(), "Importer un registre local").performClick(),
                        "Explicit registry picker request");
            });
            check(picker.getHits() == 1, "Registry picker launch intercepted");
            current = recreateActivity(original, AssetSearchActivity.class);
            Activity recreated = current;
            checkUi(() -> {
                AssetSearchActivity a = (AssetSearchActivity) recreated;
                View root = a.getWindow().getDecorView();
                var field = (android.widget.EditText) a.findViewById(R.id.asset_search_query);
                checkSearchInputPrivacy(field);
                check(field.getText().length() == 0, "Private query not restored from activity state");
                check(!findButton(root, "Rechercher hors ligne").isEnabled(),
                        "Private registry not restored from activity state");
                Intent invalid = new Intent().setData(android.net.Uri.parse("file:///synthetic.json"));
                a.onActivityResult(3, Activity.RESULT_OK, invalid);
                check(containsText(root, "Fichier local non confirmé."),
                        "Outstanding picker result handled after recreation");
                a.installRegistry(fixture);
                a.onActivityResult(3, Activity.RESULT_OK, invalid);
                check(!containsText(root, "Fichier local non confirmé."),
                        "Unsolicited duplicate result ignored");
                check(findButton(root, "Importer un registre local").performClick(),
                        "Picker usable again after result");
            });
            check(picker.getHits() == 2, "Second explicit picker launch intercepted");
        } finally {
            removeMonitor(picker);
            Activity finish = current;
            runOnMainSync(finish::finish);
        }
    }

    private void checkRegistryImportRecovery() throws Exception {
        LocalAssetRegistry previous = localRegistryFixture();
        byte[] replacement = """
                {"source":"Replacement fixture","assets":[{"name":"Replacement","ticker":"NEW","market":"XPAR"}]}
                """.getBytes(StandardCharsets.UTF_8);
        var started = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var closed = new java.util.concurrent.CountDownLatch(1);
        Activity screen = startActivitySync(new Intent(getTargetContext(), AssetSearchActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            runOnMainSync(() -> {
                AssetSearchActivity activity = (AssetSearchActivity) screen;
                activity.installRegistry(previous);
                activity.readRegistry(() -> {
                    started.countDown();
                    while (true) {
                        try { release.await(); break; }
                        catch (InterruptedException ignored) { /* simulate blocked document provider */ }
                    }
                    return new ByteArrayInputStream(replacement) {
                        @Override public void close() { closed.countDown(); }
                    };
                }, 1_000);
            });
            check(started.await(5, java.util.concurrent.TimeUnit.SECONDS), "Synthetic registry provider started");
            long deadline = SystemClock.elapsedRealtime() + 5_000;
            var recovered = new java.util.concurrent.atomic.AtomicBoolean();
            do {
                runOnMainSync(() -> {
                    View root = screen.getWindow().getDecorView();
                    recovered.set(containsText(root, "Lecture du registre trop longue.")
                            && containsText(root, "Registre précédent conservé.")
                            && findButton(root, "Rechercher hors ligne").isEnabled());
                });
                if (!recovered.get()) SystemClock.sleep(50);
            } while (!recovered.get() && SystemClock.elapsedRealtime() < deadline);
            check(recovered.get(), "Timed out registry preserves prior registry and unlocks search");
            release.countDown();
            check(closed.await(5, java.util.concurrent.TimeUnit.SECONDS), "Late provider stream closed");
            // A successful explicit retry must still replace the previous registry.
            runOnMainSync(() -> ((AssetSearchActivity) screen).readRegistry(
                    () -> new ByteArrayInputStream(replacement), 5_000));
            deadline = SystemClock.elapsedRealtime() + 5_000;
            var retried = new java.util.concurrent.atomic.AtomicBoolean();
            do {
                runOnMainSync(() -> {
                    View root = screen.getWindow().getDecorView();
                    retried.set(containsText(root, "Replacement fixture")
                            && findButton(root, "Rechercher hors ligne").isEnabled());
                });
                if (!retried.get()) SystemClock.sleep(50);
            } while (!retried.get() && SystemClock.elapsedRealtime() < deadline);
            check(retried.get(), "Explicit retry installs the replacement registry");
        } finally {
            release.countDown();
            runOnMainSync(screen::finish);
        }
    }

    private void checkExportedTwseRegistry() throws Exception {
        LocalAssetRegistry registry;
        try (java.io.InputStream input = getContext().getAssets().open("twse-synthetic-registry.json")) {
            registry = LocalAssetRegistry.read(input);
        }
        check(registry.index().size() == 1401
                && registry.description().contains("11549")
                && registry.description().contains("session 2026-12-17")
                && registry.description().contains("CSV SHA-256"), "Python-exported registry size and declared provenance");
        LocalAssetIndex.Results found = registry.index().search("測試基金");
        check(found.total() == 1 && found.entries().get(0).ticker().equals("0050")
                && registry.index().analysisKey(found.entries().get(0)).equals("XTAI:0050"),
                "Non-pilot name and leading-zero ticker survive the Python export");
        check(registry.index().search("XTAI:0050").entries().equals(found.entries()),
                "Qualified key selects the same declared identity");
        LocalAssetIndex.Results many = registry.index().search("Fixture synthétique @XTAI");
        check(many.total() == 1400 && many.entries().size() == 30,
                "Full result count and bounded display for the extended registry");
        Activity screen = startActivitySync(new Intent(getTargetContext(), AssetSearchActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            runOnMainSync(() -> {
                AssetSearchActivity assetScreen = (AssetSearchActivity) screen;
                View root = screen.getWindow().getDecorView();
                assetScreen.installRegistry(registry);
                assetScreen.showLocalResults(found);
                check(containsText(root, "測試基金") && containsText(root, "0050")
                        && findButton(root, "Analyser XTAI:0050") != null
                        && findButton(root, "Consulter la clôture officielle XTAI:0050") == null
                        && findButton(root, "Préparer une position XTAI:0050 / TWD") == null,
                        "Non-pilot search exposes authorized history import, never inferred TWD or official price");
                assetScreen.showLocalResults(registry.index().search("XTAI:2330"));
                check(findButton(root, "Consulter la clôture officielle XTAI:2330") != null
                        && findButton(root, "Préparer une position XTAI:2330 / TWD") != null,
                        "Existing verified pilot route remains available");
                var query = (android.widget.EditText) root.findViewById(R.id.asset_search_query);
                query.setText("Fixture synthétique @XTAI");
                assetScreen.showLocalResults(many);
                check(containsText(root, "Page 1 / 47")
                        && findButton(root, "Page précédente du registre") == null
                        && findButton(root, "Page précédente du registre (bas de page)") == null
                        && findButton(root, "Page suivante du registre") != null
                        && findButton(root, "Page suivante du registre (bas de page)").performClick(),
                        "First page offers next-page actions at both ends");
            });
            long deadline = SystemClock.elapsedRealtime() + 8_000;
            var nextShown = new java.util.concurrent.atomic.AtomicBoolean();
            do {
                runOnMainSync(() -> {
                    View root = screen.getWindow().getDecorView();
                    nextShown.set(containsText(root, "Page 2 / 47")
                            && findButton(root, "Page précédente du registre") != null
                            && findButton(root, "Page suivante du registre") != null);
                });
                if (!nextShown.get()) SystemClock.sleep(50);
            } while (!nextShown.get() && SystemClock.elapsedRealtime() < deadline);
            check(nextShown.get(), "Next page is rendered by the private search worker");
            runOnMainSync(() -> {
                View root = screen.getWindow().getDecorView();
                String firstKey = registry.index().analysisKey(many.entries().get(0));
                var secondPage = registry.index().search("Fixture synthétique @XTAI", 1);
                String secondKey = registry.index().analysisKey(secondPage.entries().get(0));
                check(!firstKey.isEmpty() && !secondKey.isEmpty()
                        && findButton(root, "Analyser " + firstKey) == null
                        && findButton(root, "Analyser " + secondKey) != null,
                        "Page two replaces old analysis routes with its own results");
                check(findButton(root, "Page suivante du registre (bas de page)") != null
                        && findButton(root, "Page précédente du registre (bas de page)").performClick(),
                        "Bottom navigation returns to the previous page");
            });
            long previousDeadline = SystemClock.elapsedRealtime() + 8_000;
            var previousShown = new java.util.concurrent.atomic.AtomicBoolean();
            do {
                runOnMainSync(() -> {
                    View root = screen.getWindow().getDecorView();
                    previousShown.set(containsText(root, "Page 1 / 47")
                            && findButton(root, "Page précédente du registre (bas de page)") == null
                            && findButton(root, "Analyser " + registry.index().analysisKey(many.entries().get(0))) != null);
                });
                if (!previousShown.get()) SystemClock.sleep(50);
            } while (!previousShown.get() && SystemClock.elapsedRealtime() < previousDeadline);
            check(previousShown.get(), "Previous page restores its original analysis routes");
            runOnMainSync(() -> {
                View root = screen.getWindow().getDecorView();
                String firstKey = registry.index().analysisKey(many.entries().get(0));
                var query = (android.widget.EditText) root.findViewById(R.id.asset_search_query);
                query.setText("nouvelle recherche");
                check(findButton(root, "Page suivante du registre") == null
                        && findButton(root, "Page suivante du registre (bas de page)") == null
                        && findButton(root, "Analyser " + firstKey) == null,
                        "Editing the query invalidates both navigation controls and old analysis routes");
                findButton(root, "Oublier le registre local").performClick();
                check(!findButton(root, "Rechercher hors ligne").isEnabled()
                        && !containsText(root, "CSV SHA-256"), "Explicit forgetting removes the imported registry");
            });
        } finally { runOnMainSync(screen::finish); }
    }

    private static void checkAssetSearch() throws Exception {
        JSONObject search = new JSONObject("""
                {"search":[{"id":"Q1","label":"A place"},{"id":"Q2","label":"Test issuer"},
                           {"id":"Q2","label":"Duplicate"},{"id":"Q3/invalid","label":"Invalid"}]}
                """);
        JSONObject entities = new JSONObject("""
                {"Q2":{"claims":{"P414":[{"mainsnak":{"datavalue":{"value":{"id":"Q30"}}},
                 "qualifiers":{"P249":[{"datavalue":{"value":"TEST"}}]}},
                 {"rank":"deprecated","mainsnak":{"datavalue":{"value":{"id":"Q99"}}}}],
                 "P946":[{"mainsnak":{"datavalue":{"value":"ZZ0000000000"}}}]}}}
                """);
        List<WikidataAssets.Match> matches = WikidataAssets.matches(WikidataAssets.identities(search), entities);
        check(matches.size() == 2, "Wikidata IDs validated and deduplicated");
        WikidataAssets.Match first = matches.get(0);
        check(first.identity().id().equals("Q2") && first.tickers().contains("TEST")
                && first.isins().contains("ZZ0000000000") && first.exchanges().contains("Q30")
                && !first.exchanges().contains("Q99"), "Listing metadata extracted and prioritized");
    }
    private static void checkPositions(Context context) throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 1);
        PositionBook.Asset asset = new PositionBook.Asset("TEST:RUNTIME", "EUR");
        PositionBook.Quote quote = new PositionBook.Quote(new BigDecimal("89.25"), date,
                "Test fixture", hexFixture('a'), TwseDailyQuote.ComparisonHint.UNKNOWN, true);
        PositionBook.Position position = new PositionBook.Position(asset, new BigDecimal("3"),
                new BigDecimal("100"), new BigDecimal("90"), new BigDecimal("120"), quote);
        PositionBook book = new PositionBook(context);
        try {
            check(book.save(position), "Save local position");
            PositionBook.Position stored = book.get(asset.key());
            check(stored.equals(position), "Position persists with provenance");
            check(book.widgetSummary(atNoonUtc(date)).contains("1 stop"), "Portfolio summary counts recent stop");
            check(book.widgetSummary(atNoonUtc(date.plusDays(8))).contains("1 sans clôture récente"), "Portfolio summary excludes stale close");
            android.content.SharedPreferences settings = context.getSharedPreferences(OrionWidget.SETTINGS, Context.MODE_PRIVATE);
            check(!settings.getBoolean(OrionWidget.PORTFOLIO_VISIBLE, false), "Portfolio widget private by default");
            check(!OrionWidget.body(context, 1).contains("positions locales ·"), "No summary by default");
            try {
                settings.edit().putBoolean(OrionWidget.PORTFOLIO_VISIBLE, true).commit();
                String visible = OrionWidget.body(context, 1);
                check(visible.contains("positions locales ·") && !visible.contains("TEST:RUNTIME")
                        && !visible.contains("89.25"), "Opt-in widget summary without identifiers or prices");
            } finally {
                settings.edit().remove(OrionWidget.PORTFOLIO_VISIBLE).commit();
            }
            check(stored.unrealized(atNoonUtc(date)).compareTo(new BigDecimal("-32.25")) == 0, "P/L at imported close");
            check(stored.status(atNoonUtc(date)).contains("sous le stop"), "Stop observation from recent close");
            check(stored.status(atNoonUtc(date.plusDays(8))).contains("hors fenêtre"), "No current observation from stale close");
            check(stored.unrealized(atNoonUtc(date.plusDays(8))).compareTo(new BigDecimal("-32.25")) == 0,
                    "Old valid close retains historical P/L");
            check(stored.unrealized(atNoonUtc(date.minusDays(1))) == null
                    && stored.status(atNoonUtc(date.minusDays(1))).contains("future ou invalide")
                    && book.widgetSummary(atNoonUtc(date.minusDays(1))).contains("0 stop"),
                    "Clock rollback blocks P/L and threshold without deleting the stored close");
            check(stored.unrealized(atNoonUtc(date)).compareTo(new BigDecimal("-32.25")) == 0,
                    "Correct clock restores historical comparison");
            PositionBook.Quote legacy = new PositionBook.Quote(quote.close(), quote.date(), quote.source(), quote.sha256());
            check(book.save(new PositionBook.Position(asset, position.quantity(), position.entry(),
                    position.stop(), position.target(), legacy)), "Store legacy-format position");
            PositionBook.Position restored = book.get(asset.key());
            check(restored.quote().equals(legacy) && restored.unrealized(atNoonUtc(date)) == null
                    && restored.status(atNoonUtc(date)).contains("Base de prix non confirmée")
                    && book.widgetSummary(atNoonUtc(date)).contains("0 stop"),
                    "Legacy mark keeps date, amount and provenance without P/L or threshold");
            check(PositionBook.decodeBackup(book.exportPositions(), atNoonUtc(date))
                    .equals(java.util.Collections.singletonList(restored)), "Backup preserves legacy mark without relabeling");
        } finally {
            check(book.remove(asset.key()), "Delete local position");
        }
    }
    private static void checkKnownPositionCurrency(Context context) throws Exception {
        LocalDate day = LocalDate.of(2026, 12, 1);
        Instant now = atNoonUtc(day);
        PositionBook.Asset wrong = new PositionBook.Asset("XTAI:2330", "USD");
        PositionBook.Asset correct = new PositionBook.Asset("XTAI:2330", "TWD");
        PositionBook.Asset adr = new PositionBook.Asset("NYSE:TSM", "USD");
        PositionBook.Quote mark = new PositionBook.Quote(new BigDecimal("89"), day,
                "Synthetic legacy import", hexFixture('a'), TwseDailyQuote.ComparisonHint.UNKNOWN, true);
        PositionBook.Position legacy = new PositionBook.Position(wrong, BigDecimal.ONE,
                new BigDecimal("100"), new BigDecimal("90"), new BigDecimal("120"), mark);
        PositionBook.Position valid = new PositionBook.Position(correct, legacy.quantity(),
                legacy.entry(), legacy.stop(), legacy.target(), mark);
        PositionBook.Position separate = new PositionBook.Position(adr, legacy.quantity(),
                legacy.entry(), legacy.stop(), legacy.target(), mark);
        PositionBook book = new PositionBook(context);
        try {
            check(book.save(legacy), "Seed legacy incompatible currency without relabeling");
            PositionBook.Position stored = book.get(wrong.key());
            check(stored.equals(legacy) && stored.unrealized(now) == null
                    && stored.status(now).contains("Devise incompatible")
                    && book.widgetSummary(now).contains("0 stop")
                    && book.widgetSummary(now).contains("1 sans clôture récente"),
                    "Legacy currency mismatch cannot produce P/L or a widget stop");
            check(PositionBook.decodeBackup(book.exportPositions(), now)
                    .equals(java.util.Collections.singletonList(legacy)),
                    "Backup retains legacy position unchanged");
            check(valid.unrealized(now).compareTo(new BigDecimal("-11")) == 0
                    && valid.status(now).contains("sous le stop")
                    && separate.unrealized(now).compareTo(new BigDecimal("-11")) == 0,
                    "Compatible TWD and separate ADR keep local observations");
        } finally {
            check(book.remove(wrong.key()), "Remove synthetic legacy position");
        }
    }

    private static void checkCorruptPositionRecords(Context context) throws Exception {
        LocalDate day = LocalDate.of(2026, 12, 14);
        PositionBook.Asset asset = new PositionBook.Asset("TEST:INTEGRITY", "EUR");
        PositionBook.Quote quote = new PositionBook.Quote(new BigDecimal("89"), day,
                "Synthetic integrity fixture", hexFixture('a'), TwseDailyQuote.ComparisonHint.UNKNOWN, true);
        PositionBook.Position value = new PositionBook.Position(asset, BigDecimal.ONE,
                new BigDecimal("100"), new BigDecimal("90"), new BigDecimal("120"), quote);
        PositionBook book = new PositionBook(context);
        var prefs = context.getSharedPreferences("private_positions", Context.MODE_PRIVATE);
        String alias = "TEST:ALIAS EUR", wrongType = "TEST:WRONGTYPE EUR", badDate = "TEST:BADDATE EUR";
        try {
            check(book.save(value), "Save valid isolated position");
            String valid = prefs.getString(asset.key(), null);
            JSONObject invalidDate = new JSONObject(valid);
            invalidDate.put("symbol", "TEST:BADDATE");
            invalidDate.getJSONObject("quote").put("date", "2026-02-30");
            check(prefs.edit().putString(alias, valid).putInt(wrongType, 7)
                    .putString(badDate, invalidDate.toString()).commit(), "Seed corrupt private records");
            for (String key : new String[]{alias, wrongType, badDate}) {
                try {
                    book.get(key);
                    throw new AssertionError("Corrupt position record accepted");
                } catch (org.json.JSONException expected) {
                    // A corrupt record is unavailable, not a financial observation.
                }
            }
            check(value.equals(book.get(asset.key())), "Valid position remains available");
            String summary = book.widgetSummary(atNoonUtc(day));
            check(summary.contains("4 positions locales") && summary.contains("1 stop / 0 objectif / 0 entre seuils")
                    && summary.contains("3 sans clôture récente"), "Widget isolates corrupt records without duplicating stops");
            try {
                book.exportPositions();
                throw new AssertionError("Corrupt record silently exported");
            } catch (org.json.JSONException expected) {
                // Refuse an incomplete or misidentified backup.
            }
            check(valid.equals(prefs.getString(asset.key(), null)) && valid.equals(prefs.getString(alias, null))
                    && prefs.getInt(wrongType, 0) == 7
                    && invalidDate.toString().equals(prefs.getString(badDate, null)), "No record silently rewritten");
        } finally {
            check(prefs.edit().remove(asset.key()).remove(alias).remove(wrongType).remove(badDate).commit(),
                    "Remove synthetic corrupt records");
        }
    }

    private void checkTwsePositionAssociation(Context context) throws Exception {
        LocalDate day = TwseDailyQuote.marketDate(java.time.Instant.now());
        PositionBook.Asset asset = new PositionBook.Asset("XTAI:2330", "TWD");
        PositionBook book = new PositionBook(context);
        String hash = hexFixture('b');
        BigDecimal close = new BigDecimal("9.512345");
        TwseDailyQuote q = new TwseDailyQuote("2330", day, new BigDecimal("10"),
                new BigDecimal("11"), new BigDecimal("9"), close, TwseDailyQuote.ComparisonHint.UNFLAGGED_NUMERIC);
        PositionBook.Position old = new PositionBook.Position(asset, new BigDecimal("2"),
                new BigDecimal("12"), new BigDecimal("10"), new BigDecimal("15"), null);
        check(book.get(asset.key()) == null, "TWSE fixture requires empty test position");
        Activity screen = null;
        var settings = context.getSharedPreferences(OrionWidget.SETTINGS, Context.MODE_PRIVATE);
        boolean previousConsent = settings.getBoolean(OrionWidget.PORTFOLIO_VISIBLE, false);
        try {
            settings.edit().putBoolean(OrionWidget.PORTFOLIO_VISIBLE, true).commit();
            check(book.save(old), "Seed TWSE fixture");
            screen = startActivitySync(PositionsActivity.forTwse(context, q, hash).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            check(book.get(asset.key()).equals(old), "Opening quote does not persist automatically");
            final Activity a = screen;
            checkUi(() -> {
                View content = a.getWindow().getDecorView();
                check(containsText(content, "clôture non ajustée"), "Unadjusted basis visible");
                android.widget.Button save = findButton(content, "Enregistrer la position");
                check(save != null && save.performClick(), "Explicit TWSE association save");
                check(containsText(content, "Base de prix à confirmer pour cette séance TWSE.")
                        && containsText(content, "P/L non affiché.")
                        && containsText(content, "Clôture 9.512345")
                        && containsText(content, hash)
                        && !containsText(content, "sous le stop"), "Screen keeps the unconfirmed raw close, not the result");
                check(findButton(content, "Confirmer la base des seuils TWSE") != null,
                        "Fresh numeric TWSE session offers explicit confirmation");
                check(OrionWidget.body(context, 1).contains("0 stop / 0 objectif / 0 entre seuils"),
                        "Widget does not count the unconfirmed position");
            });
            PositionBook.Position stored = book.get(asset.key());
            check(stored.quote().close().equals(close) && stored.quote().sha256().equals(hash)
                    && stored.quote().source().equals(TwseDailyQuote.POSITION_SOURCE), "Exact TWSE quote provenance stored");
            check(stored.quantity().equals(old.quantity()) && stored.stop().equals(old.stop()), "Existing position preserved");
            check(stored.twseBasisSession() == null && stored.unrealized(atNoonUtc(stored.quote().date())) == null,
                    "Association alone does not confirm the close");
            var privatePrefs = context.getSharedPreferences("private_positions", Context.MODE_PRIVATE);
            var beforePositionClock = privatePrefs.getAll();
            checkUi(() -> {
                PositionsActivity positions = (PositionsActivity) a;
                View content = a.getWindow().getDecorView();
                positions.refreshPositionClock(atNoonUtc(day.plusDays(5)));
                check(containsText(content, "hors fenêtre de 4 jours")
                                && findButton(content, "Confirmer la base des seuils TWSE") == null,
                        "Open positions screen hides confirmation once the session expires");
                positions.refreshPositionClock(atNoonUtc(day));
                check(findButton(content, "Confirmer la base des seuils TWSE") != null,
                        "Corrected date restores the explicit confirmation option");
                positions.refreshPositionClock(Instant.now());
            });
            check(beforePositionClock.equals(privatePrefs.getAll()), "Clock-only refresh does not write positions");
            checkUi(() -> {
                var dialog = ((PositionsActivity) a).showTwseBasisConfirmation(stored);
                check(dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).performClick(), "Cancel basis confirmation");
            });
            waitForIdleSync();
            checkUi(() -> {
                View content = a.getWindow().getDecorView();
                check(!containsText(content, "sous le stop"), "Cancellation does not make the close comparable");
                var dialog = ((PositionsActivity) a).showTwseBasisConfirmation(stored);
                check(dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick(), "Confirm this session");
            });
            // AlertDialog dispatches its button listener through the main looper.
            waitForIdleSync();
            checkUi(() -> {
                View content = a.getWindow().getDecorView();
                check(containsText(content, "sous le stop") && containsText(content, "P/L à cette clôture")
                        && containsText(content, "Aucune surveillance automatique activée"),
                        "Confirmed numeric session displays P/L and a manual stop observation");
                check(OrionWidget.body(context, 1).contains("1 stop"), "Consenting widget counts the confirmed observation");
            });
            var confirmedBeforeClock = privatePrefs.getAll();
            checkUi(() -> {
                PositionsActivity positions = (PositionsActivity) a;
                View content = a.getWindow().getDecorView();
                positions.refreshPositionClock(atNoonUtc(day.plusDays(5)));
                check(containsText(content, "hors fenêtre de 4 jours") && !containsText(content, "sous le stop")
                                && containsText(content, "P/L à cette clôture"),
                        "Stale saved close retains historical P/L but not a current threshold observation");
                positions.refreshPositionClock(atNoonUtc(day.minusDays(1)));
                check(containsText(content, "Date de clôture future ou invalide")
                                && containsText(content, "P/L non affiché.") && !containsText(content, "sous le stop"),
                        "Clock rollback suppresses P/L and threshold observation on the open screen");
                positions.refreshPositionClock(Instant.now());
                check(containsText(content, "sous le stop") && containsText(content, "P/L à cette clôture"),
                        "Corrected date restores the confirmed historical observation");
            });
            check(confirmedBeforeClock.equals(privatePrefs.getAll()), "Clock-only refresh preserves confirmed position");
            check(book.get(asset.key()).status(atNoonUtc(day.plusDays(5))).contains("hors fenêtre de 4 jours"), "TWSE freshness expires");
            check(book.widgetSummary(atNoonUtc(day.plusDays(5))).contains("1 sans clôture récente"), "Widget suppresses stale TWSE observation");
            // A background primary correction can arrive while the screen stays open.
            // Neither a clock tick nor navigating away may be required to withdraw a stop.
            var copies = TwseQuoteActivity.cachePrefs(context);
            var corrected = new TwseDailyQuote("2330", day, new BigDecimal("10"),
                    new BigDecimal("11"), new BigDecimal("9"), new BigDecimal("9.75"),
                    TwseDailyQuote.ComparisonHint.UNFLAGGED_NUMERIC);
            String evidence = new TwseQuoteCache.Entry(corrected, hexFixture('c')).encode();
            for (String copyKey : new String[]{"2330", TwseQuoteCache.POSITION_REVIEW_COPY}) {
                String previous = copies.getString(copyKey, null);
                try {
                    checkUi(() -> {
                        View root = a.getWindow().getDecorView();
                        check(containsShownText(root, "SORTIE À EXAMINER"),
                                "Positive control: visible manually confirmed stop before primary correction");
                    });
                    check(copies.edit().putString(copyKey, evidence).commit(),
                            "Write synthetic conflicting primary copy while activity remains resumed");
                    waitForIdleSync();
                    checkUi(() -> {
                        View root = a.getWindow().getDecorView();
                        check(containsShownText(root, "À VÉRIFIER")
                                        && containsShownText(root, "Aucun constat de seuil")
                                        && !containsShownText(root, "SORTIE À EXAMINER")
                                        && !containsText(root, "sous le stop"),
                                "Open position card immediately withdraws stale stop on " + copyKey);
                    });
                    check(book.widgetSummary(Instant.now()).contains("0 stop")
                                    && confirmedBeforeClock.equals(privatePrefs.getAll()),
                            "Screen and widget agree; conflicting copy never changes the position");
                } finally {
                    var restore = copies.edit();
                    if (previous == null) restore.remove(copyKey); else restore.putString(copyKey, previous);
                    check(restore.commit(), "Restore synthetic cache fixture");
                    waitForIdleSync();
                }
            }
        } finally {
            if (screen != null) { final Activity a = screen; runOnMainSync(a::finish); }
            settings.edit().putBoolean(OrionWidget.PORTFOLIO_VISIBLE, previousConsent).commit();
            check(book.remove(asset.key()), "Remove synthetic TWSE fixture");
        }
    }
    private static String foregroundPackage(android.app.UiAutomation ui) {
        android.view.accessibility.AccessibilityNodeInfo root = ui.getRootInActiveWindow();
        if (root == null) return "";
        try {
            CharSequence pkg = root.getPackageName();
            return pkg == null ? "" : pkg.toString();
        } finally {
            root.recycle();
        }
    }

    private static String foregroundRootClass(android.app.UiAutomation ui) {
        android.view.accessibility.AccessibilityNodeInfo root = ui.getRootInActiveWindow();
        if (root == null) return "<none>";
        try {
            CharSequence name = root.getClassName();
            return PickerCancellation.diagnosticIdentifier(name == null ? null : name.toString());
        } finally {
            root.recycle();
        }
    }

    private static void waitForForeground(android.app.UiAutomation ui,
            java.util.function.Predicate<String> expected, String description) {
        long deadline = SystemClock.elapsedRealtime() + 8_000;
        PickerCancellation.ForegroundTrace trace = new PickerCancellation.ForegroundTrace();
        String observed;
        do {
            observed = foregroundPackage(ui);
            if (expected.test(observed)) return;
            trace.record(observed);
            SystemClock.sleep(100);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError(description + ": foreground package "
                + PickerCancellation.diagnosticIdentifier(observed)
                + "; root class " + foregroundRootClass(ui)
                + "; package transitions " + trace.describe());
    }

    private static boolean documentPicker(String pkg) {
        return pkg.equals("com.android.documentsui") || pkg.equals("com.google.android.documentsui");
    }

    private static boolean clickPickerRow(
            android.view.accessibility.AccessibilityNodeInfo node,
            java.util.function.Predicate<android.view.accessibility.AccessibilityNodeInfo> wanted) {
        if (node == null) return false;
        try {
            if (node.isVisibleToUser() && wanted.test(node)) {
                if (node.isClickable() && node.isEnabled()
                        && node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))
                    return true;
                var parent = node.getParent();
                while (parent != null) {
                    var current = parent;
                    parent = null;
                    try {
                        if (!documentPicker(nodeText(current.getPackageName()))) break;
                        if (current.isClickable() && current.isEnabled())
                            return current.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK);
                        parent = current.getParent();
                    } finally { current.recycle(); }
                }
            }
            for (int i = 0; i < node.getChildCount(); i++)
                if (clickPickerRow(node.getChild(i), wanted)) return true;
            return false;
        } finally { node.recycle(); }
    }

    private static void recordPickerLabels(android.view.accessibility.AccessibilityNodeInfo node,
            java.util.Set<String> labels, int depth) {
        if (node == null) return;
        try {
            if (labels.size() >= 16 || depth > 12 || !documentPicker(nodeText(node.getPackageName()))) return;
            String label = nodeText(node.getText());
            if (node.isVisibleToUser() && !label.isEmpty())
                labels.add(label.substring(0, Math.min(80, label.length())));
            for (int i = 0; i < node.getChildCount() && labels.size() < 16; i++)
                recordPickerLabels(node.getChild(i), labels, depth + 1);
        } finally { node.recycle(); }
    }

    private static java.util.function.Predicate<android.view.accessibility.AccessibilityNodeInfo>
            pickerMatch(String label) {
        return n -> documentPicker(nodeText(n.getPackageName()))
                && (label.equals(nodeText(n.getText())) || label.equals(nodeText(n.getContentDescription())));
    }

    private static android.graphics.Rect awaitPickerLabel(android.app.UiAutomation ui, String label) {
        try {
            return awaitLauncherNode(ui, pickerMatch(label), "DocumentsUI control not visible: " + label);
        } catch (AssertionError missing) {
            // Bounded labels from DocumentsUI on the fresh, synthetic CI emulator only.
            var labels = new java.util.LinkedHashSet<String>();
            recordPickerLabels(ui.getRootInActiveWindow(), labels, 0);
            throw new AssertionError(missing.getMessage() + "; visible labels=" + labels, missing);
        }
    }

    private static android.graphics.Rect settledPickerRoot(android.app.UiAutomation ui, String label) {
        long deadline = SystemClock.elapsedRealtime() + 10_000;
        long stableSince = 0;
        android.graphics.Rect previous = null;
        do {
            android.graphics.Rect current = visibleBounds(launcherRoot(ui), pickerMatch(label));
            long now = SystemClock.elapsedRealtime();
            if (current != null && !current.isEmpty() && current.equals(previous)) {
                if (now - stableSince >= 400 && documentPicker(foregroundPackage(ui))) return current;
            } else {
                previous = current;
                stableSince = now;
            }
            SystemClock.sleep(100);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError("DocumentsUI root did not settle: " + label + "; foreground=" + foregroundPackage(ui));
    }

    private static void clickPickerLabel(android.app.UiAutomation ui, String label) {
        clickPickerLabel(ui, label, false);
    }

    private static void clickPickerLabel(android.app.UiAutomation ui, String label, boolean touchOnly) {
        // A drawer row can be reported visible while DocumentsUI is still sliding.
        // Match the exact root in the active picker until its on-screen bounds
        // settle. Never advance on a timeout or tap the document twice.
        android.graphics.Rect bounds = PickerFixtureProvider.TITLE.equals(label)
                ? settledPickerRoot(ui, label) : awaitPickerLabel(ui, label);
        if (!touchOnly && clickPickerRow(ui.getRootInActiveWindow(), pickerMatch(label))) return;
        check(documentPicker(foregroundPackage(ui)), "DocumentsUI foreground before tapping " + label);
        // Actual tap on the visible text row, including when its text node is not clickable.
        long now = SystemClock.uptimeMillis();
        var down = android.view.MotionEvent.obtain(now, now, android.view.MotionEvent.ACTION_DOWN,
                bounds.exactCenterX(), bounds.exactCenterY(), 0);
        var up = android.view.MotionEvent.obtain(now, now + 30, android.view.MotionEvent.ACTION_UP,
                bounds.exactCenterX(), bounds.exactCenterY(), 0);
        down.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
        try {
            check(ui.injectInputEvent(down, true) && ui.injectInputEvent(up, true),
                    "Tap the visible DocumentsUI control: " + label);
        } finally {
            down.recycle();
            up.recycle();
        }
    }

    private void selectSyntheticHistoryInSystemPicker(ResearchActivity screen) {
        android.app.UiAutomation ui = getUiAutomation();
        String packageName = screen.getPackageName();
        waitForForeground(ui, packageName::equals, "ORION visible before selecting the synthetic JSON");
        checkUi(() -> {
            var button = findButton(screen.getWindow().getDecorView(), "Importer un historique OHLC");
            check(button != null && button.isEnabled() && button.performClick(), "Open the real JSON picker");
        });
        waitForForeground(ui, RuntimeSmoke::documentPicker, "DocumentsUI for a real document selection");
        PickerRootNavigation.select(
                () -> clickPickerLabel(ui, "Show roots"),
                () -> clickPickerLabel(ui, PickerFixtureProvider.TITLE),
                () -> clickPickerLabel(ui, PickerFixtureProvider.TITLE, true),
                () -> awaitPickerLabel(ui, PickerFixtureProvider.FILE),
                () -> documentPicker(foregroundPackage(ui)),
                first -> {
                    Bundle diagnostic = new Bundle();
                    diagnostic.putString("ORION_PICKER_ROOT_RECOVERY", first.getMessage());
                    sendStatus(0, diagnostic);
                },
                () -> clickPickerLabel(ui, PickerFixtureProvider.FILE));
        try {
            waitForForeground(ui, packageName::equals, "Picker gives ORION the selected document");
        } catch (AssertionError notReturned) {
            var labels = new java.util.LinkedHashSet<String>();
            recordPickerLabels(ui.getRootInActiveWindow(), labels, 0);
            throw new AssertionError(notReturned.getMessage() + "; visible labels=" + labels, notReturned);
        }
        waitForIdleSync();
    }

    private void checkSystemPickerCancellation(ResearchActivity activity,
            android.content.SharedPreferences prefs) {
        android.app.UiAutomation ui = getUiAutomation();
        String ownPackage = activity.getPackageName();
        String shared = prefs.getString(StrategyWidgetSummary.KEY, null);
        for (String label : new String[]{"Importer un historique OHLC", "Importer un CSV de cours"}) {
            waitForForeground(ui, ownPackage::equals, "ORION visible before opening " + label);
            checkUi(() -> {
                View content = activity.getWindow().getDecorView();
                android.widget.Button open = findButton(content, label);
                check(open != null && open.isEnabled() && open.performClick(), "Open the real picker: " + label);
            });
            waitForForeground(ui, RuntimeSmoke::documentPicker, "System DocumentsUI visible for " + label);
            PickerCancellation.cancel(
                    () -> {
                        check(documentPicker(foregroundPackage(ui)), "DocumentsUI foreground before Back");
                        check(ui.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK),
                                "Cancel the system picker with Back");
                    },
                    () -> waitForForeground(ui, ownPackage::equals, "Return to ORION without a file selection"),
                    () -> documentPicker(foregroundPackage(ui)),
                    () -> ownPackage.equals(foregroundPackage(ui)),
                    first -> {
                        Bundle diagnostic = new Bundle();
                        diagnostic.putString("ORION_PICKER_CANCEL_RECOVERY", label + ": " + first.getMessage());
                        sendStatus(0, diagnostic);
                    });
            waitForIdleSync();
            checkUi(() -> {
                View content = activity.getWindow().getDecorView();
                check(!activity.isFinishing() && !activity.isDestroyed()
                        && containsText(content, "Synthetic raw CSV")
                        && findButton(content, "Associer la clôture à une position").isEnabled()
                        && !findButton(content, "Afficher le résumé de cette analyse dans le widget").isEnabled(),
                        "Picker cancellation preserves the imported raw result and its eligibility");
            });
            check(java.util.Objects.equals(shared, prefs.getString(StrategyWidgetSummary.KEY, null)),
                    "Picker cancellation cannot change strategy widget consent or data");
        }
        android.util.Log.i("ORION_TEST", "ORION_SYSTEM_PICKER_CANCEL_OK api=" + android.os.Build.VERSION.SDK_INT);
    }

    private static android.graphics.Rect visibleBounds(android.view.accessibility.AccessibilityNodeInfo node,
            java.util.function.Predicate<android.view.accessibility.AccessibilityNodeInfo> wanted) {
        if (node == null) return null;
        try {
            if (node.isVisibleToUser() && wanted.test(node)) {
                android.graphics.Rect bounds = new android.graphics.Rect();
                node.getBoundsInScreen(bounds);
                if (!bounds.isEmpty()) return bounds;
            }
            for (int i = 0; i < node.getChildCount(); i++) {
                android.graphics.Rect hit = visibleBounds(node.getChild(i), wanted);
                if (hit != null) return hit;
            }
            return null;
        } finally { node.recycle(); }
    }

    private static android.view.accessibility.AccessibilityNodeInfo launcherRoot(android.app.UiAutomation ui) {
        if (android.os.Build.VERSION.SDK_INT == 26) {
            // On Oreo setServiceInfo also clears the client node cache. Each
            // assertion samples the current window rather than a pre-pin node.
            ui.setServiceInfo(ui.getServiceInfo());
        }
        return ui.getRootInActiveWindow();
    }

    private static boolean systemBindWindow(String pkg) {
        return pkg.equals("com.android.settings") || pkg.equals("com.google.android.settings")
                || pkg.equals("com.android.permissioncontroller")
                || pkg.equals("com.google.android.permissioncontroller");
    }

    private static android.graphics.Rect awaitLauncherNode(android.app.UiAutomation ui,
            java.util.function.Predicate<android.view.accessibility.AccessibilityNodeInfo> wanted, String failure) {
        long deadline = SystemClock.elapsedRealtime() + 10_000;
        do {
            android.graphics.Rect match = visibleBounds(launcherRoot(ui), wanted);
            if (match != null) return match;
            SystemClock.sleep(120);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError(failure + "; foreground=" + foregroundPackage(ui));
    }

    private static boolean clickVisible(android.app.UiAutomation ui,
            android.view.accessibility.AccessibilityNodeInfo node,
            java.util.function.Predicate<android.view.accessibility.AccessibilityNodeInfo> wanted) {
        if (node == null) return false;
        try {
            if (node.isVisibleToUser() && node.isEnabled() && node.isClickable() && wanted.test(node)) {
                if (android.os.Build.VERSION.SDK_INT == 26) {
                    // Looking up the button has populated Oreo's node cache again.
                    // Clear it immediately BEFORE the selected node is clicked;
                    // cache-critical events can still reach it during widget binding.
                    // The already identified live node receives the normal click.
                    ui.setServiceInfo(ui.getServiceInfo());
                }
                check(node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK),
                        "The visible launcher control rejected its accessibility click");
                return true;
            }
            for (int i = 0; i < node.getChildCount(); i++)
                if (clickVisible(ui, node.getChild(i), wanted)) return true;
            return false;
        } finally { node.recycle(); }
    }

    private static void clickLauncherNode(android.app.UiAutomation ui,
            java.util.function.Predicate<android.view.accessibility.AccessibilityNodeInfo> wanted, String failure) {
        long deadline = SystemClock.elapsedRealtime() + 10_000;
        do {
            // Search and dispatch in one traversal; never repeat a rejected click.
            if (clickVisible(ui, launcherRoot(ui), wanted)) return;
            SystemClock.sleep(120);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError(failure);
    }

    private static String nodeText(CharSequence text) { return text == null ? "" : text.toString(); }

    private void checkLauncherWidgetPin() {
        Context context = getTargetContext();
        AppWidgetManager manager = context.getSystemService(AppWidgetManager.class);
        ComponentName provider = new ComponentName(context, OrionWidget.class);
        check(manager != null && manager.isRequestPinAppWidgetSupported(),
                "The stock CI launcher must support launcher-side pin confirmation");
        check(manager.getAppWidgetIds(provider).length == 0, "Start with a clean launcher without ORION widgets");
        android.app.UiAutomation ui = getUiAutomation();
        var info = ui.getServiceInfo();
        int oldEvents = info.eventTypes;
        if (android.os.Build.VERSION.SDK_INT == 26) {
            // API 26 can refresh a cached launcher node on the main thread
            // while AppWidgetService is still binding (run 49620954249).
            // Leave window transitions enabled; poll fresh nodes for proof.
            info.eventTypes = android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                    | android.view.accessibility.AccessibilityEvent.TYPE_WINDOWS_CHANGED;
        }
        ui.setServiceInfo(info);
        var foreground = new java.util.concurrent.atomic.AtomicReference<>("");
        ui.setOnAccessibilityEventListener(event -> {
            if (event.getEventType() == android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
                foreground.set(nodeText(event.getPackageName()));
        });
        Activity screen = null;
        try {
            launcherStage("open");
            screen = startActivitySync(new Intent(context, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
            Activity pinScreen = screen;
            waitForForeground(ui, context.getPackageName()::equals, "ORION visible before asking to pin");
            checkUi(() -> {
                View content = pinScreen.getWindow().getDecorView();
                View settings = DashboardCheck.action(content, HomeDashboard.SETTINGS);
                check(settings != null && settings.performClick(), "Open the widget controls from the dashboard");
                android.widget.Button pin = findButton(content, MainActivity.PIN_WIDGET_LABEL);
                check(pin != null && pin.isShown() && pin.performClick(), "Request pin from the real ORION button");
            });
            launcherStage("await_confirmation");
            clickLauncherNode(ui, n -> {
                String text = nodeText(n.getText()).trim().toLowerCase(java.util.Locale.ROOT);
                return !context.getPackageName().equals(nodeText(n.getPackageName()))
                        && (text.equals("add") || text.equals("add automatically")
                        || text.equals("add widget") || text.equals("add to home screen"));
            }, "Stock launcher displayed its own add-widget confirmation");
            launcherStage("accepted");
            long deadline = SystemClock.elapsedRealtime() + 10_000;
            boolean requestedBinding = false;
            while (manager.getAppWidgetIds(provider).length == 0 && SystemClock.elapsedRealtime() < deadline) {
                // Don't read the launcher's changing node tree with an unbound
                // widget. Inspect it only after an OS dialog takes foreground.
                if (!requestedBinding && systemBindWindow(foreground.get())) {
                    requestedBinding = clickVisible(ui, launcherRoot(ui), n -> {
                        String label = nodeText(n.getText()).trim().toLowerCase(java.util.Locale.ROOT);
                        return systemBindWindow(nodeText(n.getPackageName()))
                                && (label.equals("create") || label.equals("allow") || label.equals("add widget"));
                    });
                    if (requestedBinding) launcherStage("accepted_system_binding");
                }
                SystemClock.sleep(120);
            }
            int bound = manager.getAppWidgetIds(provider).length;
            check(bound == 1, "The launcher actually bound one ORION widget; count=" + bound);
            launcherStage("home");
            check(ui.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME), "Go Home");
            awaitLauncherNode(ui, n -> "ORION · Radar mondial".contentEquals(nodeText(n.getText())),
                    "The launcher shows the actual ORION radar widget");
            final String launcher = foregroundPackage(ui);
            check(!launcher.isEmpty() && !context.getPackageName().equals(launcher), "Widget is visible outside ORION");
            awaitLauncherNode(ui, n -> {
                String text = nodeText(n.getText());
                return text.startsWith("Radar non synchronisé") || text.contains("Dernière collecte réussie");
            }, "Radar freshness or absence is visible directly on Home");
            launcherStage("tap_next");
            int widgetId = manager.getAppWidgetIds(provider)[0];
            var widgetPrefs = context.getSharedPreferences(OrionWidget.SETTINGS, Context.MODE_PRIVATE);
            String selectionKey = "p" + widgetId;
            var beforeTap = widgetPrefs.getAll();
            int pageBefore = WidgetSettings.selected(beforeTap, selectionKey);
            int enabledBefore = WidgetSettings.enabled(beforeTap, OrionWidget.PAGE_MASK);
            clickLauncherNode(ui, n -> "Volet suivant".contentEquals(nodeText(n.getContentDescription())),
                    "Click the actual widget navigation control");
            try {
                awaitLauncherNode(ui, n -> "ORION · Portefeuille".contentEquals(nodeText(n.getText())),
                        "Real tap shows the next enabled home-screen pane");
            } catch (AssertionError failure) {
                // Diagnose delivery of the single real tap without retrying it or reading private summaries.
                var afterTap = widgetPrefs.getAll();
                throw new AssertionError(failure.getMessage()
                        + "; selectedBefore=" + pageBefore
                        + "; selectedAfter=" + WidgetSettings.selected(afterTap, selectionKey)
                        + "; selectionStored=" + afterTap.containsKey(selectionKey)
                        + "; enabledBefore=" + enabledBefore
                        + "; enabledAfter=" + WidgetSettings.enabled(afterTap, OrionWidget.PAGE_MASK)
                        + "; boundCount=" + manager.getAppWidgetIds(provider).length, failure);
            }
            check(WidgetSettings.selected(widgetPrefs.getAll(), selectionKey) == 1,
                    "The visible portfolio pane corresponds to the stored selection");
            check(launcher.equals(foregroundPackage(ui)), "Tapping next keeps the launcher, not the app");
        } finally {
            if (screen != null) runOnMainSync(screen::finish);
            info.eventTypes = oldEvents;
            ui.setOnAccessibilityEventListener(null);
            ui.setServiceInfo(info);
        }
    }

    private void launcherStage(String stage) {
        Bundle progress = new Bundle();
        progress.putString("ORION_LAUNCHER_STAGE", stage);
        sendStatus(0, progress);
    }

    /** Observe a real activity relaunch with the original intent. */
    private Activity recreatePositions(Activity old) throws InterruptedException {
        return recreateActivity(old, PositionsActivity.class);
    }

    private Activity recreateActivity(Activity old, Class<? extends Activity> type) throws InterruptedException {
        android.app.Application application = old.getApplication();
        int task = old.getTaskId();
        java.util.concurrent.CountDownLatch resumed = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<Activity> replacement =
                new java.util.concurrent.atomic.AtomicReference<>();
        android.app.Application.ActivityLifecycleCallbacks callbacks =
                new android.app.Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle state) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) {
                if (type.isInstance(a) && a != old && a.getTaskId() == task
                        && replacement.compareAndSet(null, a)) resumed.countDown();
            }
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle state) {}
            @Override public void onActivityDestroyed(Activity a) {}
        };
        runOnMainSync(() -> application.registerActivityLifecycleCallbacks(callbacks));
        try {
            checkUi(old::recreate);
            check(resumed.await(15, java.util.concurrent.TimeUnit.SECONDS),
                    "Recreated " + type.getSimpleName() + " did not resume");
            waitForIdleSync();
            return replacement.get();
        } finally {
            runOnMainSync(() -> application.unregisterActivityLifecycleCallbacks(callbacks));
        }
    }

    private static android.widget.EditText findPositionField(View v, String hint) {
        if (v instanceof android.widget.EditText field && hint.equals(String.valueOf(field.getHint()))) return field;
        if (v instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                android.widget.EditText field = findPositionField(group.getChildAt(i), hint);
                if (field != null) return field;
            }
        }
        return null;
    }

    private static void setPositionField(View screen, String hint, String value) {
        android.widget.EditText field = findPositionField(screen, hint);
        check(field != null, "Recreated position field missing: " + hint);
        check(!field.isSaveEnabled(), "Private position field must not save view state");
        check(field.getImportantForAutofill() == View.IMPORTANT_FOR_AUTOFILL_NO,
                "Private position field must discourage autofill");
        check((field.getImeOptions() & android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0,
                "Private position field must discourage keyboard learning");
        field.setText(value);
    }

    private void saveRecreatedPosition(Activity current, PositionBook.Position value) {
        checkUi(() -> {
            View screen = current.getWindow().getDecorView();
            check(!containsText(screen, "L’enregistrement associera cette clôture"),
                    "Recreated form must not offer a consumed or cancelled association");
            // Do not click Modifier: that would clear a revived association and hide the regression.
            setPositionField(screen, "Place et symbole, ex. XPAR:AI", value.asset().symbol());
            setPositionField(screen, "Devise, ex. EUR", value.asset().currency());
            setPositionField(screen, "Quantité", value.quantity().toPlainString());
            setPositionField(screen, "Prix moyen d’entrée", value.entry().toPlainString());
            setPositionField(screen, "Prix stop", value.stop().toPlainString());
            setPositionField(screen, "Prix objectif", value.target().toPlainString());
            check(findButton(screen, "Enregistrer la position").performClick(), "Save recreated position");
            check(containsText(screen, "Position enregistrée."), "Recreated position saved successfully");
        });
    }

    private void checkUi(Runnable assertions) {
        Throwable[] failure = {null};
        runOnMainSync(() -> {
            try {
                assertions.run();
            } catch (Throwable t) {
                failure[0] = t;
            }
        });
        if (failure[0] != null) throw new AssertionError(failure[0]);
    }

    private static void checkTwseRefresh(Context context) throws Exception {
        PositionBook book = new PositionBook(context);
        LocalDate day = TwseDailyQuote.marketDate(Instant.now());
        Instant now = atNoonUtc(day);
        PositionBook.Asset asset = new PositionBook.Asset("XTAI:2330", "TWD");
        BigDecimal entry = new BigDecimal("100");
        PositionBook.Quote initial = new PositionBook.Quote(entry, day.minusDays(1),
                TwseDailyQuote.POSITION_SOURCE, hexFixture('a'));
        PositionBook.Position old = new PositionBook.Position(asset, BigDecimal.ONE, entry,
                new BigDecimal("90"), new BigDecimal("120"), initial);
        TwseDailyQuote incoming = new TwseDailyQuote("2330", day, entry, entry,
                new BigDecimal("80"), new BigDecimal("85"));
        try {
            check(book.get(asset.key()) == null, "Refresh fixture initially absent");
            check(book.save(old), "Seed compatible position");
            check(PositionBook.eligibleTwseRefresh(old), "Official prior quote eligible");
            check(book.refreshTwse(old, incoming, hexFixture('b'), now), "New compatible session updates locally");
            PositionBook.Position updated = book.get(asset.key());
            check(updated.quantity().equals(old.quantity()) && updated.entry().equals(old.entry())
                    && updated.stop().equals(old.stop()) && updated.target().equals(old.target()),
                    "Refresh preserves quantities and thresholds");
            check(updated.quote().close().equals(incoming.close()) && updated.quote().sha256().equals(hexFixture('b'))
                    && updated.status(now).contains("Comparabilité de la séance TWSE inconnue")
                    && updated.unrealized(now) == null && book.widgetSummary(now).contains("0 stop")
                    && !book.confirmTwseBasis(updated, now), "Unknown comparison preserves the refreshed close only");
            JSONObject backup = book.exportPositions();
            backup.getJSONArray("positions").getJSONObject(0).getJSONObject("quote").remove("twse_comparison");
            PositionBook.Position legacy = PositionBook.decodeBackup(backup, now).get(0);
            check(legacy.quote().equals(updated.quote()) && legacy.unrealized(now) == null,
                    "Legacy absent comparison marker behaves as UNKNOWN");
            check(!book.refreshTwse(updated, incoming, hexFixture('c'), now), "Same session cannot overwrite");
            check(!book.refreshTwse(old, incoming, hexFixture('c'), now), "Changed snapshot cannot overwrite");
            check(book.remove(asset.key()) && !book.refreshTwse(old, incoming, hexFixture('c'), now),
                    "Deleted position cannot be resurrected");
        } finally { book.remove(asset.key()); }
    }

    private static void checkTwseBasis(Context context) throws Exception {
        LocalDate nine = LocalDate.of(2026, 12, 9);
        LocalDate ex = nine.plusDays(1);
        LocalDate next = nine.plusDays(5);
        PositionBook.Asset asset = new PositionBook.Asset("XTAI:2330", "TWD");
        BigDecimal entry = new BigDecimal("100");
        PositionBook.Quote prior = new PositionBook.Quote(entry, nine, TwseDailyQuote.POSITION_SOURCE,
                hexFixture('a'), TwseDailyQuote.ComparisonHint.UNFLAGGED_NUMERIC);
        PositionBook.Position old = new PositionBook.Position(asset, BigDecimal.ONE, entry,
                new BigDecimal("90"), new BigDecimal("120"), prior);
        TwseDailyQuote incoming = new TwseDailyQuote("2330", next, entry, entry,
                new BigDecimal("80"), new BigDecimal("85"), TwseDailyQuote.ComparisonHint.UNFLAGGED_NUMERIC);
        var coverage = new TwseRefreshPolicy.VerifiedActions("XTAI:2330", "TWD", ex, next, java.util.Collections.singletonList(ex));
        PositionBook book = new PositionBook(context);
        try {
            check(book.save(old) && book.get(asset.key()).twseBasisSession() == null, "Legacy position is unconfirmed");
            check(book.confirmTwseBasis(old, atNoonUtc(nine)), "Explicitly confirm pre-dividend basis");
            PositionBook.Position confirmed = new PositionBook(context).get(asset.key());
            check(nine.equals(confirmed.twseBasisSession()), "Private reload retains confirmed session");
            check(PositionBook.decodeBackup(book.exportPositions(), atNoonUtc(nine)).equals(java.util.Collections.singletonList(confirmed)),
                    "Backup round trip retains confirmation without any monitor state");
            check(PositionBook.unattendedThresholdDecision(confirmed, incoming, true, atNoonUtc(next), null)
                    == TwseRefreshPolicy.ThresholdDecision.COVERAGE_UNKNOWN, "Unavailable actions feed blocks threshold");
            check(PositionBook.unattendedThresholdDecision(confirmed, incoming, true, atNoonUtc(next), coverage)
                    == TwseRefreshPolicy.ThresholdDecision.REVIEW_CORPORATE_ACTION, "Synthetic stop is withheld across ex-date");
            TwseDailyQuote flagged = new TwseDailyQuote("2330", next, entry, entry,
                    new BigDecimal("80"), new BigDecimal("85"), TwseDailyQuote.ComparisonHint.NOT_COMPARED);
            check(PositionBook.unattendedThresholdDecision(confirmed, flagged, true, atNoonUtc(next), coverage)
                    == TwseRefreshPolicy.ThresholdDecision.SESSION_NOT_COMPARED, "Exchange marker vetoes automatic comparisons");
            TwseDailyQuote unknown = new TwseDailyQuote("2330", next, entry, entry,
                    new BigDecimal("80"), new BigDecimal("85"));
            check(PositionBook.unattendedThresholdDecision(confirmed, unknown, true, atNoonUtc(next), coverage)
                    == TwseRefreshPolicy.ThresholdDecision.COMPARISON_UNKNOWN, "Unknown marker cannot authorize a threshold");
            TwseDailyQuote other = new TwseDailyQuote("2317", next, entry, entry,
                    new BigDecimal("80"), new BigDecimal("85"), TwseDailyQuote.ComparisonHint.UNFLAGGED_NUMERIC);
            var emptyCoverage = new TwseRefreshPolicy.VerifiedActions("XTAI:2330", "TWD", ex, next, java.util.List.of());
            check(PositionBook.unattendedThresholdDecision(confirmed, other, true, atNoonUtc(next), emptyCoverage)
                    == TwseRefreshPolicy.ThresholdDecision.NOT_ELIGIBLE, "Another security cannot supply a position quote");
            check(PositionBook.unattendedThresholdDecision(confirmed, incoming, true, atNoonUtc(next), emptyCoverage)
                    == TwseRefreshPolicy.ThresholdDecision.COMPARABLE, "Synthetic complete coverage retains positive control");
            check(book.get(asset.key()).equals(confirmed), "Threshold eligibility does not change the position");
            check(book.refreshTwse(confirmed, flagged, hexFixture('b'), atNoonUtc(next)), "Manual refresh stays available");
            PositionBook.Position stored = book.get(asset.key());
            check(stored.twseBasisSession().equals(nine), "Manual refresh does not advance basis silently");
            check(stored.quote().comparison() == TwseDailyQuote.ComparisonHint.NOT_COMPARED
                    && stored.quote().close().equals(flagged.close()) && stored.quote().sha256().equals(hexFixture('b')),
                    "Raw close, marker and provenance survive storage");
            check(stored.status(atNoonUtc(next)).contains("Aucun constat de seuil")
                    && stored.unrealized(atNoonUtc(next)) == null && !book.confirmTwseBasis(stored, atNoonUtc(next))
                    && book.widgetSummary(atNoonUtc(next)).contains("1 sans clôture récente ou exploitable"),
                    "No threshold for the flagged quote in the app or widget");
            check(PositionBook.decodeBackup(book.exportPositions(), atNoonUtc(next))
                    .equals(java.util.Collections.singletonList(stored)), "Backup retains marker");
            check(book.save(confirmed) && book.refreshTwse(confirmed, incoming, hexFixture('c'), atNoonUtc(next)),
                    "Read the later numeric session after a prior confirmation");
            stored = book.get(asset.key());
            check(nine.equals(stored.twseBasisSession()) && stored.unrealized(atNoonUtc(next)) == null
                    && stored.status(atNoonUtc(next)).contains("Base de prix à confirmer")
                    && book.widgetSummary(atNoonUtc(next)).contains("0 stop"),
                    "Previous confirmation does not authorize later TWSE P/L or observation");
            check(book.confirmTwseBasis(stored, atNoonUtc(next))
                    && book.get(asset.key()).unrealized(atNoonUtc(next)).compareTo(new BigDecimal("-15")) == 0
                    && book.widgetSummary(atNoonUtc(next)).contains("1 stop"),
                    "Manual re-confirmation enables only the current numeric session");
            var archive = TwseQuoteActivity.cachePrefs(context);
            String dailyKey = "history:2330";
            check(!archive.contains(dailyKey), "Session guard starts with a clean archive");
            try {
                var tomorrow = next.plusDays(1);
                var latest = new TwseDailyQuote("2330", tomorrow, entry, entry,
                        new BigDecimal("80"), new BigDecimal("95"), TwseDailyQuote.ComparisonHint.UNFLAGGED_NUMERIC);
                var retained = book.get(asset.key());
                check(archive.edit().putString(dailyKey,
                        new TwseQuoteCache.Entry(latest, hexFixture('d')).encode()).commit(), "Archive next session");
                var restarted = new PositionBook(context);
                var instant = atNoonUtc(tomorrow);
                String summary = restarted.widgetSummary(instant);
                check(restarted.sessionReview(retained, instant).contains(tomorrow.toString())
                        && summary.contains("0 stop") && summary.contains("Séance à vérifier")
                        && !summary.contains("2330") && !summary.contains("95")
                        && restarted.get(asset.key()).equals(retained), "New session suppresses older threshold without a position write");
                check(book.save(stored) && !book.confirmTwseBasis(stored, instant),
                        "An old confirmation dialog cannot authorize a superseded session");
                check(book.save(retained), "Keep confirmed fixture for clock test");
            } finally { archive.edit().remove(dailyKey).commit(); }
            check(book.get(asset.key()).unrealized(atNoonUtc(next.minusDays(1))) == null,
                    "A confirmed TWSE session cannot produce P/L after clock rollback");
        } finally { book.remove(asset.key()); }
    }

    private static void checkEncryptedBackup(Context context) throws Exception {
        PositionBook book = new PositionBook(context);
        LocalDate day = LocalDate.of(2026, 12, 14);
        PositionBook.Asset asset = new PositionBook.Asset("TEST:BACKUP", "EUR");
        PositionBook.Quote quote = new PositionBook.Quote(new BigDecimal("101.25"), day,
                "Synthetic backup fixture", "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc");
        PositionBook.Position original = new PositionBook.Position(asset, new BigDecimal("3"),
                new BigDecimal("100"), new BigDecimal("90"), new BigDecimal("120"), quote);
        PositionBook.Position current = new PositionBook.Position(asset, new BigDecimal("4"),
                new BigDecimal("100"), new BigDecimal("90"), new BigDecimal("120"), null);
        char[] password = "phrase de test uniquement".toCharArray();
        try {
            check(book.save(original), "Seed backup position");
            String validBackup = book.exportPositions().toString();
            String[] fields = {"quantity", "entry", "stop", "target"};
            Object[] coerced = {3, 100, 90, 120};
            for (int i = 0; i < fields.length; i++) {
                JSONObject invalid = new JSONObject(validBackup);
                invalid.getJSONArray("positions").getJSONObject(0).put(fields[i], coerced[i]);
                boolean refused = false;
                try { PositionBook.decodeBackup(invalid, atNoonUtc(day)); }
                catch (IllegalArgumentException expected) { refused = true; }
                check(refused, "Numeric position field refused rather than coerced: " + fields[i]);
            }
            for (String field : new String[]{"close", "source"}) {
                JSONObject invalid = new JSONObject(validBackup);
                invalid.getJSONArray("positions").getJSONObject(0).getJSONObject("quote")
                        .put(field, field.equals("close") ? 101.25 : 42);
                boolean refused = false;
                try { PositionBook.decodeBackup(invalid, atNoonUtc(day)); }
                catch (IllegalArgumentException expected) { refused = true; }
                check(refused, "Numeric quote field refused rather than coerced: " + field);
            }
            for (String field : new String[]{"twse_comparison", "raw_history"}) {
                for (Object value : new Object[]{42, JSONObject.NULL, new JSONArray(),
                        field.equals("raw_history") ? "true" : Boolean.TRUE}) {
                    JSONObject invalid = new JSONObject(validBackup);
                    invalid.getJSONArray("positions").getJSONObject(0).getJSONObject("quote").put(field, value);
                    boolean refused = false;
                    try { PositionBook.decodeBackup(invalid, atNoonUtc(day)); }
                    catch (IllegalArgumentException expected) { refused = true; }
                    check(refused, "Malformed optional quote marker refused: " + field);
                }
            }
            JSONObject explicit = new JSONObject(validBackup);
            explicit.getJSONArray("positions").getJSONObject(0).getJSONObject("quote")
                    .put("raw_history", false).put("twse_comparison", "UNKNOWN");
            check(PositionBook.decodeBackup(explicit, atNoonUtc(day)).contains(original),
                    "Explicit legacy false and unknown markers remain readable");
            // Exercise the same byte boundary as the real restore activity.
            for (String invalid : new String[]{
                    validBackup.replace("\"quantity\":\"3\"", "\"quantity\":\"4\",\"quantity\":\"3\""),
                    validBackup.replace("\"quantity\":\"3\"", "\"\\u0071uantity\":\"4\",\"quantity\":\"3\""),
                    validBackup.replace("\"close\":\"101.25\"", "\"close\":\"99\",\"close\":\"101.25\""),
                    validBackup + "{}",
                    validBackup + " /* trailing */",
                    validBackup.replace("\"format\"", "'format'"),
                    validBackup.substring(0, validBackup.length() - 1) + ",\"extra\":" +
                            "[[[[[[[[[[[[[[[[[[[[[[[[[[[[[[[[0]]]]]]]]]]]]]]]]]]]]]]]]]]]]]]]]}"}) {
                check(!invalid.equals(validBackup), "Malformed backup fixture differs from valid backup");
                boolean refused = false;
                try { PositionBook.decodeBackup(invalid.getBytes(StandardCharsets.UTF_8), atNoonUtc(day)); }
                catch (java.io.IOException | JSONException | IllegalStateException expected) { refused = true; }
                check(refused, "Ambiguous authenticated backup JSON refused");
            }
            byte[] malformed = validBackup.getBytes(StandardCharsets.UTF_8);
            int marker = validBackup.indexOf("Synthetic backup fixture");
            check(marker >= 0, "Synthetic UTF-8 fixture marker found");
            malformed[marker] = (byte) 0xff;
            boolean invalidUtf8 = false;
            try { PositionBook.decodeBackup(malformed, atNoonUtc(day)); }
            catch (java.io.IOException expected) { invalidUtf8 = true; }
            check(invalidUtf8, "Invalid UTF-8 backup refused without replacement");
            check(PositionBook.decodeBackup((" \t" + validBackup + "\r\n")
                    .getBytes(StandardCharsets.UTF_8), atNoonUtc(day)).contains(original),
                    "Ordinary whitespace in backup remains valid");
            check(original.equals(book.get(asset.key())), "Invalid backup validation cannot change existing position");
            byte[] encrypted = PositionBackupCrypto.encrypt(book.exportPositions().toString().getBytes(StandardCharsets.UTF_8), password);
            check(book.remove(asset.key()), "Simulate absent local position");
            List<PositionBook.Position> decoded = PositionsBackupActivity.decodeVerifiedBackup(
                    new java.io.ByteArrayInputStream(encrypted), password, atNoonUtc(day));
            check(decoded.contains(original) && book.get(asset.key()) == null,
                    "Read-only verification authenticates without adding missing positions");
            check(book.backupCoverage(decoded).equals(new PositionBook.BackupCoverage(0, 0, 0, 0, 1)),
                    "Backup-only position is counted without claiming local coverage");
            check(book.get(asset.key()) == null, "Coverage comparison does not restore a position");
            check(book.backupCoverage(decoded).fitsLimit(), "Missing position fits restoration capacity");
            check(new PositionBook.BackupCoverage(99, 99, 0, 0, 1).fitsLimit(),
                    "Restoration can fill final available slot");
            check(!new PositionBook.BackupCoverage(99, 99, 0, 0, 2).fitsLimit(),
                    "Restoration refuses more than remaining capacity");
            check(new PositionBook.BackupCoverage(100, 100, 0, 0, 0).fitsLimit(),
                    "Full book with no missing positions does not exceed capacity");
            byte[] damaged = encrypted.clone();
            damaged[damaged.length - 1] ^= 1;
            boolean damagedRefused = false;
            try {
                PositionsBackupActivity.decodeVerifiedBackup(new java.io.ByteArrayInputStream(damaged),
                        password, atNoonUtc(day));
            } catch (java.security.GeneralSecurityException expected) { damagedRefused = true; }
            check(damagedRefused && book.get(asset.key()) == null,
                    "Tampered backup verification refuses without changing positions");
            check(book.restoreMissing(decoded) == 1 && original.equals(book.get(asset.key())),
                    "Encrypted backup restores quote, provenance and position");
            check(book.backupCoverage(decoded).equals(new PositionBook.BackupCoverage(1, 1, 0, 0, 0)),
                    "Restored position exactly matches verified backup");
            check(book.backupCoverage(java.util.Collections.emptyList())
                            .equals(new PositionBook.BackupCoverage(1, 0, 0, 1, 0)),
                    "Empty backup cannot cover a local position");
            check(book.save(current), "Edit position before replay");
            check(book.backupCoverage(decoded).equals(new PositionBook.BackupCoverage(1, 0, 1, 0, 0)),
                    "Older backup does not match edited local position");
            check(current.equals(book.get(asset.key())), "Coverage comparison never overwrites local edits");
            check(book.restoreMissing(decoded) == 0 && current.equals(book.get(asset.key())),
                    "Backup restore never overwrites an existing position");
            check(book.backupCoverage(decoded).backupOnly() == 0,
                    "Different existing position does not qualify as missing");
            PositionBook.Asset extraAsset = new PositionBook.Asset("TEST:BACKUP2", "EUR");
            PositionBook.Position extra = new PositionBook.Position(extraAsset, new BigDecimal("2"),
                    new BigDecimal("100"), new BigDecimal("90"), new BigDecimal("120"), null);
            try {
                List<PositionBook.Position> both = java.util.Arrays.asList(original, extra);
                PositionBook.BackupPreview preview = book.backupPreview(both);
                check(preview.coverage().backupOnly() == 1, "Preview includes one missing position");
                check(preview.equals(book.backupPreview(both)), "Unchanged local snapshot matches");
                PositionBook.Position edited = new PositionBook.Position(asset, new BigDecimal("5"),
                        new BigDecimal("100"), new BigDecimal("90"), new BigDecimal("120"), null);
                check(book.save(edited), "Change local record without changing coverage counts");
                check(preview.coverage().equals(book.backupCoverage(both)), "Coverage counts are unchanged");
                check(!preview.equals(book.backupPreview(both)), "Exact snapshot detects edit despite equal counts");
                check(book.restoreMissingIfUnchanged(both, preview) == -1, "Old confirmation cannot restore");
                check(book.get(extraAsset.key()) == null && edited.equals(book.get(asset.key())),
                        "Stale confirmation writes nothing");
                PositionBook.BackupPreview fresh = book.backupPreview(both);
                check(book.restoreMissingIfUnchanged(both, fresh) == 1, "Fresh confirmation restores missing position");
                check(extra.equals(book.get(extraAsset.key())) && edited.equals(book.get(asset.key())),
                        "Confirmed restore adds missing position without overwriting edit");
            } finally { book.remove(extraAsset.key()); }
            check(context.getSharedPreferences("private_positions", Context.MODE_PRIVATE).edit()
                    .putString(asset.key(), "{").commit(), "Create synthetic unreadable local position");
            boolean comparisonRefused = false;
            try { book.backupCoverage(decoded); }
            catch (JSONException expected) { comparisonRefused = true; }
            check(comparisonRefused, "Unreadable local position blocks restoration preview");
            check("{".equals(context.getSharedPreferences("private_positions", Context.MODE_PRIVATE)
                    .getString(asset.key(), null)), "Failed preview leaves unreadable local record untouched");
        } finally {
            java.util.Arrays.fill(password, '\0');
            book.remove(asset.key());
        }
    }

    private static boolean awaitNotifications(NotificationManager manager, int expected) {
        long deadline = SystemClock.elapsedRealtime() + 3000;
        while (manager.getActiveNotifications().length != expected && SystemClock.elapsedRealtime() < deadline)
            SystemClock.sleep(50);
        return manager.getActiveNotifications().length == expected;
    }

    private static void afterSyntheticPriority(Context context, Instant date, Instant published, String title) {
        LocalAlertNotifications.afterFeed(context, date, java.util.Collections.singletonList(
                new AlertPolicy.PriorityAlert("synthetic-single", published, title)));
    }

    private static void checkPrivateWatch(Context context, NotificationManager manager, JobScheduler jobs) {
        var isolated = context.getSharedPreferences("runtime_smoke_private_watch", Context.MODE_PRIVATE);
        try {
            isolated.edit().clear().commit();
            check(RadarWatch.query(context).isEmpty() && !RadarWatch.enable(context, "  ")
                    && !RadarWatch.restore(context) && jobs.getPendingJob(RadarWatch.JOB) == null,
                    "Watch defaults off and cannot be restored without consent");
            check(RadarWatch.enable(context, "WatchFixture") && !LocalAlertNotifications.enabled(context),
                    "Local watch works without subscribing to the editorial channel");
            check(jobs.getPendingJob(RadarWatch.JOB) != null && jobs.getPendingJob(RadarWatch.JOB).isPersisted(),
                    "Private watch survives restarts");
            Instant sample = Instant.now().plusSeconds(120);
            JSONObject bulletin = healthBulletin(sample, "{}").put("sources", new JSONObject()
                    .put("Source", new JSONObject().put("ok", true))).put("items", new JSONArray().put(new JSONObject()
                    .put("id", "watch-story").put("title", "WatchFixture private phrase").put("source", "Source")
                    .put("published", sample.minusSeconds(30).toString()).put("url", "https://example.org/news")));
            // Retain a valid but unseen cache; failure and cancellation must not deliver it.
            check(PublicFeedJob.refreshRadar(isolated, () -> bulletin, () -> sample, () -> true),
                    "Seed accepted but unseen radar cache");
            var unseen = context.getSharedPreferences("private_radar_watch", Context.MODE_PRIVATE).getAll();
            PublicFeedJob.refreshRadarAndWatch(context, isolated,
                    () -> { throw new java.io.IOException("offline fixture"); }, () -> sample, () -> true);
            check(manager.getActiveNotifications().length == 0
                    && isolated.contains("radar_error") && isolated.contains(RadarHeadlines.KEY)
                    && unseen.equals(context.getSharedPreferences("private_radar_watch", Context.MODE_PRIVATE).getAll()),
                    "Offline cycle retains cache without consuming or notifying unseen articles");
            PublicFeedJob.refreshRadarAndWatch(context, isolated, () -> bulletin, () -> sample, () -> false);
            check(manager.getActiveNotifications().length == 0, "Cancellation prevents local delivery");
            JSONObject invalid = new JSONObject(bulletin.toString()).put("items", "invalid");
            PublicFeedJob.refreshRadarAndWatch(context, isolated, () -> invalid, () -> sample, () -> true);
            check(manager.getActiveNotifications().length == 0 && isolated.contains(RadarHeadlines.ERROR),
                    "Unconfirmed content cannot notify from the retained cache");
            PublicFeedJob.refreshRadarAndWatch(context, isolated, () -> bulletin, () -> sample, () -> true);
            check(awaitNotifications(manager, 1), "Independent local notice delivered after valid recovery");
            var delivered = manager.getActiveNotifications()[0];
            check(!delivered.getNotification().extras.getCharSequence(android.app.Notification.EXTRA_TEXT)
                    .toString().contains("WatchFixture"), "Notification never discloses the filter");
            manager.cancel(delivered.getId());
            check(awaitNotifications(manager, 0), "Local notification dismissed");
            // A lost platform job or process restart must not lose local consent
            // or reset the replay guard. This is the same restoration as on app resume.
            var watchPrefs = context.getSharedPreferences("private_radar_watch", Context.MODE_PRIVATE);
            var before = watchPrefs.getAll();
            jobs.cancel(RadarWatch.JOB);
            check(jobs.getPendingJob(RadarWatch.JOB) == null && RadarWatch.restore(context)
                    && RadarWatch.restore(context), "Restore cancelled watch without editorial consent");
            var restored = jobs.getPendingJob(RadarWatch.JOB);
            check(restored != null && restored.isPeriodic() && restored.isPersisted()
                    && restored.getIntervalMillis() == 3600000L
                    && restored.getNetworkType() == JobInfo.NETWORK_TYPE_ANY
                    && before.equals(watchPrefs.getAll()), "Restore existing cadence and preserve private cursor");
            PublicFeedJob.refreshRadarAndWatch(context, isolated, () -> bulletin,
                    () -> sample.plusSeconds(5), () -> true);
            check(manager.getActiveNotifications().length == 0, "Same article cannot be replayed after recovery");
            Instant later = sample.plusSeconds(4 * 3600);
            PublicFeedJob.refreshRadarAndWatch(context, isolated, () -> bulletin, () -> later, () -> true);
            check(manager.getActiveNotifications().length == 0, "Delayed hosted data cannot notify");
            JSONObject next = healthBulletin(later, "{}").put("sources", new JSONObject()
                    .put("Source", new JSONObject().put("ok", true))
                    .put("Failed", new JSONObject().put("ok", false))).put("items", new JSONArray()
                    .put(new JSONObject().put("id", "failed-story").put("title", "WatchFixture failed source")
                            .put("source", "Failed").put("published", later.minusSeconds(30).toString())
                            .put("url", "https://example.org/failed"))
                    .put(new JSONObject().put("id", "next-story").put("title", "WatchFixture healthy source")
                            .put("source", "Source").put("published", later.minusSeconds(20).toString())
                            .put("url", "https://example.org/next")));
            PublicFeedJob.refreshRadarAndWatch(context, isolated, () -> next, () -> later, () -> true);
            check(awaitNotifications(manager, 1), "Healthy source can notify during partial outage");
            var seen = watchPrefs.getStringSet("seen", java.util.Collections.emptySet());
            check(seen.contains("next-story") && !seen.contains("failed-story"),
                    "Failed source is not consumed or notified");
            RadarWatch.disable(context);
            check(awaitNotifications(manager, 0), "Opt-out clears the local notification");
            PublicFeedJob.refreshRadarAndWatch(context, isolated, () -> next, () -> later, () -> true);
            check(manager.getActiveNotifications().length == 0, "Recovery cannot deliver after opt-out");
        } catch (Exception failure) {
            throw new AssertionError("Private radar watch failed", failure);
        } finally {
            RadarWatch.disable(context);
            isolated.edit().clear().commit();
        }
        check(jobs.getPendingJob(RadarWatch.JOB) == null && RadarWatch.query(context).isEmpty()
                        && !RadarWatch.restore(context),
                "Opt-out revokes the private schedule and filter and prevents restoration");
    }

    private void checkPublicNotifications(Context context) {
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        check(!LocalAlertNotifications.enabled(context), "Notifications opt-in defaults off");
        check(LocalAlertNotifications.status(context).startsWith("Désactivées"), "Disabled status");
        Instant now = Instant.now();
        afterSyntheticPriority(context, now, now, "Disabled fixture");
        check(notifications.getActiveNotifications().length == 0, "Disabled means no notification");
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            getUiAutomation().grantRuntimePermission(context.getPackageName(), android.Manifest.permission.POST_NOTIFICATIONS);
        }
        try {
            checkPrivateWatch(context, notifications, scheduler);
            check(!LocalAlertNotifications.enable(context, () -> false), "Failed first schedule is not reported as enabled");
            check(!LocalAlertNotifications.enabled(context), "Failed first opt-in rolls back new consent");
            check(LocalAlertNotifications.enable(context), "Enable public notifications");
            check(scheduler.getAllPendingJobs().stream()
                    .anyMatch(job -> job.isPeriodic() && job.isPersisted()
                            && job.getService().getClassName().equals(PublicAlertRefresh.class.getName())),
                    "Periodic refresh persists independently of a widget");
            check(LocalAlertNotifications.status(context).startsWith("Activées"), "Effective notification status");
            int jobId = scheduler.getAllPendingJobs().stream()
                    .filter(job -> job.getService().getClassName().equals(PublicAlertRefresh.class.getName()))
                    .findFirst().get().getId();
            scheduler.cancel(jobId);
            check(LocalAlertNotifications.status(context).startsWith("Actualisation non"), "Missing schedule is visible");
            var savedConsent = context.getSharedPreferences("public_alert_notifications", Context.MODE_PRIVATE).getAll();
            check(!LocalAlertNotifications.enable(context, () -> false), "Failed explicit retry reports failure");
            check(savedConsent.equals(context.getSharedPreferences("public_alert_notifications", Context.MODE_PRIVATE).getAll()),
                    "Failed explicit retry preserves prior consent and cursor");
            check(LocalAlertNotifications.status(context).startsWith("Actualisation non"),
                    "Failed retry remains visible as missing schedule");
            check(LocalAlertNotifications.restoreSchedule(context), "Recover missing periodic job from valid consent");
            check(LocalAlertNotifications.restoreSchedule(context), "Recovery is idempotent");
            check(scheduler.getAllPendingJobs().stream()
                    .filter(job -> job.isPeriodic() && job.isPersisted()
                            && job.getService().getClassName().equals(PublicAlertRefresh.class.getName())).count() == 1,
                    "Exactly one persisted periodic job after recovery");
            check(savedConsent.equals(context.getSharedPreferences("public_alert_notifications", Context.MODE_PRIVATE).getAll()),
                    "Automatic recovery preserves consent and publication cursor");
            scheduler.cancel(jobId);
            check(LocalAlertNotifications.enable(context), "Explicit re-enable restores existing schedule");
            check(LocalAlertNotifications.status(context).startsWith("Activées"), "Schedule restored");
            var preferences = context.getSharedPreferences("public_alert_notifications", Context.MODE_PRIVATE);
            check(preferences.edit().putInt("seen_publication", 7).commit(), "Corrupt cursor fixture");
            check(LocalAlertNotifications.status(context).startsWith("État local invalide"), "Invalid cursor visible");
            Instant invalidCursorDate = Instant.now();
            afterSyntheticPriority(context, invalidCursorDate, invalidCursorDate, "Invalid cursor fixture");
            check(notifications.getActiveNotifications().length == 0, "Invalid cursor cannot notify");
            check(Integer.valueOf(7).equals(preferences.getAll().get("seen_publication")), "No implicit cursor reset");
            scheduler.cancel(jobId);
            check(!LocalAlertNotifications.restoreSchedule(context) && scheduler.getPendingJob(jobId) == null,
                    "Invalid cursor prevents automatic recovery");
            check(!LocalAlertNotifications.enable(context), "No implicit repair of corrupt consent");
            LocalAlertNotifications.disable(context);
            check(LocalAlertNotifications.enable(context), "Explicit opt-in recovers invalid cursor");
            check(LocalAlertNotifications.status(context).startsWith("Activées"), "Repaired cursor visible");
            Instant future = Instant.now().plusSeconds(60);
            afterSyntheticPriority(context, future, future, "Future fixture");
            SystemClock.sleep(250);
            check(notifications.getActiveNotifications().length == 0, "Future notification rejected");
            SystemClock.sleep(250);
            Instant published = Instant.now();
            afterSyntheticPriority(context, published, published, "New priority fixture");
            check(awaitNotifications(notifications, 1), "Priority notification delivered by Android");
            notifications.cancelAll();
            check(awaitNotifications(notifications, 0), "Notification cleared");
            afterSyntheticPriority(context, published, published, "Duplicate fixture");
            SystemClock.sleep(250);
            check(notifications.getActiveNotifications().length == 0, "No repeat Android notification");
            Instant failedPost = Instant.now();
            var failedAlerts = java.util.List.of(new AlertPolicy.PriorityAlert(
                    "synthetic-failed", failedPost, "Synthetic platform failure"));
            var posts = new java.util.concurrent.atomic.AtomicInteger();
            LocalAlertNotifications.afterFeed(context, failedPost, failedAlerts, () -> true,
                    (manager, notice) -> {
                        posts.incrementAndGet();
                        throw new IllegalStateException("Synthetic platform unavailable");
                    });
            check(posts.get() == 1 && failedPost.toString().equals(preferences.getString("seen_publication", "")),
                    "Platform failure leaves the publication consumed without retry");
            check(LocalAlertNotifications.status(context).contains(LocalAlertNotifications.POST_FAILURE_LABEL),
                    "Platform failure is visible independently of schedule health");
            LocalAlertNotifications.afterFeed(context, failedPost, failedAlerts, () -> true,
                    (manager, notice) -> posts.incrementAndGet());
            check(posts.get() == 1 && LocalAlertNotifications.status(context).contains(LocalAlertNotifications.POST_FAILURE_LABEL),
                    "No replay and no false recovery after a repeated bulletin");
            check(awaitNotifications(notifications, 0), "Failed platform post produces no notification");
            SystemClock.sleep(20);
            Instant second = Instant.now();
            afterSyntheticPriority(context, second, second, "Second priority fixture");
            check(awaitNotifications(notifications, 1), "Second priority notification delivered");
            check(!LocalAlertNotifications.status(context).contains(LocalAlertNotifications.POST_FAILURE_LABEL),
                    "Later successful platform submission clears failure diagnostic");
            LocalAlertNotifications.disable(context);
            check(!LocalAlertNotifications.restoreSchedule(context) && scheduler.getPendingJob(jobId) == null,
                    "Opt-out prevents automatic recovery");
            check(awaitNotifications(notifications, 0), "Opt-out clears active notification");
            check(LocalAlertNotifications.status(context).startsWith("Désactivées"), "Opt-out status");
        } finally {
            LocalAlertNotifications.disable(context);
        }
        check(scheduler.getAllPendingJobs().stream()
                .noneMatch(job -> job.getService().getClassName().equals(PublicAlertRefresh.class.getName())),
                "Opt-out cancels the periodic refresh");
    }

    private static JSONObject alertFixture(String id, Instant date, String title) throws Exception {
        return new JSONObject().put("id", id).put("published_at", date.toString()).put("priority", "high")
                .put("title", title).put("summary", "Synthèse de test.");
    }

    private void checkLargePublicAlertInbox(Context context, NotificationManager manager) throws Exception {
        Instant first = Instant.now();
        org.json.JSONArray wire = new org.json.JSONArray();
        for (int i = 0; i < 50; i++) {
            wire.put(alertFixture("fixture-large-" + i, first.minusSeconds(500 - i), "Older fixture " + i)
                    .put("priority", "low"));
        }
        JSONObject bulletin = new JSONObject().put("schema_version", 1).put("updated_at", first.toString())
                .put("alerts", wire);
        PublicAlertInbox.accept(context, bulletin, first);
        check(PublicAlertInbox.cached(context, first).entries().size() == 50, "50-record baseline accepted");

        Instant latest = Instant.now();
        wire.put(alertFixture("fixture-large-new", latest, "Priority fixture last on wire"));
        bulletin.put("updated_at", latest.toString());
        PublicAlertInbox.accept(context, bulletin, latest);
        PublicAlertInbox.Bulletin saved = PublicAlertInbox.cached(context, latest);
        check(saved.entries().size() == 50 && saved.entries().get(0).id().equals("fixture-large-new")
                && saved.entries().stream().noneMatch(entry -> entry.id().equals("fixture-large-0")),
                "51 valid records accept and keep exactly the newest 50");
        String widget = OrionWidget.body(context, 3);
        check(widget.contains("50 alertes en cache") && widget.contains("plafond atteint")
                        && widget.contains("Priority fixture last on wire"),
                "Widget identifies retained alerts and the cache limit, not the full wire count");
        check(awaitNotifications(manager, 1)
                && "Priority fixture last on wire".contentEquals(manager.getActiveNotifications()[0]
                    .getNotification().extras.getCharSequence(android.app.Notification.EXTRA_TEXT)),
                "Prioritized alert beyond old wire cap notifies");
        manager.cancelAll();
        check(awaitNotifications(manager, 0), "Clear new fixture notification");

        wire.put(alertFixture("fixture-large-new", first.minusSeconds(501), "Old duplicate"));
        PublicAlertInbox.accept(context, bulletin, latest);
        check(saved.equals(PublicAlertInbox.cached(context, latest)), "Deduplication does not consume any slot");
        SystemClock.sleep(250);
        check(manager.getActiveNotifications().length == 0, "Large bulletin retry does not notify twice");

        wire.put(new JSONObject().put("id", "invalid-outside-window"));
        try {
            PublicAlertInbox.accept(context, bulletin, latest);
            throw new AssertionError("Malformed wire record accepted");
        } catch (org.json.JSONException expected) { PublicAlertInbox.refreshFailed(context); }
        check(saved.equals(PublicAlertInbox.cached(context, latest)), "Malformed large bulletin retains good cache");

        org.json.JSONArray excessive = new org.json.JSONArray();
        for (int i = 0; i < 257; i++) excessive.put(wire.getJSONObject(0));
        try {
            PublicAlertInbox.accept(context, bulletin.put("alerts", excessive), latest);
            throw new AssertionError("Unbounded number of wire records accepted");
        } catch (IllegalArgumentException expected) { PublicAlertInbox.refreshFailed(context); }
        check(saved.equals(PublicAlertInbox.cached(context, latest)), "Oversized bulletin retains good cache");
    }

    private void checkPublicAlertInbox(Context context) throws Exception {
        android.content.SharedPreferences cache = PublicAlertInbox.prefs(context);
        String[] keys = {PublicAlertInbox.KEY, PublicAlertInbox.ERROR, "alerts_date", "alerts_count",
                "alert_title", "alert_published"};
        android.content.SharedPreferences.Editor fresh = cache.edit();
        for (String key : keys) fresh.remove(key);
        check(fresh.commit(), "Clear inbox fixture before cancellation tests");
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        try {
            check(PublicAlertInbox.cached(context, Instant.now()) == null, "Blank inbox does not invent an alert");
            // Establish the platform prerequisites without enabling the real
            // periodic refresh. Its JobService can enqueue a separate public
            // feed job even after the periodic job itself has been cancelled.
            check(!LocalAlertNotifications.enabled(context), "Inbox fixture starts opted out");
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                getUiAutomation().grantRuntimePermission(context.getPackageName(),
                        android.Manifest.permission.POST_NOTIFICATIONS);
            }
            check(LocalAlertNotifications.allowed(context), "System notifications allowed for fixture");
            manager.createNotificationChannel(new android.app.NotificationChannel(
                    "orion_public_alerts", LocalAlertNotifications.LABEL, NotificationManager.IMPORTANCE_DEFAULT));
            check(manager.getNotificationChannel("orion_public_alerts") != null,
                    "Notification channel exists without enabling a periodic job");
            Instant now = Instant.now();
            var notifyPrefs = context.getSharedPreferences("public_alert_notifications", Context.MODE_PRIVATE);
            check(notifyPrefs.edit().putString("enabled_since", now.minusSeconds(30).toString())
                            .putString("seen_publication", now.minusSeconds(10).toString()).commit(),
                    "Seed deterministic prior opt-in and publication cursor");
            JSONObject old = alertFixture("fixture-old", now.minusSeconds(2), "Première alerte fictive");
            JSONObject latestA = alertFixture("fixture-a", now, "Priorité fictive A")
                    .put("published_at", now.toString().replace("Z", "+00:00"))
                    .put("ticker", "XPAR:ef, XBRU:EF, XPAR:ef")
                    .put("asset_type", "Action").put("sector", "Secteur fictif").put("region", "Zone fictive")
                    .put("upside", "Contrat fictif").put("downside", "Risque fictif")
                    .put("risks", "Détail du risque fictif").put("horizon", "12 mois")
                    .put("sources", new org.json.JSONArray()
                            .put("http://not-https.example/page")
                            .put("https://readable.example@other.example/page")
                            .put("https://news.example/fixture-a")
                            .put("https://NEWS.example/fixture-a")
                            .put("https://news.example/fixture-b")
                            .put("https://other.example/filing")
                            .put("https://skipped.example/fourth"));
            JSONObject latestB = alertFixture("fixture-b", now, "Priorité fictive B")
                    .put("ticker", new org.json.JSONArray().put("INVALID"))
                    .put("sources", new JSONObject().put("url", "https://not-a-list.example/"));
            JSONObject medium = alertFixture("fixture-medium", now, "Niveau moyen fictif")
                    .put("priority", "medium").put("ticker", "bad / value");
            JSONObject seen = alertFixture("fixture-seen", now.minusSeconds(10), "Déjà signalée");
            JSONObject data = new JSONObject().put("schema_version", 1)
                    .put("updated_at", now.toString().replace("Z", "+00:00"))
                    .put("alerts", new org.json.JSONArray().put(old).put(latestB).put(medium)
                            .put(latestA).put(old).put(seen));
            check(cache.edit().putString(PublicAlertInbox.ERROR, "fetch").commit(), "Seed previous refresh error");
            String previousCursor = notifyPrefs.getString("seen_publication", "");
            PublicAlertInbox.accept(context, data, now, () -> false);
            check(PublicAlertInbox.cached(context, now) == null, "Cancelled refresh at entry keeps empty cache");
            java.util.concurrent.atomic.AtomicInteger checks = new java.util.concurrent.atomic.AtomicInteger();
            PublicAlertInbox.accept(context, data, now, () -> checks.incrementAndGet() == 1);
            check(PublicAlertInbox.cached(context, now) == null
                            && "fetch".equals(cache.getString(PublicAlertInbox.ERROR, "")),
                    "Cancellation before persistence keeps previous cache and error");
            checks.set(0);
            PublicAlertInbox.accept(context, data, now, () -> checks.incrementAndGet() <= 2);
            check(PublicAlertInbox.cached(context, now) != null
                            && !cache.contains(PublicAlertInbox.ERROR),
                    "Cancellation after persistence keeps valid dated bulletin");
            check(previousCursor.equals(notifyPrefs.getString("seen_publication", "")),
                    "Cancelled refresh never advances notification cursor");
            SystemClock.sleep(250);
            check(manager.getActiveNotifications().length == 0, "Cancelled refresh does not post notification");
            // Cancellation may happen after entering the notification path, or while
            // preparing the eligible batch. Exercise both guards with the real cursor.
            for (int allowedChecks : new int[]{3, 4}) {
                checks.set(0);
                PublicAlertInbox.accept(context, data, now, () -> checks.incrementAndGet() <= allowedChecks);
                check(checks.get() == allowedChecks + 1, "Reached notification cancellation guard");
                check(previousCursor.equals(notifyPrefs.getString("seen_publication", "")),
                        "Cancellation inside notification monitor preserves cursor");
                check(PublicAlertInbox.cached(context, now) != null, "Valid bulletin remains available");
                SystemClock.sleep(250);
                check(manager.getActiveNotifications().length == 0, "Cancelled notification path never posts");
            }
            // A cancellation observed after cursor persistence or just before the
            // platform post leaves the publication consumed, without replay.
            for (int allowedChecks : new int[]{2, 3}) {
                Instant candidate = now.minusSeconds(7 - allowedChecks);
                var cancelled = java.util.List.of(new AlertPolicy.PriorityAlert(
                        "fixture-cancelled-" + allowedChecks, candidate, "Synthetic stopped delivery"));
                checks.set(0);
                LocalAlertNotifications.afterFeed(context, now, cancelled,
                        () -> checks.incrementAndGet() <= allowedChecks);
                check(checks.get() == allowedChecks + 1, "Reached late cancellation guard");
                check(candidate.toString().equals(notifyPrefs.getString("seen_publication", "")),
                        "Committed cursor remains monotonic after cancellation");
                SystemClock.sleep(250);
                check(manager.getActiveNotifications().length == 0, "Late cancellation does not post");
                LocalAlertNotifications.afterFeed(context, now, cancelled);
                SystemClock.sleep(250);
                check(manager.getActiveNotifications().length == 0, "Cancelled committed publication never replays");
            }
            // A platform delivery failure after the bulletin commits is isolated
            // from transport/cache health. A subsequent refresh can still deliver
            // a publication whose cursor was not consumed by the failed attempt.
            String beforeDeliveryFailure = notifyPrefs.getString("seen_publication", "");
            check(cache.edit().putString(PublicAlertInbox.ERROR, "fetch").commit(),
                    "Seed refresh error before synthetic delivery failure");
            java.util.concurrent.atomic.AtomicInteger deliveryCalls = new java.util.concurrent.atomic.AtomicInteger();
            PublicAlertInbox.accept(context, data, now, () -> true, (ctx, date, priority, active) -> {
                deliveryCalls.incrementAndGet();
                check(date.equals(now) && priority.size() == 4 && active.getAsBoolean(),
                        "Delivery receives validated priority entries");
                throw new IllegalStateException("Synthetic platform unavailable");
            });
            check(deliveryCalls.get() == 1 && PublicAlertInbox.cached(context, now) != null
                            && !cache.contains(PublicAlertInbox.ERROR),
                    "Delivery failure leaves committed bulletin healthy without immediate retry");
            check(beforeDeliveryFailure.equals(notifyPrefs.getString("seen_publication", "")),
                    "Failure before cursor consumption does not change it");
            check(manager.getActiveNotifications().length == 0, "Synthetic failure never posts");
            PublicAlertInbox.accept(context, data, now);
            check(awaitNotifications(manager, 1), "Eligible high alerts give one Android notification");
            var notice = manager.getActiveNotifications()[0].getNotification();
            var extras = notice.extras;
            check("ORION · 3 alertes prioritaires".contentEquals(extras.getCharSequence(android.app.Notification.EXTRA_TITLE))
                            && java.util.Arrays.equals(extras.getCharSequenceArray(android.app.Notification.EXTRA_TEXT_LINES),
                                    new CharSequence[]{"Priorité fictive A", "Priorité fictive B", "Première alerte fictive"})
                            && notice.visibility == android.app.Notification.VISIBILITY_PRIVATE
                            && notice.contentIntent != null && context.getPackageName().equals(notice.contentIntent.getCreatorPackage()),
                    "One private digest includes both tied entries and the eligible older high, not medium or seen");
            check(notifyPrefs.getString("seen_publication", "").equals(now.toString()), "Cursor advanced to newest eligible publication");
            manager.cancelAll();
            check(awaitNotifications(manager, 0), "Clear displayed notification");

            try {
                PublicAlertInbox.accept(context, new JSONObject().put("schema_version", 99), now);
                throw new AssertionError("Invalid bulletin accepted");
            } catch (IllegalArgumentException expected) { PublicAlertInbox.refreshFailed(context); }
            PublicAlertInbox.Bulletin saved = PublicAlertInbox.cached(context, now);
            check(saved != null && saved.date().equals(now) && saved.entries().size() == 5,
                    "Invalid fetch preserves last valid dated bulletin and deduplicated IDs");
            check(now.toString().equals(cache.getString("alerts_date", ""))
                            && now.equals(saved.entries().get(0).date()),
                    "Explicit offsets normalized before caching and notification");
            String retainedJson = cache.getString(PublicAlertInbox.KEY, "");
            String retainedCursor = notifyPrefs.getString("seen_publication", "");
            java.util.List<JSONObject> badBulletins = new java.util.ArrayList<>();
            for (Object version : new Object[]{"1", 1.0, 1.5, true, JSONObject.NULL}) {
                badBulletins.add(new JSONObject(data.toString()).put("schema_version", version));
            }
            for (String field : new String[]{"id", "title", "published_at"}) {
                JSONObject bad = new JSONObject(data.toString());
                bad.getJSONArray("alerts").getJSONObject(0).put(field, 42);
                badBulletins.add(bad);
            }
            badBulletins.add(new JSONObject(data.toString()).put("updated_at", 42));
            badBulletins.add(new JSONObject(data.toString()).put("updated_at", "2026-12-22T00:00:00"));
            badBulletins.add(new JSONObject(data.toString()).put("updated_at", now.plusSeconds(1).toString()));
            // The same identity and instant must not select a different notification
            // merely because the sender changed the ordering of duplicate records.
            for (String field : new String[]{"priority", "title", "summary", "ticker", "sources"}) {
                JSONObject bad = new JSONObject(data.toString());
                JSONObject duplicate = bad.getJSONArray("alerts").getJSONObject(4);
                Object changed = switch (field) {
                    case "priority" -> "low";
                    case "ticker" -> "XPAR:OTHER";
                    case "sources" -> new org.json.JSONArray().put("https://news.example/other");
                    default -> "Conflicting fixture";
                };
                duplicate.put(field, changed);
                badBulletins.add(bad);
            }
            for (JSONObject bad : badBulletins) {
                try {
                    PublicAlertInbox.accept(context, bad, now);
                    throw new AssertionError("Invalid required alert field accepted");
                } catch (IllegalArgumentException expected) { /* refuse before persistence */ }
                check(retainedJson.equals(cache.getString(PublicAlertInbox.KEY, ""))
                                && retainedCursor.equals(notifyPrefs.getString("seen_publication", "")),
                        "Malformed bulletin cannot overwrite the cache or advance the cursor");
            }
            check(manager.getActiveNotifications().length == 0, "Malformed bulletin cannot post a notification");
            check(OrionWidget.body(context, 3).contains("Priorité fictive A")
                            && OrionWidget.body(context, 3).contains("5 alertes en cache"),
                    "Widget reads the same deduplicated bulletin as the inbox");
            check(WidgetStatus.freshness(saved.date().toString(), now.plusSeconds(49 * 3600), 48).startsWith("Périmé"),
                    "Dated cache becomes stale");

            String stored = cache.getString(PublicAlertInbox.KEY, "");
            JSONObject older = new JSONObject().put("schema_version", 1)
                    .put("updated_at", now.minusSeconds(1).toString())
                    .put("alerts", new org.json.JSONArray());
            check(cache.edit().putInt(PublicAlertInbox.KEY, 42).commit(), "Corrupt bulletin type");
            check(PublicAlertInbox.cached(context, now) == null, "Wrong bulletin type is unavailable");
            check(OrionWidget.body(context, 3).contains("illisible")
                            && !OrionWidget.body(context, 3).contains("Priorité fictive A"),
                    "Corrupt bulletin hides orphaned widget headline");
            try {
                PublicAlertInbox.accept(context, older, now);
                throw new AssertionError("Rollback accepted with valid metadata");
            } catch (IllegalArgumentException expected) { /* preserve the dated bound */ }
            check(cache.edit().putString(PublicAlertInbox.KEY, stored).putInt("alerts_date", 42).commit(),
                    "Restore bulletin but corrupt metadata type");
            try {
                PublicAlertInbox.accept(context, older, now);
                throw new AssertionError("Rollback accepted with valid embedded date");
            } catch (IllegalArgumentException expected) { /* preserve the embedded bound */ }
            check(saved.equals(PublicAlertInbox.cached(context, now)), "Valid bulletin survives either rollback");
            check(cache.edit().putString("alert_title", "Métadonnée fictive divergente")
                            .putInt("alerts_count", 99).commit(), "Seed inconsistent widget metadata");
            check(OrionWidget.body(context, 3).contains("Priorité fictive A")
                            && OrionWidget.body(context, 3).contains("5 alertes en cache")
                            && !OrionWidget.body(context, 3).contains("divergente"),
                    "Valid canonical bulletin is independent of corrupt display metadata");
            PublicAlertInbox.accept(context, data, now);
            check(saved.equals(PublicAlertInbox.cached(context, now))
                    && now.toString().equals(cache.getString("alerts_date", "")),
                    "Equal-date validated refresh repairs metadata");
            check(cache.edit().putInt(PublicAlertInbox.ERROR, 42).commit(), "Corrupt refresh error type");

            for (Object bad : new Object[] {null, "AB,,CD", "AB,CD,EF,GH", "AB\n", new String(new char[81]).replace('\0', 'A'),
                    "https://example.test", "XPAR:EF, mal formé", Integer.valueOf(123)}) {
                check(AlertSecurityHints.parse(bad).isEmpty(), "Unsupported optional code ignored");
            }
            check(AlertSecurityHints.parse("tse:9163").equals(java.util.Collections.singletonList("TSE:9163"))
                            && "9163".equals(AlertSecurityHints.query("TSE:9163")),
                    "Provider venue labels are not forced onto the search");
            check(java.util.Arrays.asList("XPAR:EF", "XBRU:EF").equals(saved.entries().get(0).hints())
                            && saved.entries().get(1).hints().isEmpty(),
                    "Cache retains only validated, deduplicated optional public hints");
            for (Object bad : new Object[] {null, Integer.valueOf(1), "file:///test", "intent://news.example",
                    "https://127.0.0.1/x", "https://localhost/", "https://news.example:8443/path",
                    "https://a%2eb.example/x", "https://news.example/space here",
                    "https://news.example/evil" + new String(new char[2048]).replace('\0', 'x')}) {
                check(AlertSourceLink.parse(bad) == null, "Unsupported optional link ignored");
            }
            check(saved.entries().get(0).brief().tags().contains("Secteur fictif")
                            && saved.entries().get(0).brief().horizon().equals("12 mois")
                            && saved.entries().get(1).brief().tags().isEmpty(),
                    "Optional context round-trips with legacy alerts");
            check(saved.entries().get(0).sources().size() == 3
                            && saved.entries().get(0).sources().get(1).url().equals("https://news.example/fixture-b")
                            && saved.entries().get(0).sources().get(2).host().equals("other.example")
                            && saved.entries().get(1).sources().isEmpty()
                            && saved.entries().get(2).sources().isEmpty(),
                    "Cache retains only bounded distinct HTTPS links; malformed and legacy fields are optional");
            Activity screen = startActivitySync(new Intent(context, PublicAlertsActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(() -> {
                View root = screen.getWindow().getDecorView();
                check(containsShownText(root, "Contrat fictif") && containsShownText(root, "Risque fictif")
                                && containsShownText(root, "Zone fictive") && !containsShownText(root, "Détail du risque fictif"),
                        "Investment context is visible without the long commentary");
                check(containsText(root, "Priorité fictive A") && containsText(root, "Priorité fictive B")
                                && containsText(root, "Niveau moyen fictif") && containsText(root, "Première alerte fictive"),
                        "The native bulletin retains priority and non-priority entries");
                check(containsText(root, "Dernière actualisation : état illisible")
                                && !containsText(root, "Dernière actualisation en échec")
                                && !containsText(root, "Planification de l’actualisation en échec"),
                        "Initial corrupt marker appears as unreadable, not as a fetch or scheduling failure");
                check(containsText(root, "Notifications automatiques : ")
                                && containsText(root, "Actualisation ponctuelle du bulletin")
                                && findButton(root, "Accueil ORION · réglages des notifications") != null,
                        "The widget destination exposes notification status and an explicit recovery route");
            });
            checkUi(() -> {
                View root = screen.getWindow().getDecorView();
                var savedCursor = notifyPrefs.getAll();
                var savedBulletin = cache.getAll().get(PublicAlertInbox.KEY);
                try {
                    cache.edit().putString(PublicAlertInbox.ERROR, "schedule").apply();
                    check(containsText(root, "Planification de l’actualisation en échec")
                                    && !containsText(root, "Dernière actualisation en échec")
                                    && containsText(root, "Priorité fictive A"),
                            "Scheduling failure is distinguished from a failed fetch with cache retained");
                    cache.edit().putInt(PublicAlertInbox.ERROR, 42).apply();
                    check(containsText(root, "Dernière actualisation : état illisible")
                                    && !containsText(root, "Dernière actualisation en échec")
                                    && !containsText(root, "Planification de l’actualisation en échec")
                                    && containsText(root, "Priorité fictive A"),
                            "Unreadable diagnostic is distinct and does not hide the cached bulletin");
                } finally {
                    cache.edit().putString(PublicAlertInbox.ERROR, "fetch").apply();
                }
                check(savedBulletin.equals(cache.getAll().get(PublicAlertInbox.KEY))
                                && savedCursor.equals(notifyPrefs.getAll())
                                && containsText(root, "Dernière actualisation en échec")
                                && !containsText(root, "Dernière actualisation : état illisible")
                                && !containsText(root, "Planification de l’actualisation en échec"),
                        "Diagnostic transitions preserve bulletin and consent");
            });
            var beforeFilter = cache.getAll();
            var beforeFilterNotifications = notifyPrefs.getAll();
            checkUi(() -> {
                View root = screen.getWindow().getDecorView();
                String savedSeen = notifyPrefs.getString("seen_publication", "");
                check(!savedSeen.isEmpty(), "Existing notification cursor for the status fixture");
                try {
                    notifyPrefs.edit().putString("seen_publication", "invalid-fixture").apply();
                    check(containsText(root, "Notifications automatiques : État local invalide")
                                    && containsText(root, "Priorité fictive A"),
                            "An invalid notification cursor is visible without hiding the bulletin");
                } finally {
                    notifyPrefs.edit().putString("seen_publication", savedSeen).apply();
                }
                check(!containsText(root, "Notifications automatiques : État local invalide")
                                && beforeFilterNotifications.equals(notifyPrefs.getAll())
                                && beforeFilter.equals(cache.getAll()),
                        "Restored status reads consent without writing it or changing the bulletin");
            });
            checkUi(() -> {
                View root = screen.getWindow().getDecorView();
                android.widget.EditText field = radarSearchField(root);
                check(field != null && !field.isSaveEnabled()
                                && field.getImportantForAutofill() == View.IMPORTANT_FOR_AUTOFILL_NO
                                && (field.getImeOptions() & android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0,
                        "Local alert filter uses private input settings");
                field.setText("PRIORITE FICTIVE A xbru:ef");
                check(containsText(root, "1 résultat(s) sur 5 alertes en cache local")
                                && containsText(root, "Priorité fictive A")
                                && !containsText(root, "Priorité fictive B")
                                && containsText(root, "Dernière actualisation en échec")
                                && findButton(root, PublicAlertsActivity.VERIFY_PREFIX + "XBRU:EF") != null,
                        "Local filter combines title and code while preserving status and explicit verification");
                ((PublicAlertsActivity) screen).refreshFreshness(now.plusSeconds(49 * 3600));
                check(containsText(root, "Dernier bulletin enregistré : Périmé")
                                && containsText(root, "1 résultat(s) sur 5 alertes en cache local")
                                && !containsText(root, "Priorité fictive B"),
                        "Freshness change does not reset local filter");
                ((PublicAlertsActivity) screen).refreshFreshness(now);
                field.setText("absent-alert-fixture");
                check(containsText(root, "0 résultat(s) sur 5 alertes en cache local")
                                && containsText(root, "Aucune alerte correspondant à ce filtre")
                                && !containsText(root, "Aucun bulletin disponible sur cet appareil"),
                        "No match is distinct from an absent bulletin");
                field.setText("");
                check(containsText(root, "Priorité fictive A") && containsText(root, "Priorité fictive B"),
                        "Clearing filter restores the local bulletin");
            });
            check(beforeFilter.equals(cache.getAll()) && beforeFilterNotifications.equals(notifyPrefs.getAll())
                            && manager.getActiveNotifications().length == 0,
                    "Local alert filtering does not write cache, consume cursor or post notifications");
            checkAlertSources(screen, now);
            LocalAssetRegistry lookupRegistry = localRegistryFixture();
            ActivityMonitor lookup = addMonitor(AssetSearchActivity.class.getName(), null, false);
            Activity searched = null;
            try {
                checkUi(() -> {
                    View root = screen.getWindow().getDecorView();
                    check(findButton(root, PublicAlertsActivity.VERIFY_PREFIX + "XBRU:EF") != null
                                    && findButton(root, PublicAlertsActivity.VERIFY_PREFIX + "INVALID") == null,
                            "Distinct codes have actions; invalid optional hints do not");
                    var verify = findButton(root, PublicAlertsActivity.VERIFY_PREFIX + "XPAR:EF");
                    check(verify != null && verify.performClick(), "Open the verification action from the cached card");
                });
                searched = waitForMonitorWithTimeout(lookup, 10_000);
                check(searched instanceof AssetSearchActivity, "Verification opens asset search, not an analysis");
                AssetSearchActivity assetSearch = (AssetSearchActivity) searched;
                checkUi(() -> {
                    View root = assetSearch.getWindow().getDecorView();
                    var query = (android.widget.EditText) root.findViewById(R.id.asset_search_query);
                    check("EF".contentEquals(query.getText())
                                    && containsText(root, "Repère du bulletin : XPAR:EF")
                                    && findButton(root, "Rechercher dans Wikidata").isEnabled()
                                    && !findButton(root, "Rechercher hors ligne").isEnabled()
                                    && findButton(root, "Analyser XPAR:EF") == null,
                            "Ticker is prefilled without a lookup or an automatic listing selection");
                    query.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
                    check(findButton(root, "Rechercher dans Wikidata").isEnabled()
                                    && query.getError() != null,
                            "IME does not send an alert hint to Wikidata without a deliberate choice");
                    assetSearch.installRegistry(lookupRegistry);
                    check(findButton(root, "Rechercher hors ligne").performClick(), "Use the prefilled term offline");
                });
                long timeout = SystemClock.elapsedRealtime() + 8_000;
                var bothVenues = new java.util.concurrent.atomic.AtomicBoolean();
                do {
                    runOnMainSync(() -> {
                        View root = assetSearch.getWindow().getDecorView();
                        bothVenues.set(findButton(root, "Analyser XPAR:EF") != null
                                && findButton(root, "Analyser XBRU:EF") != null);
                    });
                    if (bothVenues.get()) break;
                    SystemClock.sleep(50);
                } while (SystemClock.elapsedRealtime() < timeout);
                check(bothVenues.get(), "Offline search offers both markets for explicit selection");
                Bundle evidence = new Bundle();
                evidence.putInt("ORION_ALERT_ASSET_SEARCH_OK", android.os.Build.VERSION.SDK_INT);
                sendStatus(0, evidence);
            } finally {
                removeMonitor(lookup);
                Activity opened = searched;
                if (opened != null) runOnMainSync(opened::finish);
                runOnMainSync(screen::finish);
            }
            data.put("alerts", new org.json.JSONArray().put(seen).put(latestA).put(old).put(medium).put(latestB));
            PublicAlertInbox.accept(context, data, Instant.now());
            SystemClock.sleep(250);
            check(manager.getActiveNotifications().length == 0, "Cache opening and reordered repeat never notify");
            checkLargePublicAlertInbox(context, manager);
        } finally {
            LocalAlertNotifications.disable(context);
            android.content.SharedPreferences.Editor cleanup = cache.edit();
            for (String key : keys) cleanup.remove(key);
            cleanup.commit();
        }
    }

    private void checkAlertSources(Activity screen, Instant now) {
        android.content.IntentFilter expected = new android.content.IntentFilter(Intent.ACTION_VIEW);
        expected.addCategory(Intent.CATEGORY_BROWSABLE);
        expected.addDataScheme("https");
        expected.addDataAuthority("news.example", null);
        expected.addDataPath("/fixture-a", android.os.PatternMatcher.PATTERN_LITERAL);
        ActivityMonitor open = addMonitor(expected, new ActivityResult(Activity.RESULT_CANCELED, null), true);
        try {
            checkUi(() -> {
                View root = screen.getWindow().getDecorView();
                var toggle = findButton(root, PublicAlertsActivity.SOURCES_PREFIX + "3");
                var source = findButton(root, "Source 1 · news.example");
                check(toggle != null && source != null && !source.isShown() && open.getHits() == 0,
                        "Links are collapsed and have not opened");
                check(toggle.performClick() && source.isShown() && open.getHits() == 0
                                && containsShownText(root, "Liens du bulletin, non vérifiés ici")
                                && findButton(root, "Source 2 · news.example") != null
                                && findButton(root, "Source 3 · other.example") != null
                                && findButton(root, "Source 4 · skipped.example") == null,
                        "Expansion shows actual hosts and opens nothing");
                PublicAlertsActivity alertsScreen = (PublicAlertsActivity) screen;
                alertsScreen.refreshFreshness(now.plusSeconds(49 * 3600));
                check(containsText(root, "Dernier bulletin enregistré : Périmé")
                                && findButton(root, "Source 1 · news.example") == source
                                && source.isShown() && open.getHits() == 0,
                        "Age transition updates only the label and preserves expanded sources");
                alertsScreen.refreshFreshness(now);
                check(containsText(root, "Dernier bulletin enregistré : Daté du")
                                && source.isShown() && open.getHits() == 0,
                        "Clock correction refreshes the label without collapsing links");
                check(source.performClick() && open.getHits() == 1, "Explicit tap sends the exact external HTTPS intent");
                check(toggle.performClick() && !source.isShown() && open.getHits() == 1,
                        "Closing sources sends no external intent");
                alertsScreen.refreshFreshness(now.minusSeconds(1));
                check(containsText(root, "Aucun bulletin disponible sur cet appareil")
                                && !containsText(root, "Priorité fictive A")
                                && findButton(root, "Source 1 · news.example") == null,
                        "A clock rollback hides the future-dated bulletin, including its links");
                alertsScreen.refreshFreshness(now);
                check(containsText(root, "Priorité fictive A")
                                && containsText(root, "Dernière actualisation en échec")
                                && findButton(root, "Source 1 · news.example") != null
                                && !findButton(root, "Source 1 · news.example").isShown()
                                && open.getHits() == 1,
                        "Valid local bulletin is restored without opening sources or fetching");
            });
            Bundle evidence = new Bundle();
            evidence.putInt("ORION_ALERT_SOURCES_OK", android.os.Build.VERSION.SDK_INT);
            sendStatus(0, evidence);
        } finally {
            removeMonitor(open);
        }
    }

    private static void checkTaipeiMidnight(Context context) throws Exception {
        java.time.Instant before = java.time.Instant.parse("2026-12-28T15:59:59Z");
        java.time.Instant after = java.time.Instant.parse("2026-12-28T16:00:00Z");
        LocalDate session = LocalDate.of(2026, 12, 24);
        BigDecimal price = new BigDecimal("9");
        TwseDailyQuote daily = new TwseDailyQuote("2330", session, price, price, price, price);
        check(daily.canAssociate(TwseDailyQuote.marketDate(before)), "Before Taipei midnight the close is recent");
        check(!daily.canAssociate(TwseDailyQuote.marketDate(after)), "After Taipei midnight association expires");
        PositionBook.Asset asset = new PositionBook.Asset("XTAI:2330", "TWD");
        PositionBook book = new PositionBook(context);
        PositionBook.Quote quote = new PositionBook.Quote(price, session, TwseDailyQuote.POSITION_SOURCE,
                hexFixture('c'), TwseDailyQuote.ComparisonHint.UNFLAGGED_NUMERIC);
        PositionBook.Position position = new PositionBook.Position(asset, BigDecimal.ONE,
                new BigDecimal("11"), new BigDecimal("10"), new BigDecimal("12"), quote, session);
        try {
            check(book.save(position), "Save synthetic TWSE date-boundary test");
            check(position.status(before).contains("sous le stop") && book.widgetSummary(before).contains("1 stop"),
                    "Before Taipei midnight both consumers count the threshold");
            check(position.status(after).contains("hors fenêtre") && book.widgetSummary(after).contains("1 sans clôture récente"),
                    "After Taipei midnight both consumers suppress the stale threshold");
        } finally { book.remove(asset.key()); }
    }

    private static void checkTwseCloseOnlyFallback() {
        java.time.Clock fixed = java.time.Clock.fixed(java.time.Instant.parse("2026-12-14T08:00:00Z"),
                java.time.ZoneOffset.UTC);
        String csv = "日期,股票代號,股票名稱,收盤價,月平均價\n1151214,2330,Fictif,10.25,99.00\n";
        String fingerprint = hexFixture('c');
        int[] calls = {0};
        TwseQuoteActivity.Fetched degraded = TwseQuoteActivity.lookup("2330", (url, primary) -> {
            calls[0]++;
            if (primary) {
                check(url.equals(TwseDailyQuote.URL), "Primary URL");
                throw new TwseQuoteActivity.PrimaryUnavailable();
            }
            check(url.equals(TwseCloseOnly.URL), "Licensed fallback URL");
            return new TwseQuoteActivity.Csv(csv, fingerprint);
        }, fixed);
        check(calls[0] == 2 && degraded.quote() == null && degraded.text().contains("10.25 TWD")
                && degraded.text().contains(fingerprint) && !degraded.text().contains("99.00"),
                "On a transient failure display a provenance-tagged close, never an associable OHLC");
        calls[0] = 0;
        TwseQuoteActivity.Fetched blocked = TwseQuoteActivity.lookup("2330", (url, primary) -> {
            calls[0]++;
            throw new java.io.IOException("TWSE HTTP 429");
        }, fixed);
        check(calls[0] == 1 && blocked.quote() == null && !blocked.text().contains("TWD"),
                "A rate limit does not cause a second request or a quote");
        calls[0] = 0;
        String primaryFixture = "日期,證券代號,證券名稱,成交股數,成交金額,開盤價,最高價,最低價,收盤價,漲跌價差,成交筆數\n"
                + "1151214,2317,Hon Hai fictif,10,90,9,10,8,9.5,0,9\n";
        TwseQuoteActivity.Fetched second = TwseQuoteActivity.lookup("2317", (url, primary) -> {
            calls[0]++;
            check(primary && url.equals(TwseDailyQuote.URL), "Hon Hai uses the same primary source");
            return new TwseQuoteActivity.Csv(primaryFixture, fingerprint);
        }, fixed);
        check(calls[0] == 1 && second.quote() != null && second.text().contains("9.5 TWD")
                        && second.text().contains("Consultation seule")
                        && !second.quote().canAssociate(TwseDailyQuote.marketDate(fixed.instant())),
                "Hon Hai displays the sourced TWD close but cannot feed positions");
        calls[0] = 0;
        TwseQuoteActivity.Fetched failure = TwseQuoteActivity.lookup("2317", (url, primary) -> {
            calls[0]++;
            throw new TwseQuoteActivity.PrimaryUnavailable();
        }, fixed);
        check(calls[0] == 1 && failure.quote() == null, "Hon Hai does not use a fallback not validated for this listing");
        calls[0] = 0;
        var third = TwseQuoteActivity.lookup("2454", (url, primary) -> {
            calls[0]++;
            check(primary && url.equals(TwseDailyQuote.URL), "MediaTek uses only the primary source");
            return new TwseQuoteActivity.Csv(primaryFixture.replace(",2317,", ",2454,"), fingerprint);
        }, fixed);
        check(calls[0] == 1 && third.quote() != null && third.text().contains("Consultation seule")
                && !third.quote().canAssociate(TwseDailyQuote.marketDate(fixed.instant())), "MediaTek manual quote is descriptive");
        calls[0] = 0;
        var thirdFailure = TwseQuoteActivity.lookup("2454", (url, primary) -> {
            calls[0]++;
            throw new TwseQuoteActivity.PrimaryUnavailable();
        }, fixed);
        check(calls[0] == 1 && thirdFailure.quote() == null, "MediaTek has no unverified fallback");
    }

    private void checkIndependentTwseSchedule() throws Exception {
        Context context = getTargetContext();
        var scheduler = context.getSystemService(android.app.job.JobScheduler.class);
        var prefs = TwseArchiveRefresh.prefs(context);
        check(scheduler != null && TwseArchiveRefresh.setEnabled(context, false)
                && prefs.edit().clear().commit(), "Reset independent TWSE schedule");
        try {
            check(!TwseArchiveRefresh.restoreSchedule(context)
                    && scheduler.getPendingJob(TwseArchiveRefresh.JOB) == null,
                    "No scheduled collection without consent");
            check(TwseArchiveRefresh.setEnabled(context, true)
                    && TwseArchiveRefresh.restoreSchedule(context)
                    && TwseArchiveRefresh.scheduled(context), "Consent schedules independent persisted collection");
            var before = prefs.getAll();
            scheduler.cancel(TwseArchiveRefresh.JOB);
            check(!TwseArchiveRefresh.scheduled(context)
                    && TwseArchiveRefresh.restoreSchedule(context)
                    && TwseArchiveRefresh.restoreSchedule(context)
                    && before.equals(prefs.getAll()), "Recover schedule without changing consent or reservation");
            check(scheduler.getAllPendingJobs().stream()
                    .filter(job -> job.getService().getClassName().equals(TwseArchiveJob.class.getName()))
                    .count() == 1, "Exactly one independent collection job");
            check(TwseArchiveRefresh.setEnabled(context, false)
                    && scheduler.getPendingJob(TwseArchiveRefresh.JOB) == null
                    && !TwseArchiveRefresh.restoreSchedule(context), "Opt-out cancels and prevents restoration");
        } finally {
            TwseArchiveRefresh.setEnabled(context, false);
            prefs.edit().clear().commit();
        }
    }

    private void checkTwseArchiveRefresh() throws Exception {
        Context context = getTargetContext();
        var prefs = TwseArchiveRefresh.prefs(context);
        check(TwseQuoteActivity.clearCache(context) && prefs.edit().clear().commit(), "Reset auto archive test");
        java.time.Clock fixed = java.time.Clock.fixed(java.time.Instant.parse("2026-12-14T08:00:00Z"),
                java.time.ZoneOffset.UTC);
        LocalDate day = TwseDailyQuote.marketDate(fixed.instant());
        String csv = "日期,證券代號,證券名稱,成交股數,成交金額,開盤價,最高價,最低價,收盤價,漲跌價差,成交筆數\n"
                + "1151214,2330,Fictif,10,90,9,10,8,9.5,0,9\n"
                + "1151214,2317,Fictif,10,90,9,10,8,9.5,0,9\n";
        int[] calls = {0};
        TwseQuoteActivity.QuoteReader reader = (url, primary) -> {
            calls[0]++;
            check(primary && url.equals(TwseDailyQuote.URL), "One official archive source, no fallback");
            return new TwseQuoteActivity.Csv(csv, hexFixture('a'));
        };
        try {
            TwseArchiveJob.collect(context, reader, fixed, () -> true);
            check(calls[0] == 0, "No automatic traffic without opt-in");
            check(TwseArchiveRefresh.setEnabled(context, true), "Enable archive consent");
            TwseArchiveRefresh.refresh(context, reader, java.time.Clock.offset(fixed, java.time.Duration.ofHours(-1)), () -> true);
            TwseArchiveRefresh.refresh(context, reader, java.time.Clock.offset(fixed, java.time.Duration.ofDays(-1)), () -> true);
            check(calls[0] == 0, "No pre-window or Sunday collection");
            TwseArchiveJob.collect(context, reader, fixed, () -> true);
            TwseArchiveRefresh.refresh(context, reader, fixed, () -> true);
            check(calls[0] == 1, "Single shared request per Taipei day across independent and public jobs");
            for (String code : new String[]{"2330", "2317"}) {
                check(TwseQuoteActivity.historyStatus(context, code, day).text().contains("1 / 250"),
                        "Both descriptive archives populated");
                check(TwseQuoteActivity.cacheText(context, code, day).isEmpty(),
                        "No automatic manual quote cache or association");
            }
            check(TwseArchiveRefresh.status(context).contains("Deux historiques"), "Confirmed status");
            check(TwseArchiveRefresh.state(context, day).compact().equals("Auto : 2/2 · " + day),
                    "Last confirmed attempt is explicitly dated");
            java.time.Clock next = java.time.Clock.offset(fixed, java.time.Duration.ofDays(1));
            TwseArchiveRefresh.refresh(context, reader, next, () -> true);
            check(calls[0] == 2 && TwseArchiveRefresh.status(context).contains("Aucun historique"),
                    "Older session is not treated as fresh");
            check(TwseQuoteActivity.historyStatus(context, "2330", day.plusDays(1)).text().contains("1 / 250"),
                    "Older response leaves history unchanged");
            check(TwseArchiveRefresh.state(context, day.plusDays(1)).compact().equals("Auto : 0/2 · " + day.plusDays(1)),
                    "A failed new attempt is distinct from the retained archive");
            java.time.Clock later = java.time.Clock.offset(next, java.time.Duration.ofDays(1));
            TwseArchiveRefresh.refresh(context, (url, primary) -> {
                check(TwseQuoteActivity.clearCache(context), "Erase revokes consent during request");
                return new TwseQuoteActivity.Csv(csv.replace("1151214", "1151216"), hexFixture('a'));
            }, later, () -> true);
            check(!TwseArchiveRefresh.enabled(context) && TwseQuoteActivity.historyStatus(context, "2330",
                    day.plusDays(2)).text().contains("0 / 250"), "In-flight result cannot restore erased history");
            check(TwseArchiveRefresh.setEnabled(context, true), "Re-enable voluntarily");
            TwseArchiveRefresh.refresh(context, reader, later, () -> true);
            check(calls[0] == 2, "Re-enable cannot repeat a reserved attempt");
            java.time.Clock last = java.time.Clock.offset(later, java.time.Duration.ofDays(1));
            TwseArchiveRefresh.refresh(context, (url, primary) -> {
                calls[0]++;
                throw new java.io.IOException("Synthetic failure");
            }, last, () -> true);
            TwseArchiveRefresh.refresh(context, reader, last, () -> true);
            check(calls[0] == 3 && TwseArchiveRefresh.status(context).contains("Aucun historique"),
                    "Failure remains isolated with no retry");

            java.time.Clock friday = java.time.Clock.offset(last, java.time.Duration.ofDays(1));
            LocalDate fridayDate = TwseDailyQuote.marketDate(friday.instant());
            var checks = new java.util.concurrent.atomic.AtomicInteger();
            String previousAttempt = prefs.getString(TwseArchiveStatus.ATTEMPT, "");
            TwseArchiveRefresh.refresh(context, reader, friday, () -> checks.incrementAndGet() <= 1);
            check(calls[0] == 3 && previousAttempt.equals(prefs.getString(TwseArchiveStatus.ATTEMPT, "")),
                    "Cancellation before reservation leaves the next session available");
            TwseQuoteActivity.QuoteReader fridayReader = (url, primary) -> {
                calls[0]++;
                check(primary && TwseDailyQuote.URL.equals(url), "Same official archive source");
                return new TwseQuoteActivity.Csv(csv.replace("1151214", "1151218"), hexFixture('a'));
            };
            checks.set(0);
            TwseArchiveRefresh.refresh(context, fridayReader, friday, () -> checks.incrementAndGet() <= 5);
            check(calls[0] == 4 && fridayDate.toString().equals(prefs.getString(TwseArchiveStatus.ATTEMPT, ""))
                            && "pending".equals(prefs.getString(TwseArchiveStatus.RESULT, "")),
                    "Cancellation after reservation keeps an unconfirmed dated attempt");
            for (String code : new String[]{"2330", "2317"}) {
                check(TwseQuoteActivity.historyStatus(context, code, fridayDate).text().contains("0 / 250"),
                        "Cancellation before archive commit prevents a new session");
            }
            TwseArchiveRefresh.refresh(context, fridayReader, friday, () -> true);
            check(calls[0] == 4, "A reserved cancelled day is never retried");

            // Independent synthetic case: allow the first commit, then cancel.
            check(TwseQuoteActivity.clearCache(context) && prefs.edit().clear().commit()
                    && TwseArchiveRefresh.setEnabled(context, true), "Reset synthetic cancellation fixture");
            checks.set(0);
            TwseArchiveRefresh.refresh(context, fridayReader, friday, () -> checks.incrementAndGet() <= 6);
            check(calls[0] == 5 && "pending".equals(prefs.getString(TwseArchiveStatus.RESULT, ""))
                            && TwseQuoteActivity.historyStatus(context, "2330", fridayDate).text().contains("1 / 250")
                            && TwseQuoteActivity.historyStatus(context, "2317", fridayDate).text().contains("0 / 250"),
                    "Completed first write retained; second write and final result skipped");
        } finally {
            check(TwseQuoteActivity.clearCache(context) && prefs.edit().clear().commit(), "Clean synthetic archive state");
        }
    }

    private void checkPositionSessionNotice() throws Exception {
        Context context = getTargetContext();
        PositionBook book = new PositionBook(context);
        var asset = new PositionBook.Asset("XTAI:2330", "TWD");
        var archive = TwseArchiveRefresh.prefs(context);
        java.time.Clock fixed = java.time.Clock.fixed(Instant.parse("2026-12-14T08:00:00Z"),
                java.time.ZoneOffset.UTC);
        LocalDate day = TwseDailyQuote.marketDate(fixed.instant());
        var position = new PositionBook.Position(asset, BigDecimal.ONE, new BigDecimal("100"),
                new BigDecimal("90"), new BigDecimal("120"),
                new PositionBook.Quote(new BigDecimal("100"), day.minusDays(2),
                        TwseDailyQuote.POSITION_SOURCE, hexFixture('a')));
        String header = "日期,證券代號,證券名稱,成交股數,成交金額,開盤價,最高價,最低價,收盤價,漲跌價差,成交筆數\n";
        String row = ",2330,Fictif,10,90,9,10,8,9.5,0,9\n";
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        // Keep real Android delivery; replace only the external transport and clock.
        check(manager != null && manager.getActiveNotifications().length == 0,
                "No notification before local session fixture");
        if (android.os.Build.VERSION.SDK_INT >= 33)
            getUiAutomation().grantRuntimePermission(context.getPackageName(),
                    android.Manifest.permission.POST_NOTIFICATIONS);
        check(LocalAlertNotifications.allowed(context), "Android notification permission for session fixture");
        try {
            check(book.get(asset.key()) == null, "Position notice fixture initially absent");
            check(TwseQuoteActivity.clearCache(context) && archive.edit().clear().commit()
                    && PositionSessionNotice.disable(context) && book.save(position), "Reset private review fixture");
            // Reproduce a corrected manual primary read that could not append to history.
            // Neither stored copy may independently authorize a threshold.
            var associated = position.quote();
            var original = new TwseDailyQuote("2330", associated.date(), new BigDecimal("100"),
                    new BigDecimal("110"), new BigDecimal("90"), associated.close(), associated.comparison());
            var corrected = new TwseDailyQuote("2330", associated.date(), new BigDecimal("100"),
                    new BigDecimal("110"), new BigDecimal("90"), new BigDecimal("101"), associated.comparison());
            var copies = TwseQuoteActivity.cachePrefs(context);
            check(copies.edit().putString("history:2330", new TwseQuoteCache.Entry(original, hexFixture('a')).encode())
                    .putString("2330", new TwseQuoteCache.Entry(corrected, hexFixture('b')).encode()).commit(),
                    "Store synthetic conflicting primary copies");
            check(book.sessionReview(position, fixed.instant()).contains("Divergence")
                    && book.widgetSummary(fixed.instant()).contains("Séance à vérifier")
                    && position.equals(book.get(asset.key())),
                    "Conflicting primary copies block the local comparison without changing the position");
            check(copies.edit().remove("history:2330").remove("2330").commit(), "Clear synthetic primary conflict");
            check(TwseArchiveRefresh.setEnabled(context, true), "Consent to existing archive");
            TwseArchiveJob.collect(context, (url, primary) -> new TwseQuoteActivity.Csv(
                    header + "1151214" + row, hexFixture('a')), fixed, () -> true);
            check(manager.getActiveNotifications().length == 0,
                    "Collection alone never grants review notification consent");
            check(PositionSessionNotice.enable(context, fixed.instant()), "Independent review consent");
            var next = java.time.Clock.offset(fixed, java.time.Duration.ofDays(1));
            TwseArchiveJob.collect(context, (url, primary) -> { throw new java.io.IOException("offline"); },
                    next, () -> true);
            check(manager.getActiveNotifications().length == 0
                    && day.toString().equals(PositionSessionNotice.prefs(context).getString("consumed_day", "")),
                    "Failed source does not replay cached session or consume notice");
            TwseArchiveJob.collect(context, (url, primary) -> {
                throw new AssertionError("Cancelled collection must not read transport");
            }, next, () -> false);
            var later = java.time.Clock.offset(next, java.time.Duration.ofDays(1));
            TwseArchiveJob.collect(context, (url, primary) -> new TwseQuoteActivity.Csv(
                    header + "1151216" + row, hexFixture('b')), later, () -> true);
            check(awaitNotifications(manager, 1), "Recovery posts an actual Android local review notice");
            var delivered = manager.getActiveNotifications()[0];
            var notice = delivered.getNotification();
            check(notice.getTimeoutAfter() == java.time.Duration.ofHours(8).toMillis(),
                    "Real Android review notice expires at the next Taipei midnight");
            check(PositionSessionNotice.sessionNoticeLifetime(Instant.parse("2026-12-16T15:59:59Z")) == 1_000L
                    && PositionSessionNotice.sessionNoticeLifetime(Instant.parse("2026-12-16T16:00:00Z")) == 86_400_000L,
                    "Review notice expiry follows Taipei day rather than device or UTC midnight");
            check("orion_position_review".equals(notice.getChannelId())
                    && notice.visibility == android.app.Notification.VISIBILITY_SECRET
                    && notice.publicVersion == null && notice.contentIntent != null
                    && "ORION".contentEquals(notice.extras.getCharSequence(android.app.Notification.EXTRA_TITLE))
                    && "Une vérification locale est disponible.".contentEquals(
                            notice.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)),
                    "Locked screen and notification payload never expose price, title or position");
            check(day.plusDays(2).toString().equals(
                    PositionSessionNotice.prefs(context).getString("consumed_day", "")),
                    "New session cursor is persisted before delivery");
            // A saved edit retaining the old quote must not hide a pending session.
            check(book.save(position) && awaitNotifications(manager, 1),
                    "Unreviewed session remains visible after an ordinary position edit");
            check(book.remove(asset.key()) && awaitNotifications(manager, 0),
                    "Deleting the tracked position withdraws the real Android notice");
            check(PositionSessionNotice.enabled(context) && day.plusDays(2).toString().equals(
                    PositionSessionNotice.prefs(context).getString("consumed_day", "")),
                    "Deleting a position does not revoke consent or reset the replay guard");
            check(book.save(position), "Recreate the synthetic position without replay");
            TwseArchiveJob.collect(context, (url, primary) -> {
                throw new AssertionError("Duplicate session must not read transport");
            }, later, () -> true);
            var retained = TwseQuoteCache.history(TwseQuoteActivity.cachePrefs(context).getAll().get("history:2330"),
                    "2330", day.plusDays(2));
            PositionSessionNotice.afterArchive(context, retained.get(retained.size()-1).quote(), later.instant(),
                    () -> true);
            check(manager.getActiveNotifications().length == 0
                    && position.equals(new PositionBook(context).get(asset.key())),
                    "Persisted deduplication and no change to position");
            check(book.sessionReview(position, later.instant()) != null && book.widgetSummary(later.instant()).contains("0 stop"),
                    "New session blocks stale threshold in widget");
            var staleDay = java.time.Clock.offset(later, java.time.Duration.ofDays(1));
            TwseArchiveJob.collect(context, (url, primary) -> new TwseQuoteActivity.Csv(
                    header + "1151216" + row, hexFixture('b')), staleDay, () -> true);
            check(manager.getActiveNotifications().length == 0
                    && day.plusDays(2).toString().equals(
                            PositionSessionNotice.prefs(context).getString("consumed_day", "")),
                    "A stale source cannot create a new notice or advance its cursor");
            var recovered = java.time.Clock.offset(staleDay, java.time.Duration.ofDays(1));
            TwseArchiveJob.collect(context, (url, primary) -> new TwseQuoteActivity.Csv(
                    header + "1151218" + row, hexFixture('c')), recovered, () -> true);
            check(awaitNotifications(manager, 1), "Next valid session after stale response posts once");
            check(TwseArchiveRefresh.setEnabled(context, false) && awaitNotifications(manager, 0),
                    "Revoking collection removes actual review notice");
            check(PositionSessionNotice.enabled(context) && day.plusDays(4).toString().equals(
                    PositionSessionNotice.prefs(context).getString("consumed_day", "")),
                    "Collection opt-out keeps separate review consent and consumed session");
            var last = java.time.Clock.offset(recovered, java.time.Duration.ofDays(3));
            TwseArchiveJob.collect(context, (url, primary) -> {
                throw new AssertionError("Withdrawn collection must not read transport");
            }, last, () -> true);
            check(manager.getActiveNotifications().length == 0, "No review while collection is disabled");
            check(TwseArchiveRefresh.setEnabled(context, true), "Voluntary collection re-enable");
            var currentHistory = TwseQuoteCache.history(TwseQuoteActivity.cachePrefs(context).getAll()
                    .get("history:2330"), "2330", day.plusDays(4));
            PositionSessionNotice.afterArchive(context, currentHistory.get(currentHistory.size()-1).quote(),
                    recovered.instant(), () -> true);
            check(manager.getActiveNotifications().length == 0, "No replay on collection re-enable");
            TwseArchiveJob.collect(context, (url, primary) -> new TwseQuoteActivity.Csv(
                    header + "1151221" + row, hexFixture('d')), last, () -> true);
            check(awaitNotifications(manager, 1), "Fresh session posts after voluntary re-enable");
            var lastHistory = TwseQuoteCache.history(TwseQuoteActivity.cachePrefs(context).getAll()
                    .get("history:2330"), "2330", day.plusDays(7));
            var latest = lastHistory.get(lastHistory.size()-1).quote();
            check(book.refreshTwse(position, latest, hexFixture('d'), last.instant())
                            && awaitNotifications(manager, 0),
                    "Explicit association of the same official session dismisses the notice");
            check(PositionSessionNotice.enabled(context) && day.plusDays(7).toString().equals(
                    PositionSessionNotice.prefs(context).getString("consumed_day", "")),
                    "Manual association preserves review consent and deduplication");
            PositionSessionNotice.afterArchive(context, latest, last.instant(), () -> true);
            check(manager.getActiveNotifications().length == 0,
                    "Reviewed session does not replay");
            check(book.save(position), "Restore older synthetic position for next session");
            var finalDay = java.time.Clock.offset(last, java.time.Duration.ofDays(1));
            TwseArchiveJob.collect(context, (url, primary) -> new TwseQuoteActivity.Csv(
                    header + "1151222" + row, hexFixture('e')), finalDay, () -> true);
            check(awaitNotifications(manager, 1), "Next distinct session remains eligible after manual review");
            check(PositionSessionNotice.disable(context) && awaitNotifications(manager, 0),
                    "Revoking separate review consent removes actual Android notice");
            finalDay = java.time.Clock.offset(finalDay, java.time.Duration.ofDays(1));
            TwseArchiveJob.collect(context, (url, primary) -> new TwseQuoteActivity.Csv(
                    header + "1151223" + row, hexFixture('f')), finalDay, () -> true);
            check(manager.getActiveNotifications().length == 0 && position.equals(book.get(asset.key())),
                    "Revocation does not change archive or position");

            // A manual session can already be in the archive when the independent
            // automatic collection obtains a contradictory same-day primary extract.
            check(TwseQuoteActivity.clearCache(context) && archive.edit().clear().commit()
                    && TwseArchiveRefresh.setEnabled(context, true), "Reset automatic conflict fixture");
            var confirmedMark = new PositionBook.Quote(new BigDecimal("9"), day,
                    TwseDailyQuote.POSITION_SOURCE, hexFixture('a'),
                    TwseDailyQuote.ComparisonHint.UNFLAGGED_NUMERIC);
            var confirmedPosition = new PositionBook.Position(asset, BigDecimal.ONE, BigDecimal.TEN,
                    new BigDecimal("9"), new BigDecimal("12"), confirmedMark, day);
            var earlier = new TwseDailyQuote("2330", day, new BigDecimal("9"),
                    BigDecimal.TEN, new BigDecimal("8"), new BigDecimal("9"),
                    TwseDailyQuote.ComparisonHint.UNFLAGGED_NUMERIC);
            String originalHistory = new TwseQuoteCache.Entry(earlier, hexFixture('a')).encode();
            check(copies.edit().putString("history:2330", originalHistory)
                    .putString("2330", originalHistory).commit() && book.save(confirmedPosition),
                    "Store a previously confirmed synthetic session and its matching copies");
            check(book.sessionReview(confirmedPosition, fixed.instant()) == null
                    && book.widgetSummary(fixed.instant()).contains("1 stop"),
                    "Positive control: manually confirmed local observation before conflict");
            int[] conflictReads = {0};
            TwseArchiveJob.collect(context, (url, primary) -> {
                conflictReads[0]++;
                return new TwseQuoteActivity.Csv(header + "1151214" + row, hexFixture('b'));
            }, fixed, () -> true);
            check(originalHistory.equals(copies.getString("history:2330", ""))
                    && originalHistory.equals(copies.getString("2330", ""))
                    && copies.contains(TwseQuoteCache.POSITION_REVIEW_COPY),
                    "Conflicting automatic response preserves manual cache and archive but records review evidence");
            check(new PositionBook(context).sessionReview(confirmedPosition, fixed.instant()).contains("Divergence")
                    && book.widgetSummary(fixed.instant()).contains("0 stop")
                    && book.widgetSummary(fixed.instant()).contains("Séance à vérifier")
                    && confirmedPosition.equals(book.get(asset.key()))
                    && manager.getActiveNotifications().length == 0,
                    "Persisted automatic conflict suppresses stale widget threshold without mutating position or notifying");
            TwseArchiveJob.collect(context, (url, primary) -> {
                throw new AssertionError("Conflicting session must not retry");
            }, fixed, () -> true);
            check(conflictReads[0] == 1, "Conflict keeps the original daily reservation");
            TwseArchiveJob.collect(context, (url, primary) -> new TwseQuoteActivity.Csv(
                    header + "1151215" + row, hexFixture('c')), next, () -> true);
            var afterConflict = TwseQuoteCache.history(copies.getAll().get("history:2330"),
                    "2330", day.plusDays(1));
            check(afterConflict.size() == 2 && book.refreshTwse(confirmedPosition,
                    afterConflict.get(1).quote(), hexFixture('c'), next.instant()),
                    "Following valid session retained and manually associated");
            check(book.sessionReview(book.get(asset.key()), next.instant()) == null
                    && book.get(asset.key()).comparisonBlock() != null,
                    "Prior conflict does not block a newer session forever or confirm its price basis");

            // A user clearing the archive must not resurrect a previously blocked
            // threshold. The private position and its quote must survive intact.
            check(book.save(confirmedPosition)
                    && book.sessionReview(confirmedPosition, next.instant()) != null
                    && book.widgetSummary(next.instant()).contains("0 stop"),
                    "Positive control: newer observed session blocks the older confirmed stop");
            check(TwseQuoteActivity.clearCache(context) && copies.getAll().isEmpty(),
                    "Explicit erase removes all retained public copies");
            var withoutBasis = new PositionBook.Position(asset, confirmedPosition.quantity(),
                    confirmedPosition.entry(), confirmedPosition.stop(), confirmedPosition.target(),
                    confirmedPosition.quote());
            check(withoutBasis.equals(new PositionBook(context).get(asset.key()))
                    && book.widgetSummary(next.instant()).contains("0 stop")
                    && withoutBasis.comparisonBlock() != null
                    && !TwseArchiveRefresh.enabled(context),
                    "Erasing review evidence revokes only basis confirmation, never restores a stale stop");
            check(book.save(confirmedPosition) && TwseQuoteActivity.clearCache(context)
                    && confirmedPosition.equals(book.get(asset.key())),
                    "Erasing an empty archive does not revoke an unrelated confirmation");
        } finally {
            check(PositionSessionNotice.disable(context) && book.remove(asset.key())
                    && TwseQuoteActivity.clearCache(context) && archive.edit().clear().commit(), "Clean private review fixture");
        }
    }

    private void checkTwseAutomaticAnalysis() throws Exception {
        Context context = getTargetContext();
        var prefs = TwseArchiveRefresh.prefs(context);
        check(TwseQuoteActivity.clearCache(context) && prefs.edit().clear().commit(), "Reset automatic analysis");
        ResearchActivity screen = null;
        int[] calls = {0};
        String header = "日期,證券代號,證券名稱,成交股數,成交金額,開盤價,最高價,最低價,收盤價,漲跌價差,成交筆數\n";
        try {
            check(TwseArchiveRefresh.setEnabled(context, true), "Opt in for synthetic analysis");
            LocalDate day = LocalDate.of(2021, 1, 4);
            for (int i = 0; i < 16; i++) {
                while (day.getDayOfWeek() == java.time.DayOfWeek.SATURDAY
                        || day.getDayOfWeek() == java.time.DayOfWeek.SUNDAY) day = day.plusDays(1);
                final int session = i;
                String roc = String.format(java.util.Locale.ROOT, "%03d%02d%02d", day.getYear() - 1911,
                        day.getMonthValue(), day.getDayOfMonth());
                String csv = header + roc + ",2330,Fictif,10,90,9,10,8," + (i == 15 ? "0" : "9.5") + ",0,9\n"
                        + (i == 14 ? "" : roc + ",2317,Fictif,10,90,9,10,8,9,0,9\n");
                var clock = java.time.Clock.fixed(day.atTime(8, 0).toInstant(java.time.ZoneOffset.UTC),
                        java.time.ZoneOffset.UTC);
                if (i == 14) {
                    screen = (ResearchActivity) startActivitySync(ResearchActivity.forPilotSelection(context,
                            "XTAI:2330").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    final ResearchActivity visible = screen;
                    runOnMainSync(() -> {
                        View root = visible.getWindow().getDecorView();
                        check(containsText(root, "14 / 250") && !findButton(root, ResearchActivity.LOCAL_TWSE_LABEL).isEnabled()
                                && !findButton(root, ResearchActivity.EXPORT_TWSE_LABEL).isEnabled(),
                                "Fourteen automatic sessions cannot unlock analysis or export");
                    });
                }
                TwseArchiveRefresh.refresh(context, (url, primary) -> {
                    calls[0]++;
                    check(primary && TwseDailyQuote.URL.equals(url), "Only the official synthetic reader");
                    return new TwseQuoteActivity.Csv(csv, hexFixture('a'));
                }, clock, () -> true);
                check(calls[0] == session + 1, "One read for both listings per fixture day: "
                        + day + ", expected " + (session + 1) + ", got " + calls[0]
                        + ", reserved " + prefs.getAll().get(TwseArchiveStatus.ATTEMPT));
                if (i == 14) {
                    check(!TwseQuoteActivity.historyStatus(context, "2317", day).ready(),
                            "Missing listing remains below threshold");
                    final ResearchActivity visible = screen;
                    LocalDate fixtureDay = day;
                    waitForIdleSync();
                    var archiveBeforeResearchClock = TwseQuoteActivity.cachePrefs(context).getAll();
                    var collectionBeforeResearchClock = prefs.getAll();
                    runOnMainSync(() -> {
                        View root = visible.getWindow().getDecorView();
                        Instant taipeiMidnight = fixtureDay.atStartOfDay(java.time.ZoneId.of("Asia/Taipei")).toInstant();
                        visible.refreshResearchClock(taipeiMidnight);
                        check(containsText(root, "15 / 250") && !containsText(root, "Dernière séance ancienne"),
                                "Research archive freshness follows Taipei civil day");
                        visible.refreshResearchClock(taipeiMidnight.minusSeconds(1));
                        check(containsText(root, "Historique local indisponible")
                                        && !findButton(root, ResearchActivity.LOCAL_TWSE_LABEL).isEnabled()
                                        && !findButton(root, ResearchActivity.EXPORT_TWSE_LABEL).isEnabled(),
                                "Future archive disables analysis and export on the open research screen");
                        visible.refreshResearchClock(Instant.now());
                        check(containsText(root, "Dernière séance ancienne"),
                                "Corrected clock restores historical descriptive access");
                    });
                    check(archiveBeforeResearchClock.equals(TwseQuoteActivity.cachePrefs(context).getAll())
                                    && collectionBeforeResearchClock.equals(prefs.getAll()),
                            "Research clock refresh writes neither archive nor collection preferences");
                    runOnMainSync(() -> {
                        View root = visible.getWindow().getDecorView();
                        check(containsText(root, "15 / 250") && findButton(root, ResearchActivity.LOCAL_TWSE_LABEL).isEnabled()
                                && findButton(root, ResearchActivity.EXPORT_TWSE_LABEL).isEnabled(),
                                "Foreground research reacts to the fifteenth automatic session");
                        check(findButton(root, ResearchActivity.LOCAL_TWSE_LABEL).performClick(), "Read automatic archive locally");
                    });
                    awaitHistoryImport(screen);
                    runOnMainSync(() -> {
                        View root = visible.getWindow().getDecorView();
                        check(containsText(root, "Séances : 15") && containsText(root, "Plan indisponible")
                                && containsText(root, "l’archive TWSE reste descriptive")
                                && containsText(root, "relisez une clôture admissible")
                                && !findButton(root, "Associer la clôture à une position").isEnabled()
                                && !findButton(root, "Afficher le résumé de cette analyse dans le widget").isEnabled(),
                                "Automatic raw history is descriptive only");
                    });
                }
                if (i == 15) {
                    check(TwseQuoteActivity.historyStatus(context, "2317", day).ready(),
                            "Other listing recovers independently of invalid TSMC price");
                    try (var stream = TwseQuoteActivity.historyInput(context, "2330", day)) {
                        var parsed = PriceHistory.read(stream, day);
                        check(parsed.bars().size() == 15 && parsed.bars().get(14).date().isBefore(day)
                                && !parsed.canAssociatePosition(), "Invalid price preserves previous descriptive history");
                    }
                }
                day = day.plusDays(1);
            }
            check(TwseArchiveRefresh.setEnabled(context, false), "Disable automatic collection");
            check(TwseQuoteActivity.historyStatus(context, "2330", day).ready(), "Opt out preserves history");
            check(TwseQuoteActivity.clearCache(context), "Erase automatic history");
            final ResearchActivity visible = screen;
            waitForIdleSync();
            runOnMainSync(() -> {
                View root = visible.getWindow().getDecorView();
                check(containsText(root, "0 / 250") && !findButton(root, ResearchActivity.LOCAL_TWSE_LABEL).isEnabled()
                        && !findButton(root, ResearchActivity.EXPORT_TWSE_LABEL).isEnabled(),
                        "Foreground research sees erasure without reopening on every supported API");
            });
        } finally {
            if (screen != null) {
                final ResearchActivity visible = screen;
                runOnMainSync(visible::finish);
            }
            check(TwseQuoteActivity.clearCache(context) && prefs.edit().clear().commit(), "Clean automatic analysis fixtures");
        }
    }

    private void checkTwseLocalHistory() throws Exception {
        Context context = getTargetContext();
        check(TwseQuoteActivity.clearCache(context), "Clear local synthetic history");
        LocalDate today = LocalDate.of(2021, 1, 25);
        try {
            for (String code : new String[]{"2330", "2317", "2454"}) {
                ResearchActivity emptyScreen = (ResearchActivity) startActivitySync(
                        ResearchActivity.forSelection(context, "XTAI:" + code).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                try {
                    runOnMainSync(() -> {
                        View root = emptyScreen.getWindow().getDecorView();
                        var button = findButton(root, ResearchActivity.LOCAL_TWSE_LABEL);
                        check(button != null && !button.isEnabled()
                                && containsText(root, "0 / 250") && containsText(root, "Encore 15"),
                                "Empty local history is explained and cannot launch an import");
                        check(!findButton(root, ResearchActivity.EXPORT_TWSE_LABEL).isEnabled(),
                                "Empty local history cannot be exported");
                    });
                } finally { runOnMainSync(emptyScreen::finish); }
                for (int i = 14; i >= 0; i--) {
                    var quote = new TwseDailyQuote(code, today.minusDays(i * 2), new BigDecimal("10"),
                            new BigDecimal("12"), new BigDecimal("9"), new BigDecimal(code.equals("2330") ? "11" : "10"));
                    var item = new TwseQuoteActivity.Fetched(quote, hexFixture('a'), "Synthetic primary");
                    var result = TwseQuoteActivity.withLocalCache(context, code, item, today);
                    check(result.quote() != null && result.text().contains("Historique local : " + (15-i)),
                            "Save only successful primary readings, independent by code");
                }
                try (var stream = TwseQuoteActivity.historyInput(context, code, today)) {
                    PriceHistory parsed = PriceHistory.read(stream, today);
                    check(parsed.symbol().equals("XTAI:" + code) && parsed.bars().size() == 15
                            && parsed.bars().get(0).date().equals(today.minusDays(28))
                            && parsed.bars().get(14).close() == (code.equals("2330") ? 11 : 10)
                            && !parsed.adjusted() && !parsed.canAssociatePosition(),
                            "Private local history preserves gaps, price and listing without position association");
                }
                var exported = new java.io.ByteArrayOutputStream();
                TwseQuoteActivity.writeHistory(context, code, today, () -> exported);
                try (var stream = new ByteArrayInputStream(exported.toByteArray())) {
                    PriceHistory parsed = PriceHistory.read(stream, today);
                    JSONObject raw = new JSONObject(exported.toString("UTF-8"));
                    check(parsed.symbol().equals("XTAI:" + code) && parsed.currency().equals("TWD")
                            && parsed.bars().size() == 15 && !parsed.adjusted() && !parsed.canAssociatePosition()
                            && !raw.has("price_basis") && raw.getJSONArray("bars").getJSONObject(0)
                                    .getString("csv_sha256").equals(hexFixture('a')),
                            "Exported JSON can be imported without losing provenance or enabling trading");
                    try (var original = TwseQuoteActivity.historyInput(context, code, today)) {
                        check(parsed.sha256().equals(PriceHistory.read(original, today).sha256()),
                                "Export and on-device analysis use identical bytes");
                    }
                }
                if ("2454".equals(code)) {
                    // All three local histories are now populated with old synthetic sessions.
                    var settings = context.getSharedPreferences(OrionWidget.SETTINGS, Context.MODE_PRIVATE);
                    var previousSettings = settings.getAll();
                    boolean hadMask = previousSettings.containsKey(OrionWidget.PAGE_MASK);
                    boolean hadConsent = previousSettings.containsKey(WidgetSettings.TWSE_PAGE_OPT_IN);
                    Object previousMask = previousSettings.get(OrionWidget.PAGE_MASK);
                    Object previousConsent = previousSettings.get(WidgetSettings.TWSE_PAGE_OPT_IN);
                    // The fixture only changes well-typed or absent preferences.
                    check(!hadMask || previousMask instanceof Integer, "Well-typed prior page mask");
                    check(!hadConsent || previousConsent instanceof Boolean, "Well-typed prior page consent");
                    try {
                        check(settings.edit().putInt(OrionWidget.PAGE_MASK, WidgetStatus.ALL_PAGES)
                                        .putBoolean(WidgetSettings.TWSE_PAGE_OPT_IN, false).commit(),
                                "Select the page without granting consent");
                        runOnMainSync(() -> {
                            View hidden = OrionWidget.views(context, 100009, WidgetStatus.TWSE_PAGE)
                                    .apply(context, new FrameLayout(context));
                            TextView body = hidden.findViewById(R.id.body);
                            check(body != null && body.getText().toString().equals("Volet de collecte masqué."),
                                    "Archive age remains private without explicit widget consent");
                        });
                        check(settings.edit().putBoolean(WidgetSettings.TWSE_PAGE_OPT_IN, true).commit(),
                                "Explicit synthetic consent for the archive widget page");
                        runOnMainSync(() -> {
                            View widget = OrionWidget.views(context, 100009, WidgetStatus.TWSE_PAGE)
                                    .apply(context, new FrameLayout(context));
                            TextView body = widget.findViewById(R.id.body);
                            check(body != null && body.getText().toString().contains("TSMC : 15 · ancien · 2021-01-25")
                                            && body.getText().toString().contains("Hon Hai : 15 · ancien · 2021-01-25")
                                            && body.getText().toString().contains("MediaTek (manuel) : 15 · ancien · 2021-01-25"),
                                    "Archive widget renders the age of all three independent local histories");
                        });
                        var beforeOpen = TwseQuoteActivity.cachePrefs(context).getAll();
                        boolean collectBefore = TwseArchiveRefresh.enabled(context);
                        Activity full = startActivitySync(OrionWidget.openIntent(context, WidgetStatus.TWSE_PAGE)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        try {
                            runOnMainSync(() -> {
                                View screen = full.getWindow().getDecorView();
                                check(containsText(screen, "TSMC : 15 · ancien · 2021-01-25")
                                                && containsText(screen, "Hon Hai : 15 · ancien · 2021-01-25")
                                                && containsText(screen, "MediaTek (manuel) : 15 · ancien · 2021-01-25"),
                                        "Full screen exposes all three retained archive counts from the widget route");
                                var field = (android.widget.EditText) screen.findViewById(R.id.twse_quote_code);
                                var analysis = findButton(screen, "Analyser un historique autorisé pour ce code");
                                check(field != null && field.getText().length() == 0 && !analysis.isEnabled(),
                                        "Widget does not preselect or fetch a quote");
                                check(findButton(screen, "Choisir un titre de Taïwan").performClick()
                                                && findButton(screen, "Archives et collecte").performClick(),
                                        "Open selection and archive controls without changing storage");
                                String[] labels = {"TSMC (2330)", "Hon Hai (2317)", "MediaTek (2454)"};
                                String[] codes = {"2330", "2317", "2454"};
                                for (int index = 0; index < codes.length; index++) {
                                    check(findButton(screen, labels[index]).performClick()
                                                    && codes[index].contentEquals(field.getText()) && analysis.isEnabled()
                                                    && !findButton(screen, "Associer cette clôture à une position locale").isEnabled(),
                                            "Shortcut selects only the local listing without allowing position association");
                                }
                                check(findButton(screen, "Réglages de collecte et du widget") != null,
                                        "Direct route preserves access to collection and widget settings");
                            });
                            var archiveStatusBeforeClock = TwseArchiveRefresh.prefs(context).getAll();
                            runOnMainSync(() -> {
                                TwseQuoteActivity archiveActivity = (TwseQuoteActivity) full;
                                View screen = full.getWindow().getDecorView();
                                Instant fixtureMidnight = Instant.parse("2021-01-24T16:00:00Z");
                                archiveActivity.refreshArchiveClock(fixtureMidnight);
                                check(containsText(screen, "TSMC : 15 · 2021-01-25")
                                                && containsText(screen, "Hon Hai : 15 · 2021-01-25")
                                                && containsText(screen, "MediaTek (manuel) : 15 · 2021-01-25"),
                                        "Open archive screen revalidates all three histories on the fixture date");
                                archiveActivity.refreshArchiveClock(fixtureMidnight.minusSeconds(1));
                                check(containsText(screen, "TSMC : indisponible")
                                                && containsText(screen, "Hon Hai : indisponible")
                                                && containsText(screen, "MediaTek (manuel) : indisponible"),
                                        "Clock rollback masks histories with future sessions");
                                archiveActivity.refreshArchiveClock(Instant.now());
                                check(containsText(screen, "TSMC : 15 · ancien · 2021-01-25")
                                                && containsText(screen, "MediaTek (manuel) : 15 · ancien · 2021-01-25"),
                                        "Corrected clock restores retained history without fetching");
                            });
                            check(beforeOpen.equals(TwseQuoteActivity.cachePrefs(context).getAll())
                                            && archiveStatusBeforeClock.equals(TwseArchiveRefresh.prefs(context).getAll()),
                                    "Clock-only archive rendering does not write history or collection preferences");
                            var localStore = TwseQuoteActivity.cachePrefs(context);
                            String localKey = TwseQuoteActivity.historyKey("2454");
                            String savedLocal = localStore.getString(localKey, "");
                            check(!savedLocal.isEmpty(), "Synthetic third archive present before local refresh");
                            try {
                                check(localStore.edit().remove(localKey).commit(), "Simulate an independent local removal");
                                var afterRemoval = localStore.getAll();
                                waitForIdleSync();
                                runOnMainSync(() -> {
                                    View screen = full.getWindow().getDecorView();
                                    check(containsText(screen, "MediaTek (manuel) : 0")
                                                    && containsText(screen, "TSMC : 15 · ancien")
                                                    && containsText(screen, "Hon Hai : 15 · ancien"),
                                            "Foreground archive view reacts to removal without hiding the others");
                                    check(findButton(screen, "Relire les archives locales (hors connexion)").performClick(),
                                            "Explicit local refresh remains available");
                                });
                                check(afterRemoval.equals(localStore.getAll())
                                                && collectBefore == TwseArchiveRefresh.enabled(context),
                                        "Local refresh does not write archives or enable collection");
                            } finally {
                                check(localStore.edit().putString(localKey, savedLocal).commit(),
                                        "Restore synthetic third archive");
                            }
                            ActivityMonitor researchMonitor = addMonitor(ResearchActivity.class.getName(), null, false);
                            Activity openedResearch = null;
                            try {
                                waitForIdleSync();
                                runOnMainSync(() -> {
                                    View screen = full.getWindow().getDecorView();
                                    check(containsText(screen, "MediaTek (manuel) : 15 · ancien"),
                                            "Foreground view displays the restored archive without a manual refresh");
                                    check(findButton(screen, "Analyser un historique autorisé pour ce code").performClick(),
                                            "Open research for the last selected listing");
                                });
                                openedResearch = waitForMonitorWithTimeout(researchMonitor, 10_000);
                                check(openedResearch instanceof ResearchActivity, "Widget route reaches native research");
                                Activity selectedResearch = openedResearch;
                                runOnMainSync(() -> {
                                    View screen = selectedResearch.getWindow().getDecorView();
                                    check(containsText(screen, "Identité déclarée sélectionnée : XTAI:2454")
                                                    && containsText(screen, "15 / 250")
                                                    && findButton(screen, ResearchActivity.LOCAL_TWSE_LABEL).isEnabled(),
                                            "Native research receives the exact MediaTek listing and usable local history");
                                    check(findButton(screen, ResearchActivity.LOCAL_TWSE_LABEL).performClick(),
                                            "Calculate directly from the selected local archive");
                                });
                                awaitHistoryImport((ResearchActivity) selectedResearch);
                                runOnMainSync(() -> {
                                    View screen = selectedResearch.getWindow().getDecorView();
                                    check(containsText(screen, "XTAI:2454 · TWD")
                                                    && containsText(screen, "Séances : 15")
                                                    && containsText(screen, "RSI 14 / ATR 14")
                                                    && containsText(screen, "Plan indisponible")
                                                    && !containsText(screen, "Backtest historique")
                                                    && !findButton(screen, "Associer la clôture à une position").isEnabled()
                                                    && !findButton(screen, "Afficher le résumé de cette analyse dans le widget").isEnabled(),
                                            "Widget route computes descriptive MediaTek analysis without enabling trading features");
                                });
                            } finally {
                                removeMonitor(researchMonitor);
                                if (openedResearch != null) {
                                    Activity opened = openedResearch;
                                    runOnMainSync(opened::finish);
                                    waitForIdleSync();
                                }
                            }
                            check(beforeOpen.equals(TwseQuoteActivity.cachePrefs(context).getAll())
                                            && collectBefore == TwseArchiveRefresh.enabled(context),
                                    "Opening, selecting and refreshing do not alter archives or collection consent");
                        } finally { runOnMainSync(full::finish); waitForIdleSync(); }
                        var archive = TwseQuoteActivity.cachePrefs(context);
                        String thirdKey = TwseQuoteActivity.historyKey("2454");
                        String retained = archive.getString(thirdKey, "");
                        check(!retained.isEmpty(), "Synthetic MediaTek archive exists");
                        try {
                            check(archive.edit().putString(thirdKey, "invalid").commit(), "Corrupt only third archive");
                            String damaged = OrionWidget.body(context, WidgetStatus.TWSE_PAGE);
                            check(damaged.contains("MediaTek (manuel) : indisponible")
                                            && damaged.contains("TSMC : 15 · ancien")
                                            && damaged.contains("Hon Hai : 15 · ancien"),
                                    "One invalid local history must not hide the other two");
                            check(archive.edit().remove(thirdKey).commit(), "Remove only third archive");
                            check(OrionWidget.body(context, WidgetStatus.TWSE_PAGE).contains("MediaTek (manuel) : 0"),
                                    "No retained MediaTek data is reported as zero sessions, not a quote");
                        } finally {
                            check(archive.edit().putString(thirdKey, retained).commit(), "Restore third synthetic archive");
                        }
                    } finally {
                        var restore = settings.edit();
                        if (hadMask) restore.putInt(OrionWidget.PAGE_MASK, (Integer) previousMask);
                        else restore.remove(OrionWidget.PAGE_MASK);
                        if (hadConsent) restore.putBoolean(WidgetSettings.TWSE_PAGE_OPT_IN, (Boolean) previousConsent);
                        else restore.remove(WidgetSettings.TWSE_PAGE_OPT_IN);
                        check(restore.commit(), "Restore widget page mask and consent");
                    }
                }
                boolean failed = false;
                try {
                    TwseQuoteActivity.writeHistory(context, code, today, () -> new java.io.OutputStream() {
                        @Override public void write(int value) throws java.io.IOException {
                            throw new java.io.IOException("synthetic write failure");
                        }
                    });
                } catch (java.io.IOException expected) { failed = true; }
                check(failed && TwseQuoteActivity.historyStatus(context, code, today).ready(),
                        "A failed output must not erase the local archive");
                ResearchActivity screen = (ResearchActivity) startActivitySync(
                        ResearchActivity.forSelection(context, "XTAI:" + code).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                try {
                    runOnMainSync(() -> {
                        View root = screen.getWindow().getDecorView();
                        var button = findButton(root, ResearchActivity.LOCAL_TWSE_LABEL);
                        check(containsText(root, "15 / 250") && containsText(root, "2021-01-25")
                                && containsText(root, "2020-12-28")
                                && containsText(root, "Dernière séance ancienne"),
                                "Show actual retained dates and age before reading");
                        check(findButton(root, ResearchActivity.EXPORT_TWSE_LABEL).isEnabled(),
                                "A usable local history can be exported");
                        check(button != null && button.isEnabled() && button.performClick(), "Open the saved history locally");
                    });
                    awaitHistoryImport(screen);
                    runOnMainSync(() -> {
                        View root = screen.getWindow().getDecorView();
                        check(containsText(root, "Séances : 15") && containsText(root, "Plan indisponible")
                                && !containsText(root, "Backtest historique")
                                && !findButton(root, "Associer la clôture à une position").isEnabled()
                                && !findButton(root, "Afficher le résumé de cette analyse dans le widget").isEnabled(),
                                "Local history opens the descriptive analysis without enabling trading features");
                        check(findButton(root, ResearchActivity.LOCAL_TWSE_LABEL).isEnabled(),
                                "Local import can be repeated after completion");
                    });
                    // Simulate another screen deleting local data: the stale enabled
                    // button must not launch an import on the next tap.
                    if (code.equals("2454")) {
                        byte[] independent = exported.toByteArray();
                        var retainedStore = TwseQuoteActivity.cachePrefs(context);
                        String retainedKey = TwseQuoteActivity.historyKey(code);
                        String retainedBeforeErase = retainedStore.getString(retainedKey, "");
                        check(!retainedBeforeErase.isEmpty(), "Synthetic retained history before erasure");
                        runOnMainSync(() -> findButton(screen.getWindow().getDecorView(), ResearchActivity.AUDIT_LABEL).performClick());
                        check(TwseQuoteActivity.clearCache(context), "Erase retained data while screen is open");
                        waitForIdleSync();
                        runOnMainSync(() -> {
                            View root = screen.getWindow().getDecorView();
                            var button = findButton(root, ResearchActivity.LOCAL_TWSE_LABEL);
                            button.performClick();
                            check(!button.isEnabled() && containsText(root, "0 / 250")
                                            && !findButton(root, ResearchActivity.EXPORT_TWSE_LABEL).isEnabled(),
                                    "Refresh readiness on tap after another screen clears the cache");
                            check(!containsText(root, "RSI 14 / ATR 14")
                                            && !containsText(root, "Séances : 15")
                                            && containsText(root, "Analyse locale masquée")
                                            && !findButton(root, "Associer la clôture à une position").isEnabled()
                                            && !findButton(root, "Afficher le résumé de cette analyse dans le widget").isEnabled(),
                                    "Erasure also invalidates the displayed analysis and audit");
                            screen.readHistory(() -> new java.io.ByteArrayInputStream(independent), null);
                        });
                        awaitHistoryImport(screen);
                        check(TwseQuoteActivity.clearCache(context), "Erase cache again after a separate synthetic file import");
                        waitForIdleSync();
                        runOnMainSync(() -> {
                            View root = screen.getWindow().getDecorView();
                            check(containsText(root, "RSI 14 / ATR 14") && containsText(root, "Séances : 15"),
                                    "An independently imported document is not revoked by erasing the TWSE cache");
                        });

                        // A stalled local read may ignore interruption and finish after an erase.
                        // Restore only the synthetic archive to exercise that race, then erase it again.
                        check(retainedStore.edit().putString(retainedKey, retainedBeforeErase).commit(),
                                "Restore synthetic cache for in-flight erasure test");
                        StalledHistory stalled = new StalledHistory(independent);
                        try {
                            long revision = TwseQuoteActivity.manualReadRevision();
                            runOnMainSync(() -> screen.readHistory(() -> stalled, null, 15_000, revision));
                            check(stalled.started.await(5, java.util.concurrent.TimeUnit.SECONDS),
                                    "Local history read started before erase");
                            check(TwseQuoteActivity.clearCache(context), "Erase while a local history read is blocked");
                            waitForIdleSync();
                            awaitHistoryImport(screen);
                            runOnMainSync(() -> {
                                View root = screen.getWindow().getDecorView();
                                check(containsText(root, "Analyse locale masquée")
                                                && !containsText(root, "RSI 14 / ATR 14")
                                                && !findButton(root, ResearchActivity.LOCAL_TWSE_LABEL).isEnabled()
                                                && screen.showShareConfirmation() == null,
                                        "Erasure releases the UI without exposing the abandoned local result");
                                screen.readHistory(() -> new ByteArrayInputStream(independent), null);
                            });
                            awaitHistoryImport(screen);
                            stalled.release.countDown();
                            check(stalled.closed.await(5, java.util.concurrent.TimeUnit.SECONDS),
                                    "Abandoned local stream closed after release");
                            SystemClock.sleep(150);
                            waitForIdleSync();
                            runOnMainSync(() -> {
                                View root = screen.getWindow().getDecorView();
                                check(containsText(root, "RSI 14 / ATR 14")
                                                && containsText(root, "Séances : 15")
                                                && !containsText(root, "Analyse locale masquée"),
                                        "Late erased read cannot overwrite independent import");
                            });
                            check(retainedStore.getAll().isEmpty(), "Late local read cannot repopulate erased cache");
                        } finally { stalled.release.countDown(); }

                        // An old picker consent must not export even a newly restored archive.
                        long revoked = TwseQuoteActivity.manualReadRevision();
                        check(TwseQuoteActivity.clearCache(context), "Revoke export lease");
                        check(retainedStore.edit().putString(retainedKey, retainedBeforeErase).commit(),
                                "Restore synthetic history after export revocation");
                        boolean staleRefused = false;
                        try {
                            TwseQuoteActivity.writeHistory(context, code, today, () -> {
                                throw new AssertionError("Revoked export must not open destination");
                            }, revoked);
                        } catch (java.io.IOException expected) { staleRefused = true; }
                        check(staleRefused, "Revoked export refused despite restored archive");

                        // A file provider may block in open until after an erase.
                        var erasedOutput = new java.io.ByteArrayOutputStream();
                        boolean duringOpenRefused = false;
                        try {
                            TwseQuoteActivity.writeHistory(context, code, today, () -> {
                                check(TwseQuoteActivity.clearCache(context), "Erase during destination open");
                                return erasedOutput;
                            }, TwseQuoteActivity.manualReadRevision());
                        } catch (java.io.IOException expected) { duringOpenRefused = true; }
                        check(duringOpenRefused && erasedOutput.size() == 0,
                                "Erasure while opening destination prevents writing captured bytes");
                    }
                } finally { runOnMainSync(screen::finish); }
            }
        } finally { check(TwseQuoteActivity.clearCache(context), "Erase all local histories"); }
        boolean refusedExport = false;
        try {
            TwseQuoteActivity.writeHistory(context, "2330", today, () -> {
                throw new AssertionError("Invalid history must be rejected before opening output");
            });
        } catch (java.io.IOException expected) { refusedExport = true; }
        check(refusedExport, "Erased history cannot be exported");
        try (var stream = TwseQuoteActivity.historyInput(context, "2330", today)) {
            boolean refused = false;
            try { PriceHistory.read(stream, today); }
            catch (JSONException | IllegalArgumentException expected) { refused = true; }
            check(refused, "Erased history cannot be analyzed");
        }
    }

    private void checkManualTwseEraseLease() {
        Context context = getTargetContext();
        LocalDate today = TwseDailyQuote.marketDate(Instant.now());
        var quote = new TwseDailyQuote("2330", today, new BigDecimal("10"),
                new BigDecimal("12"), new BigDecimal("9"), new BigDecimal("11"));
        String hash = hexFixture('a');
        var online = new TwseQuoteActivity.Fetched(quote, hash, quote.display(today, hash));
        try {
            check(TwseQuoteActivity.clearCache(context), "Reset manual erase test");
            long oldLease = TwseQuoteActivity.manualReadRevision();
            check(TwseQuoteActivity.manualReadCurrent(oldLease), "Manual read begins with current lease");
            check(TwseQuoteActivity.clearCache(context), "Erase while manual response is pending");
            check(!TwseQuoteActivity.manualReadCurrent(oldLease), "Erase revokes manual read lease");
            var late = TwseQuoteActivity.withLocalCache(context, "2330", online, today, oldLease);
            check(late.quote() == null && late.text().contains("Lecture annulée")
                    && TwseQuoteActivity.cachePrefs(context).getAll().isEmpty(),
                    "Late manual response neither restores data nor allows association");

            long freshLease = TwseQuoteActivity.manualReadRevision();
            check(TwseQuoteActivity.withLocalCache(context, "2330", online, today, freshLease).quote() != null
                    && TwseQuoteActivity.cacheText(context, "2330", today).contains(hash),
                    "A new explicit read may retain a valid primary response");
            var before = TwseQuoteActivity.cachePrefs(context).getAll();
            var unavailable = new TwseQuoteActivity.Fetched(null, "", "Source indisponible");
            var staleFailure = TwseQuoteActivity.withLocalCache(context, "2330", unavailable, today, oldLease);
            check(staleFailure.quote() == null && !staleFailure.text().contains(hash)
                    && TwseQuoteActivity.cachePrefs(context).getAll().equals(before),
                    "Revoked request cannot expose or change a newer cache");
        } finally { check(TwseQuoteActivity.clearCache(context), "Clean manual erase fixture"); }
    }

    private void checkTwseQuoteCache() {
        Context context = getTargetContext();
        var store = TwseQuoteActivity.cachePrefs(context);
        check(TwseQuoteActivity.clearCache(context), "Clear synthetic TWSE cache");
        LocalDate today = TwseDailyQuote.marketDate(Instant.now());
        var quote = new TwseDailyQuote("2330", today, new BigDecimal("10"),
                new BigDecimal("12"), new BigDecimal("9"), new BigDecimal("11"));
        String hash = hexFixture('a');
        var online = new TwseQuoteActivity.Fetched(quote, hash, quote.display(today, hash));
        try {
            check(TwseQuoteActivity.withLocalCache(context, "2330", online, today).quote() != null,
                    "Primary reading remains associable under existing rules");
            var unavailable = new TwseQuoteActivity.Fetched(null, "", "Source indisponible");
            var retained = TwseQuoteActivity.withLocalCache(context, "2330", unavailable, today);
            check(retained.quote() == null && retained.text().contains("Source indisponible")
                    && retained.text().contains("lecture seule") && retained.text().contains(hash),
                    "Outage keeps a descriptive cache with original provenance");
            check(TwseQuoteActivity.withLocalCache(context, "2317", unavailable, today).text().equals(unavailable.text()),
                    "No cross-listing substitution");
            var old = new TwseDailyQuote("2330", today.minusDays(1), quote.open(), quote.high(), quote.low(), quote.close());
            var older = new TwseQuoteActivity.Fetched(old, hash, old.display(today, hash));
            check(TwseQuoteActivity.withLocalCache(context, "2330", older, today).quote() == null
                    && TwseQuoteActivity.cacheText(context, "2330", today).contains(today.toString()),
                    "An older export does not replace the retained session");
            check(TwseQuoteActivity.cacheText(context, "2330", today.minusDays(1)).isEmpty(),
                    "A future cache is not displayed after a clock correction");
            Activity routed = startActivitySync(TwseQuoteActivity.forRegistrySelection(context, "XTAI:2330")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            try {
                runOnMainSync(() -> {
                    View screen = routed.getWindow().getDecorView();
                    findButton(screen, "Voir la dernière clôture conservée").performClick();
                    check(containsText(screen, "lecture seule") && containsText(screen, hash)
                            && !findButton(screen, "Associer cette clôture à une position locale").isEnabled(),
                            "Cached quote is read-only on the native screen");
                });
                check(TwseQuoteActivity.clearCache(context), "Erase from another local operation while quote is visible");
                waitForIdleSync();
                runOnMainSync(() -> {
                    View screen = routed.getWindow().getDecorView();
                    check(!containsText(screen, hash) && containsText(screen, "Clôture masquée")
                                    && !findButton(screen, "Associer cette clôture à une position locale").isEnabled(),
                            "Erasure invalidates the displayed cached quote without a manual refresh");
                });
                check(TwseQuoteActivity.withLocalCache(context, "2330", online, today).quote() != null,
                        "A new explicit synthetic read may refill the cache");
                waitForIdleSync();
                runOnMainSync(() -> {
                    View screen = routed.getWindow().getDecorView();
                    check(!containsText(screen, hash), "Refill does not silently redisplay the erased read");
                    check(findButton(screen, "Voir la dernière clôture conservée").performClick()
                                    && containsText(screen, hash), "An explicit local read displays the new cache");
                    var field = (android.widget.EditText) screen.findViewById(R.id.twse_quote_code);
                    field.setText("2317");
                    check(!containsText(screen, hash), "Editing the code removes the old result");
                    findButton(screen, "Voir la dernière clôture conservée").performClick();
                    check(containsText(screen, "Aucune copie locale exploitable"), "Other listing has no cache");
                    findButton(screen, "Effacer les clôtures conservées").performClick();
                    check(containsText(screen, "Clôtures conservées effacées."), "Explicit cache erasure");
                });
            } finally { runOnMainSync(routed::finish); }
            check(store.getAll().isEmpty(), "Erasure removed the entire dedicated store");
            check(store.edit().putInt("2330", 42).commit(), "Inject a corrupt cache");
            check(TwseQuoteActivity.cacheText(context, "2330", today).isEmpty()
                    && TwseQuoteActivity.withLocalCache(context, "2330", online, today).quote() != null
                    && TwseQuoteActivity.cacheText(context, "2330", today).contains(hash),
                    "Corrupt cache is ignored and a valid response restores it");
        } finally { TwseQuoteActivity.clearCache(context); }
    }

    private static String hexFixture(char digit) {
        char[] chars = new char[64];
        java.util.Arrays.fill(chars, digit);
        return new String(chars);
    }

    private static java.time.Instant atNoonUtc(LocalDate day) {
        return day.atTime(12, 0).toInstant(java.time.ZoneOffset.UTC);
    }

    private static void upgradeCheck(Context context, String phase, String expectedVersion) throws Exception {
        int installedVersion = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionCode;
        check(Integer.toString(installedVersion).equals(expectedVersion), "Installed version equals CI fixture");
        PositionBook.Asset asset = new PositionBook.Asset("TEST:UPGRADE", "EUR");
        PositionBook.Quote quote = new PositionBook.Quote(new BigDecimal("101.25"),
                LocalDate.of(2026, 12, 14), "Synthetic upgrade fixture", hexFixture('b'));
        PositionBook.Position value = new PositionBook.Position(asset, new BigDecimal("3"),
                new BigDecimal("100"), new BigDecimal("90"), new BigDecimal("120"), quote);
        PositionBook book = new PositionBook(context);
        android.content.SharedPreferences widget = context.getSharedPreferences(OrionWidget.SETTINGS, Context.MODE_PRIVATE);
        final int enabledPages = (1 << 1) | (1 << 3);
        if ("seed".equals(phase)) {
            check(book.get(asset.key()) == null, "Synthetic position initially absent");
            check(book.save(value), "Save synthetic position before upgrade");
            check(widget.edit().putInt(OrionWidget.PAGE_MASK, enabledPages)
                    .putBoolean(OrionWidget.PORTFOLIO_VISIBLE, true).commit(), "Save widget settings before upgrade");
        } else if ("verify".equals(phase)) {
            try {
                check(value.equals(book.get(asset.key())), "Position and original quote survive upgrade");
                check(widget.getInt(OrionWidget.PAGE_MASK, 0) == enabledPages
                        && widget.getBoolean(OrionWidget.PORTFOLIO_VISIBLE, false), "Widget preferences survive upgrade");
                String summary = OrionWidget.body(context, 1);
                check(summary.contains("1 positions locales") && !summary.contains("TEST:UPGRADE")
                        && !summary.contains("101.25"), "Restored widget summary remains aggregate-only");
            } finally {
                book.remove(asset.key());
                widget.edit().remove(OrionWidget.PAGE_MASK).remove(OrionWidget.PORTFOLIO_VISIBLE).commit();
            }
        } else throw new IllegalArgumentException("Invalid CI upgrade phase");
    }

    private static android.widget.EditText radarSearchField(View root) {
        if (root instanceof android.widget.EditText field) return field;
        if (root instanceof android.view.ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                android.widget.EditText field = radarSearchField(group.getChildAt(i));
                if (field != null) return field;
            }
        }
        return null;
    }

    private void checkRadarHeadlines() throws Exception {
        Context context = getTargetContext();
        var store = context.getSharedPreferences(OrionWidget.CACHE, Context.MODE_PRIVATE);
        Instant now = Instant.now();
        Instant first = now.minusSeconds(7200);
        Instant second = now.minusSeconds(3600);
        Activity screen = null;
        try {
            JSONObject healthy = healthBulletin(first, "{\"Fixture\":{\"ok\":true}}")
                    .put("checked_at", first.toString().replace("Z", "+00:00"));
            org.json.JSONArray items = new org.json.JSONArray();
            // Match the full producer contract and put the freshest items last on the wire.
            for (int i = 499; i >= 0; i--) {
                items.put(new JSONObject().put("id", "fixture-" + i)
                        .put("title", "Synthetic radar title " + i)
                        .put("source", "Fixture")
                        .put("published", first.minusSeconds(i).toString().replace("Z", "+00:00"))
                        .put("url", i == 0 ? "https://example.org/news" : "javascript:alert(1)")
                        .put("summary", "NOT_CACHED_FIXTURE_BODY"));
            }
            healthy.put("items", items);
            // Exercise the real producer's offset timestamps through the native screen.
            healthy.put("tpex_coverage", new JSONObject().put("ok", true)
                    .put("url", "https://data.gov.tw/en/datasets/18418")
                    .put("license", "https://data.gov.tw/en/license")
                    .put("edition_date", first.atZone(java.time.ZoneId.of("Asia/Taipei")).toLocalDate().toString())
                    .put("last_ok_at", first.toString().replace("Z", "+00:00"))
                    .put("distinct_issuer_codes", 4));
            RadarHealth.accept(store, healthy, now, () -> true);
            RadarHeadlines.accept(store, healthy, now, () -> true);
            var baseline = RadarHeadlines.cached(store.getAll(), now);
            check(first.toString().equals(store.getString("radar_date", "")),
                    "Python offset normalized in health cache");
            check(baseline != null && baseline.checked().equals(first) && baseline.headlines().size() == 500
                    && baseline.headlines().get(0).id().equals("fixture-0")
                    && baseline.headlines().get(0).link() != null
                    && baseline.headlines().get(1).link() == null, "Bounded sorted safe radar copy");
            String widgetHealthy = OrionWidget.body(context, 0, store.getAll(), now);
            check(widgetHealthy.contains("Titres en cache : 500")
                    && widgetHealthy.contains("Fixture · Synthetic radar title 0")
                    && widgetHealthy.contains("Publié : " + first)
                    && !widgetHealthy.contains("NOT_CACHED_FIXTURE_BODY")
                    && !widgetHealthy.contains("https://")
                    && !widgetHealthy.contains("copie antérieure")
                    && !widgetHealthy.contains("couverture non confirmée")
                    && widgetHealthy.contains("TPEx : accessible au contrôle"),
                    "Widget reports dated public titles and separate descriptive coverage from the validated cache");
            var sourceAvailability = RadarHealth.headlineSources(store.getAll(), first, now);
            check(Boolean.TRUE.equals(sourceAvailability.get("Fixture"))
                    && RadarHealth.headlineSourceNotice(sourceAvailability, "Unknown").contains("non confirmé"),
                    "Per-headline source availability is declared and unknown sources stay unknown");
            check(RadarHealth.headlineSources(store.getAll(), first.minusSeconds(1), now).isEmpty()
                    && RadarHealth.headlineSources(store.getAll(), first.plusSeconds(1), now).isEmpty(),
                    "A fresh source control cannot confirm an earlier or later headline bulletin");
            var atLimit = first.plusSeconds(10800);
            var expired = atLimit.plusSeconds(1);
            check(Boolean.TRUE.equals(RadarHealth.headlineSources(store.getAll(), first, atLimit).get("Fixture")),
                    "Source control remains valid exactly at the freshness boundary");
            check(RadarHealth.headlineSources(store.getAll(), first, expired).isEmpty(),
                    "Expired source control cannot confirm current availability");
            String staleWidget = OrionWidget.body(context, 0, store.getAll(), expired);
            check(staleWidget.contains("couverture non confirmée")
                    && staleWidget.contains("État de la source non confirmé")
                    && staleWidget.contains("Copie : Périmé")
                    && staleWidget.contains("Synthetic radar title 0"),
                    "Expired control keeps dated titles visible without confirming source availability");
            check(RadarHealth.details(store.getAll().get("radar_sources"),
                    store.getAll().get("radar_date"), expired).contains("accessible au contrôle"),
                    "Dated historical source details remain available");
            var partialHealth = new java.util.HashMap<String, Object>(store.getAll());
            partialHealth.put("radar_sources", RadarHealth.snapshot(
                    new JSONObject("{\"Fixture\":{\"ok\":false},\"Other\":{\"ok\":true}}"), first));
            partialHealth.put("radar_total", 2);
            String partialSourceWidget = OrionWidget.body(context, 0, partialHealth, now);
            check(partialSourceWidget.contains("1/2 sources")
                    && partialSourceWidget.contains("Source en échec au dernier contrôle")
                    && partialSourceWidget.contains("Synthetic radar title 0"),
                    "Partial coverage does not hide the failed source of retained widget headlines");
            partialHealth.put("radar_ok", 2);
            String contradictoryWidget = OrionWidget.body(context, 0, partialHealth, now);
            check(RadarHealth.headlineSources(partialHealth, first, now).isEmpty()
                    && contradictoryWidget.contains("État de la source non confirmé")
                    && contradictoryWidget.contains("couverture non confirmée")
                    && contradictoryWidget.contains("Synthetic radar title 0"),
                    "Inconsistent aggregate and detail never confirm source or overall headline coverage");
            var missingDetail = new java.util.HashMap<String, Object>(store.getAll());
            missingDetail.remove("radar_sources");
            check(OrionWidget.body(context, 0, missingDetail, now).contains("couverture non confirmée"),
                    "Matching dates and valid counters cannot replace missing source detail");
            partialHealth.put("radar_ok", 1);
            partialHealth.put("radar_sources", "[{\"name\":\"Fixture\",\"ok\":false},{\"name\":\"Fixture\",\"ok\":true}]");
            check(RadarHealth.headlineSources(partialHealth, first, now).isEmpty()
                    && OrionWidget.body(context, 0, partialHealth, now).contains("couverture non confirmée"),
                    "Ambiguous normalized source identities cannot confirm headline coverage");
            // Correct counters and control timestamp alone cannot validate a corrupt success date.
            var badDateHealth = new java.util.HashMap<String, Object>(store.getAll());
            for (Object bad : new Object[]{JSONObject.NULL, 42, "", "invalid",
                    first.minusSeconds(1).toString(), first.plusSeconds(1).toString()}) {
                JSONArray broken = new JSONArray((String) store.getAll().get("radar_sources"));
                for (int i = 0; i < broken.length(); i++) {
                    JSONObject row = broken.getJSONObject(i);
                    if ("Fixture".equals(row.getString("name"))) row.put("last", bad);
                }
                badDateHealth.put("radar_sources", broken.toString());
                String badDateWidget = OrionWidget.body(context, 0, badDateHealth, now);
                check(RadarHealth.headlineSources(badDateHealth, first, now).isEmpty()
                        && badDateWidget.contains("couverture non confirmée")
                        && badDateWidget.contains("Synthetic radar title 0")
                        && RadarHealth.details(broken.toString(), first.toString(), now).contains("illisible"),
                        "Corrupt success date cannot confirm a source; dated titles remain visible");
            }
            check(RadarHealth.headlineSources(store.getAll(), first, first.minusSeconds(301)).isEmpty(),
                    "Future source control cannot establish availability");
            var inconsistentHealth = new java.util.HashMap<String, Object>(store.getAll());
            inconsistentHealth.put("radar_ok", 0);
            String sameDateOutage = OrionWidget.body(context, 0, inconsistentHealth, now);
            check(sameDateOutage.contains("Aucune source") && sameDateOutage.contains("couverture non confirmée")
                    && sameDateOutage.contains("Synthetic radar title 0"), "Same-date outage does not confirm retained headline coverage");
            inconsistentHealth.put("radar_total", "invalid");
            String corruptCoverage = OrionWidget.body(context, 0, inconsistentHealth, now);
            check(corruptCoverage.contains("Couverture du radar illisible")
                    && corruptCoverage.contains("couverture non confirmée")
                    && corruptCoverage.contains("Synthetic radar title 0"), "Corrupt counters keep dated titles without confirming coverage");
            String saved = store.getString(RadarHeadlines.KEY, "");
            check(!saved.contains("NOT_CACHED_FIXTURE_BODY") && !saved.contains("javascript:"),
                    "Only permitted headline fields retained locally");
            // Use the same injected entry point as the autonomous JobService; no live network.
            var priorRadar = store.getAll();
            check(priorRadar.get(RadarHeadlines.RECEIVED) instanceof String,
                    "Accepted headlines record their own device receipt");
            var legacyReceipt = new java.util.HashMap<String, Object>(priorRadar);
            legacyReceipt.remove(RadarHeadlines.RECEIVED);
            check(RadarHeadlines.reception(legacyReceipt, now).contains("inconnue"),
                    "Legacy headline receipt must not be inferred from health or publication");
            legacyReceipt.put(RadarHeadlines.RECEIVED, now.plusSeconds(1).toString());
            check(RadarHeadlines.reception(legacyReceipt, now).contains("inconnue"),
                    "Future local headline receipt is not evidence");
            PublicFeedJob.refreshRadar(store, () -> { throw new java.io.IOException("offline fixture"); },
                    () -> now, () -> true);
            check("fetch".equals(store.getAll().get("radar_error"))
                    && "fetch".equals(store.getAll().get(RadarHeadlines.ERROR))
                    && RadarAttempt.summary(store.getAll(), now).contains("transport ou contrôle en échec")
                    && saved.equals(store.getString(RadarHeadlines.KEY, ""))
                    && priorRadar.get("radar_date").equals(store.getAll().get("radar_date"))
                    && priorRadar.get("radar_received_at").equals(store.getAll().get("radar_received_at"))
                    && priorRadar.get(RadarHeadlines.RECEIVED).equals(store.getAll().get(RadarHeadlines.RECEIVED))
                    && priorRadar.get("radar_sources").equals(store.getAll().get("radar_sources")),
                    "Transport failure marks both stages and retains both valid caches");
            check(OrionWidget.body(context, 0, store.getAll(), now).contains("actualisation en échec")
                    && OrionWidget.body(context, 0, store.getAll(), now).contains("Synthetic radar title 0"),
                    "Offline refresh failure remains visible with cached title");
            PublicFeedJob.refreshRadar(store, () -> healthy, () -> now, () -> true);
            check(!store.contains("radar_error") && !store.contains(RadarHeadlines.ERROR)
                    && saved.equals(store.getString(RadarHeadlines.KEY, "")),
                    "Valid retry clears both diagnostics and retains the valid bulletin");
            PublicFeedJob.refreshRadar(store, () -> new JSONObject().put("checked_at", first.toString()),
                    () -> now, () -> true);
            check(store.contains("radar_error") && store.contains(RadarHeadlines.ERROR)
                    && saved.equals(store.getString(RadarHeadlines.KEY, ""))
                    && priorRadar.get("radar_sources").equals(store.getAll().get("radar_sources")),
                    "Invalid upstream health marks both stages and preserves the cache");
            JSONObject invalidContent = new JSONObject(healthy.toString()).put("items", "invalid");
            var priorTitleReceipt = store.getAll().get(RadarHeadlines.RECEIVED);
            Instant healthOnly = now.plusSeconds(30);
            PublicFeedJob.refreshRadar(store, () -> invalidContent, () -> healthOnly, () -> true);
            check(!store.contains("radar_error") && store.contains(RadarHeadlines.ERROR)
                    && RadarAttempt.summary(store.getAll(), healthOnly).contains("contenu refusé")
                    && healthOnly.toString().equals(store.getAll().get("radar_received_at"))
                    && priorTitleReceipt.equals(store.getAll().get(RadarHeadlines.RECEIVED))
                    && saved.equals(store.getString(RadarHeadlines.KEY, "")),
                    "Valid health with invalid content clears only the health diagnostic");
            var beforeCancellation = store.getAll();
            java.util.concurrent.atomic.AtomicBoolean stillCurrent = new java.util.concurrent.atomic.AtomicBoolean(true);
            PublicFeedJob.refreshRadar(store, () -> {
                stillCurrent.set(false);
                throw new java.io.IOException("cancelled fixture");
            }, () -> now, stillCurrent::get);
            check(beforeCancellation.equals(store.getAll()), "Cancelled refresh cannot modify diagnostics or caches");
            PublicFeedJob.refreshRadar(store, () -> healthy, () -> now, () -> true);
            check(!store.contains("radar_error") && !store.contains(RadarHeadlines.ERROR)
                    && saved.equals(store.getString(RadarHeadlines.KEY, "")),
                    "Independent content failure recovers on the next valid job");
            Instant delayed = now.plusSeconds(7200);
            PublicFeedJob.refreshRadar(store, () -> healthy, () -> delayed, () -> true);
            var delayedCache = store.getAll();
            check(first.toString().equals(delayedCache.get("radar_date"))
                    && delayed.toString().equals(delayedCache.get("radar_received_at"))
                    && delayed.toString().equals(delayedCache.get(RadarHeadlines.RECEIVED))
                    && RadarHeadlines.reception(delayedCache, delayed).contains("copie périmée malgré réception")
                    && !WidgetStatus.radarControlFresh(first, delayed)
                    && OrionWidget.body(context, 0, delayedCache, delayed)
                            .contains("bulletin périmé malgré réception"),
                    "Repeated old hosted bulletin records local receipt but remains stale in widget");
            PublicFeedJob.refreshRadar(store, () -> { throw new java.io.IOException("offline fixture"); },
                    () -> delayed.plusSeconds(60), () -> true);
            check(delayed.toString().equals(store.getAll().get("radar_received_at"))
                    && delayed.toString().equals(store.getAll().get(RadarHeadlines.RECEIVED))
                    && first.toString().equals(store.getAll().get("radar_date")),
                    "Failed refresh preserves both hosted and local timestamps");
            PublicFeedJob.refreshRadar(store, () -> healthy, () -> delayed.plusSeconds(120), () -> true);
            check(delayed.plusSeconds(120).toString().equals(store.getAll().get("radar_received_at"))
                    && delayed.plusSeconds(120).toString().equals(store.getAll().get(RadarHeadlines.RECEIVED))
                    && first.toString().equals(store.getAll().get("radar_date"))
                    && !store.contains("radar_error"),
                    "Recovery accepts old public snapshot without renewing hosted control");
            String attempts = RadarAttempt.summary(store.getAll(), delayed.plusSeconds(120));
            check(attempts.contains("contenu accepté") && attempts.contains("60 s")
                    && !RadarAttempt.summary(store.getAll(), delayed).contains("60 s"),
                    "Local completed attempts measure their own interval, including a failed attempt; future evidence rejected");
            var invalidAttempt = new java.util.HashMap<String, Object>(store.getAll());
            invalidAttempt.put(RadarAttempt.PREVIOUS, "invalid");
            check(!RadarAttempt.summary(invalidAttempt, delayed.plusSeconds(120)).contains("60 s"),
                    "Malformed previous attempt cannot establish device cadence");
            // A total hosted outage can arrive successfully without accepting any titles.
            Instant outageReceipt = delayed.plusSeconds(180);
            JSONObject noSources = healthBulletin(first, "{\"Fixture\":{\"ok\":false}}")
                    .put("items", new JSONArray());
            check(!PublicFeedJob.refreshRadar(store, () -> noSources, () -> outageReceipt, () -> true)
                    && RadarAttempt.summary(store.getAll(), outageReceipt).contains("aucun contenu accepté")
                    && delayed.plusSeconds(120).toString().equals(store.getAll().get(RadarHeadlines.RECEIVED))
                    && saved.equals(store.getString(RadarHeadlines.KEY, "")),
                    "Total source outage records local attempt without renewing title receipt or accepting content");
            PublicFeedJob.refreshRadar(store, () -> healthy, () -> delayed.plusSeconds(240), () -> true);
            check(RadarAttempt.summary(store.getAll(), delayed.plusSeconds(240)).contains("contenu accepté"),
                    "Local attempt outcome recovers on the next valid cycle");
            // Restore the original fixture clock and accepted source state before direct parser checks.
            PublicFeedJob.refreshRadar(store, () -> healthy, () -> now, () -> true);
            check(!RadarAttempt.summary(store.getAll(), now).contains("60 s"),
                    "A backwards device clock resets the measured interval");
            // A repeated link identity is only safe if the normalized visible fields agree.
            JSONObject originalFirst = items.getJSONObject(0);
            JSONObject repeated = new JSONObject(items.getJSONObject(499).toString());
            items.put(0, repeated);
            RadarHeadlines.accept(store, healthy, now, () -> true);
            var deduplicated = RadarHeadlines.cached(store.getAll(), now);
            check(deduplicated != null && deduplicated.headlines().size() == 499
                    && deduplicated.headlines().get(0).id().equals("fixture-0"),
                    "Identical normalized radar copies deduplicated");
            String deduplicatedSaved = store.getString(RadarHeadlines.KEY, "");
            String[][] conflicts = {
                    {"source", "Other source"}, {"title", "Conflicting title"},
                    {"published", first.minusSeconds(1).toString()},
                    {"url", "https://example.org/other"}
            };
            for (String[] conflict : conflicts) {
                JSONObject conflicting = new JSONObject(repeated.toString()).put(conflict[0], conflict[1]);
                items.put(0, conflicting);
                boolean conflictRejected = false;
                try { RadarHeadlines.accept(store, healthy, now, () -> true); }
                catch (JSONException | RuntimeException expected) { conflictRejected = true; }
                check(conflictRejected && deduplicatedSaved.equals(store.getString(RadarHeadlines.KEY, ""))
                        && store.getInt("radar_ok", 0) == 1,
                        "Conflicting radar identity preserves last valid titles and health: " + conflict[0]);
            }
            items.put(0, originalFirst);
            RadarHeadlines.accept(store, healthy, now, () -> true);
            check(saved.equals(store.getString(RadarHeadlines.KEY, "")),
                    "Complete valid radar recovers after conflicting identities");
            items.put(new JSONObject().put("id", "fixture-extra")
                    .put("title", "Extra synthetic title").put("source", "Fixture")
                    .put("published", first.minusSeconds(500).toString()));
            boolean oversizedRejected = false;
            try { RadarHeadlines.accept(store, healthy, now, () -> true); }
            catch (JSONException | RuntimeException expected) { oversizedRejected = true; }
            check(oversizedRejected && saved.equals(store.getString(RadarHeadlines.KEY, "")),
                    "501 wire entries rejected without replacing the bounded cache");
            items.remove(500);
            JSONObject oldest = items.getJSONObject(0);
            oldest.put("published", first.plusSeconds(1).toString());
            boolean invalidTailRejected = false;
            try { RadarHeadlines.accept(store, healthy, now, () -> true); }
            catch (JSONException | RuntimeException expected) { invalidTailRejected = true; }
            check(invalidTailRejected && saved.equals(store.getString(RadarHeadlines.KEY, "")),
                    "Full wire list validated before replacing the cache");
            oldest.put("published", first.minusSeconds(499).toString());
            // A valid but very large synthetic payload must retain a newest prefix under the cache cap.
            StringBuilder longUrlBuilder = new StringBuilder("https://example.org/");
            for (int i = 0; i < 1900; i++) longUrlBuilder.append('a');
            String longUrl = longUrlBuilder.toString();
            for (int i = 0; i < items.length(); i++) items.getJSONObject(i).put("url", longUrl);
            RadarHeadlines.accept(store, healthy, now, () -> true);
            var bounded = RadarHeadlines.cached(store.getAll(), now);
            check(bounded != null && bounded.headlines().size() >= 50 && bounded.headlines().size() < 500
                    && bounded.headlines().get(0).id().equals("fixture-0")
                    && store.getString(RadarHeadlines.KEY, "").length() <= 524288,
                    "Large radar retains newest searchable prefix within original cache ceiling");
            for (int i = 0; i < items.length(); i++) items.getJSONObject(i).put("url",
                    i == 499 ? "https://example.org/news" : "javascript:alert(1)");
            RadarHeadlines.accept(store, healthy, now, () -> true);
            check(saved.equals(store.getString(RadarHeadlines.KEY, "")), "Normal radar cache restored after size-bound fixture");
            JSONObject outage = healthBulletin(second, "{\"Fixture\":{\"ok\":false}}")
                    .put("items", new org.json.JSONArray());
            RadarHealth.accept(store, outage, now, () -> true);
            RadarHeadlines.accept(store, outage, now, () -> true);
            check(saved.equals(store.getString(RadarHeadlines.KEY, "")),
                    "Total outage retains older dated headline copy");
            String widgetOutage = OrionWidget.body(context, 0, store.getAll(), now.plusSeconds(7200));
            check(widgetOutage.contains("Aucune source") && widgetOutage.contains("copie antérieure")
                    && widgetOutage.contains("Copie : Périmé")
                    && widgetOutage.contains("Synthetic radar title 0"), "Widget distinguishes retained stale titles from outage");
            JSONObject malformed = healthBulletin(now, "{\"Fixture\":{\"ok\":true}}")
                    .put("items", new org.json.JSONArray().put(new JSONObject().put("id", "broken")));
            RadarHealth.accept(store, malformed, now, () -> true);
            boolean rejected = false;
            try { RadarHeadlines.accept(store, malformed, now, () -> true); }
            catch (JSONException | RuntimeException expected) { rejected = true; }
            check(rejected && saved.equals(store.getString(RadarHeadlines.KEY, ""))
                    && store.getInt("radar_ok", 0) == 1, "Malformed content does not discard health or prior copy");
            store.edit().putString(RadarHeadlines.ERROR, "fetch").commit();
            String widgetFailed = OrionWidget.body(context, 0, store.getAll(), now);
            check(widgetFailed.contains("1/1 sources") && widgetFailed.contains("actualisation en échec")
                    && widgetFailed.contains("copie antérieure")
                    && widgetFailed.contains("État de la source non confirmé")
                    && widgetFailed.contains("Synthetic radar title 0"),
                    "Widget reports title failure and retained copy without borrowing newer source coverage");
            View renderedRadar = OrionWidget.views(context, 100010, 0, store.getAll(), now)
                    .apply(context, new FrameLayout(context));
            check(((android.widget.TextView) renderedRadar.findViewById(R.id.body)).getText().toString().equals(widgetFailed),
                    "Radar RemoteViews contains the same independent content diagnostic");
            String widgetFuture = OrionWidget.body(context, 0, store.getAll(), first.minusSeconds(301));
            check(widgetFuture.contains("copie absente ou illisible")
                    && !widgetFuture.contains("Synthetic radar title 0"), "Widget suppresses a future title cache");
            check(RadarHeadlines.cached(store.getAll(), first.minusSeconds(301)) == null,
                    "Future local headline cache hidden after clock correction");
            screen = startActivitySync(new Intent(context, PublicRadarActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            final Activity opened = screen;
            checkUi(() -> {
                View content = opened.getWindow().getDecorView();
                check(containsText(content, "Synthetic radar title 0")
                        && containsText(content, "Copie locale du bulletin")
                        && containsText(content, "Dernière mise à jour des titres en échec")
                        && containsText(content, "État de la source non confirmé")
                        && containsText(content, "accessible au contrôle")
                        && containsText(content, "Titres conservés d’un contrôle antérieur")
                        && containsText(content, "Couverture non confirmée au dernier contrôle")
                        && containsText(content, "4 codes émetteurs distincts")
                        && containsText(content, "https://data.gov.tw/en/datasets/18418")
                        && !containsText(content, "NOT_CACHED_FIXTURE_BODY")
                        && findButton(content, "Lien externe · example.org") != null,
                        "Native radar renders dated retained copy and external link without network");
                check(!containsShownText(content, "État détaillé des sources du radar")
                                && containsShownText(content, "Titres conservés d’un contrôle antérieur")
                                && findButton(content, "Détails des sources").performClick()
                                && containsShownText(content, "État détaillé des sources du radar")
                                && findButton(content, "Masquer les détails").performClick()
                                && !containsShownText(content, "État détaillé des sources du radar"),
                        "Radar keeps warnings visible when toggling technical source details");
                android.widget.EditText field = radarSearchField(content);
                check(field != null, "Offline radar search field available");
                check(!field.isSaveEnabled(), "Local radar search must not save view state");
                check(field.getImportantForAutofill() == View.IMPORTANT_FOR_AUTOFILL_NO,
                        "Local radar search discourages autofill");
                check((field.getImeOptions() & android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0,
                        "Local radar search discourages personalized keyboard learning");
                check(containsText(content, "Titres 1 à 50 sur 500")
                        && !containsText(content, "Synthetic radar title 499"), "Initial view remains bounded");
                field.setText("FIXTURE title 499");
                check(containsText(content, "Synthetic radar title 499")
                        && !containsText(content, "Synthetic radar title 1")
                        && containsText(content, "1 résultat(s) sur 500")
                        && containsText(content, "Titres conservés d’un contrôle antérieur")
                        && containsText(content, "Copie locale du bulletin"),
                        "Filter matches title and source without hiding freshness");
                field.setText("fixture");
                check(containsText(content, "500 résultat(s) sur 500")
                        && containsText(content, "Titres 1 à 50 sur 500")
                        && !containsText(content, "Synthetic radar title 499"),
                        "Broad search counts all matches but renders only 50");
                android.widget.Button nextPage = findButton(content, "Page suivante");
                android.widget.Button previousPage = findButton(content, "Page précédente");
                check(nextPage != null && nextPage.isEnabled() && previousPage != null
                        && !previousPage.isEnabled(), "First radar page navigation");
                android.widget.Button nextBottom = findButton(content, "Page suivante (bas de page)");
                android.widget.Button previousBottom = findButton(content, "Page précédente (bas de page)");
                check(nextBottom != null && nextBottom.isEnabled() && previousBottom != null
                        && !previousBottom.isEnabled(), "First radar page has bounded bottom navigation");
                nextBottom.performClick();
                check(containsText(content, "Titres 51 à 100 sur 500")
                        && containsText(content, "Synthetic radar title 99")
                        && !containsText(content, "Synthetic radar title 0")
                        && containsText(content, "Titres conservés d’un contrôle antérieur"),
                        "Next page stays local and preserves freshness notice");
                // A foreground age tick is independent of the network and cache writes.
                PublicRadarActivity radarScreen = (PublicRadarActivity) opened;
                android.widget.Button unchanged = findButton(content, "Page précédente");
                radarScreen.refreshFreshness(now);
                check(findButton(content, "Page précédente") == unchanged,
                        "Unchanged age tick preserves the existing article views");
                radarScreen.refreshFreshness(now.plusSeconds(4 * 3600));
                check(containsText(content, "Copie locale du bulletin : Périmé")
                        && containsText(content, "Titres 51 à 100 sur 500")
                        && containsText(content, "Synthetic radar title 99")
                        && field.getText().toString().equals("fixture")
                        && containsText(content, "État de la source non confirmé"),
                        "Foreground age transition preserves search and page without a new fetch");
                radarScreen.refreshFreshness(now);
                check(!containsText(content, "Copie locale du bulletin : Périmé")
                        && containsText(content, "Titres 51 à 100 sur 500"),
                        "A clock correction recomputes freshness in place");
                check(findButton(content, "Page précédente (bas de page)").isEnabled(),
                        "Bottom previous action is available on page two");
                findButton(content, "Page précédente (bas de page)").performClick();
                check(containsText(content, "Titres 1 à 50 sur 500")
                        && containsText(content, "Synthetic radar title 0"), "Previous page restores first titles");
                for (int i = 0; i < 9; i++) findButton(content, "Page suivante").performClick();
                check(containsText(content, "Titres 451 à 500 sur 500")
                        && containsText(content, "Synthetic radar title 499")
                        && !findButton(content, "Page suivante").isEnabled()
                        && !findButton(content, "Page suivante (bas de page)").isEnabled(), "Last page is bounded at both ends");
                field.setText("fixture title 499");
                check(containsText(content, "1 résultat(s) sur 500")
                        && containsText(content, "Synthetic radar title 499")
                        && findButton(content, "Page suivante") == null
                        && findButton(content, "Page suivante (bas de page)") == null, "Narrowed search resets both navigation rows");
                field.setText("fixture");
                check(containsText(content, "Titres 1 à 50 sur 500"), "New broad search starts at first page");
                field.setText("absent-fixture");
                check(containsText(content, "Aucun titre correspondant")
                        && !containsText(content, "Synthetic radar title 0"),
                        "No match is distinct from missing cache");
                field.setText("");
                check(containsText(content, "Synthetic radar title 0")
                        && containsText(content, "Synthetic radar title 1"),
                        "Clearing filter restores cached titles");
            });
            JSONObject recovered = healthBulletin(now, "{\"Fixture\":{\"ok\":true}}")
                    .put("items", new org.json.JSONArray());
            RadarHeadlines.accept(store, recovered, now, () -> false);
            check(saved.equals(store.getString(RadarHeadlines.KEY, "")), "Cancelled content write preserves prior copy");
            RadarHeadlines.accept(store, recovered, now, () -> true);
            var after = RadarHeadlines.cached(store.getAll(), now);
            check(after != null && after.headlines().isEmpty() && !store.contains(RadarHeadlines.ERROR),
                    "Valid empty recovery replaces old content and clears only content diagnostic");
            String widgetRecovered = OrionWidget.body(context, 0, store.getAll(), now);
            check(widgetRecovered.contains("Titres en cache : 0")
                    && !widgetRecovered.contains("actualisation en échec")
                    && !widgetRecovered.contains("copie antérieure")
                    && !widgetRecovered.contains("Synthetic radar title 0"), "Widget clears stale title and failure on empty recovery");
            checkUi(() -> {
                View content = opened.getWindow().getDecorView();
                check(containsText(content, "Aucun titre dans cette copie du bulletin")
                        && !containsText(content, "Titres conservés d’un contrôle antérieur")
                        && !containsText(content, "Dernière mise à jour des titres en échec"),
                        "Native radar clears retained-copy notice on valid empty recovery");
            });

            // The producer emits an explicit JSON null for an unknown publication date.
            JSONObject unknown = new JSONObject().put("id", "undated").put("title", "Undated fixture")
                    .put("source", "Fixture").put("published", JSONObject.NULL);
            JSONObject dated = new JSONObject().put("id", "dated").put("title", "Dated fixture")
                    .put("source", "Fixture").put("published", first.toString());
            recovered.put("items", new org.json.JSONArray().put(unknown).put(dated));
            RadarHeadlines.accept(store, recovered, now, () -> true);
            var mixed = RadarHeadlines.cached(store.getAll(), now);
            check(mixed != null && mixed.headlines().size() == 2
                    && mixed.headlines().get(0).id().equals("dated")
                    && mixed.headlines().get(1).id().equals("undated")
                    && mixed.headlines().get(1).published() == null,
                    "Explicit unknown dates survive cache roundtrip and sort after known dates");
            check(Boolean.TRUE.equals(RadarHealth.headlineSources(store.getAll(), mixed.checked(), now).get("Fixture"))
                    && !OrionWidget.body(context, 0, store.getAll(), now).contains("État de la source non confirmé"),
                    "Matching recovered bulletin restores source confirmation");
            checkUi(() -> {
                View content = opened.getWindow().getDecorView();
                check(containsText(content, "Undated fixture")
                        && containsText(content, "Date de publication inconnue"),
                        "Native radar labels unknown publication without inventing a date");
            });
            String mixedSaved = store.getString(RadarHeadlines.KEY, "");
            unknown.remove("published");
            boolean missingRejected = false;
            try { RadarHeadlines.accept(store, recovered, now, () -> true); }
            catch (JSONException | RuntimeException expected) { missingRejected = true; }
            check(missingRejected && mixedSaved.equals(store.getString(RadarHeadlines.KEY, "")),
                    "Missing date field remains invalid and preserves the prior copy");
            unknown.put("published", now.plusSeconds(1).toString());
            boolean futureRejected = false;
            try { RadarHeadlines.accept(store, recovered, now, () -> true); }
            catch (JSONException | RuntimeException expected) { futureRejected = true; }
            check(futureRejected && mixedSaved.equals(store.getString(RadarHeadlines.KEY, "")),
                    "Future publication remains invalid and preserves the prior copy");
        } finally {
            if (screen != null) {
                final Activity opened = screen;
                runOnMainSync(opened::finish);
                waitForIdleSync();
            }
            store.edit().remove(RadarHeadlines.KEY).remove(RadarHeadlines.ERROR)
                    .remove("radar_date").remove("radar_success").remove("radar_sources")
                    .remove("radar_ok").remove("radar_total").remove("radar_error").commit();
        }
    }

    private static void checkWidgetRefreshRequest(Context context) {
        var cache = context.getSharedPreferences("widget_refresh_fixture", Context.MODE_PRIVATE);
        Context isolated = new android.content.ContextWrapper(context) {
            @Override public Object getSystemService(String name) {
                if (Context.JOB_SCHEDULER_SERVICE.equals(name)) return null;
                return super.getSystemService(name);
            }
            @Override public android.content.SharedPreferences getSharedPreferences(String name, int mode) {
                return OrionWidget.CACHE.equals(name) ? cache : super.getSharedPreferences(name, mode);
            }
        };
        String now = Instant.now().toString();
        String[] errors = {"radar_error", "alerts_error", "fx_error"};
        try {
            check(cache.edit().clear().putString("radar_date", now).putString("radar_success", now)
                    .putInt("radar_ok", 1).putInt("radar_total", 2).commit(), "Seed isolated scheduling fixture");
            OrionWidget.requestRefresh(isolated, () -> true);
            for (String key : errors) check(!cache.contains(key), "Accepted request does not create errors");
            // Exercise the real service lookup with a missing scheduler.
            OrionWidget.requestRefresh(isolated);
            for (String key : errors) check("schedule".equals(cache.getString(key, "")), "Missing scheduler reported");
            String body = OrionWidget.body(isolated, 0);
            check(body.contains("1/2 sources") && body.contains(now) && body.contains("Planification"),
                    "Scheduling failure preserves the dated widget coverage");
            check(cache.edit().remove("radar_error").remove("alerts_error").remove("fx_error").commit(),
                    "Reset isolated scheduling errors");
            OrionWidget.requestRefresh(isolated, () -> { throw new SecurityException("fixture"); });
            for (String key : errors) check("schedule".equals(cache.getString(key, "")), "Rejected lookup reported");
            OrionWidget.requestRefresh(isolated, () -> true);
            for (String key : errors) check("schedule".equals(cache.getString(key, "")),
                    "Accepted request alone does not clear a prior failure");
            check(now.equals(cache.getString("radar_date", "")), "No refresh request changes cached date");
        } finally {
            check(cache.edit().clear().commit(), "Remove isolated scheduling fixture");
        }
    }

    private static void checkRadarDuringOutage(Context context) {
        android.content.SharedPreferences cache = context.getSharedPreferences(OrionWidget.CACHE, Context.MODE_PRIVATE);
        String old = java.time.Instant.now().minus(java.time.Duration.ofHours(5)).toString();
        String checked = Instant.now().toString();
        try {
            check(cache.edit().putString("radar_date", checked)
                    .putString("radar_success", old).putInt("radar_ok", 0).putInt("radar_total", 4)
                    .putString("radar_error", "fetch").commit(), "Seed an offline radar cache");
            View rendered = OrionWidget.views(context, 100000, 0).apply(context, new FrameLayout(context));
            TextView body = rendered.findViewById(R.id.body);
            String text = body.getText().toString();
            check(text.contains("Aucune source") && text.contains("Périmé") && text.contains(old),
                    "Radar displays last successful date and outage status");
            check(text.startsWith("Contrôle du " + checked), "Fresh outage control date is distinct from last success");
            check(text.contains("Dernière actualisation en échec"), "Device fetch failure is visible");
            check(cache.edit().putInt("radar_error", 42).commit(), "Seed an unreadable refresh marker");
            String damaged = OrionWidget.body(context, 0);
            check(damaged.contains("Aucune source") && damaged.contains(old)
                    && damaged.contains("état illisible"), "Damaged refresh marker does not hide the cache");
            check(cache.edit().putString("radar_error", "fetch")
                    .putString("radar_date", old).putInt("radar_ok", 2).commit(),
                    "Seed a stale control");
            check(OrionWidget.body(context, 0).startsWith("Contrôle périmé"), "Old coverage labelled before other text");
            check(cache.edit().putInt("radar_ok", 5).commit(), "Seed an impossible count");
            check(OrionWidget.body(context, 0).contains("Couverture du radar illisible"), "Impossible coverage refused");
            check(cache.edit().putInt("radar_ok", 2).putString("radar_date", "bad").commit(),
                    "Seed a malformed date");
            check(OrionWidget.body(context, 0).contains("Contrôle du radar invalide"), "Malformed control refused");
            // Exercise the real cache writer and the exact RemoteViews after recovery.
            check(cache.edit().putString("radar_date", old).putInt("radar_ok", 0).commit(),
                    "Restore dated outage before recovery");
            Instant recovered = Instant.now();
            RadarHealth.accept(cache, healthBulletin(recovered,
                    "{\"A\":{\"ok\":true},\"B\":{\"ok\":false}}"), recovered, () -> true);
            View updated = OrionWidget.views(context, 100000, 0).apply(context, new FrameLayout(context));
            String recoveredText = ((TextView) updated.findViewById(R.id.body)).getText().toString();
            check(recoveredText.contains("1/2 sources") && recoveredText.contains("contrôle partiel")
                    && recoveredText.contains(recovered.toString())
                    && !recoveredText.contains("Dernière actualisation en échec"),
                    "Valid partial recovery appears explicitly in the actual widget");
            // A subsequent fully healthy check clears the partial marker, without network.
            Instant full = recovered.plusMillis(1);
            RadarHealth.accept(cache, healthBulletin(full,
                    "{\"A\":{\"ok\":true},\"B\":{\"ok\":true}}"), full, () -> true);
            View fullyUpdated = OrionWidget.views(context, 100000, 0).apply(context, new FrameLayout(context));
            String fullText = ((TextView) fullyUpdated.findViewById(R.id.body)).getText().toString();
            check(fullText.contains("2/2 sources") && fullText.contains(full.toString())
                    && !fullText.contains("contrôle partiel")
                    && !fullText.contains("Dernière actualisation en échec"),
                    "Full recovery clears the partial marker in the actual widget");
        } catch (JSONException e) {
            throw new AssertionError(e);
        } finally {
            cache.edit().remove("radar_date").remove("radar_success").remove("radar_ok")
                    .remove("radar_total").remove("radar_error").remove("radar_sources").commit();
        }
    }

    private static void checkCompactWidgetLayout(Context context) {
        android.content.SharedPreferences cache = context.getSharedPreferences(OrionWidget.CACHE, Context.MODE_PRIVATE);
        String[] keys = {PublicAlertInbox.KEY, "alerts_date", "alert_title", "alert_published", "alerts_error"};
        String[] before = new String[keys.length];
        for (int i = 0; i < keys.length; i++) before[i] = cache.getString(keys[i], null);
        String old = Instant.now().minusSeconds(49 * 3600).toString();
        try {
            String title = "Un long titre fictif doit céder de la place à la fraîcheur "
                    + "des données et ne doit jamais chasser la navigation du widget.";
            String bulletin = "{\"schema_version\":1,\"updated_at\":\"" + old + "\",\"alerts\":["
                    + "{\"id\":\"compact-fixture\",\"published_at\":\"" + old + "\",\"title\":\""
                    + title + "\"}]}";
            check(cache.edit().putString(PublicAlertInbox.KEY, bulletin)
                    .putString("alerts_date", old).putString("alert_published", old)
                    .putString("alert_title", title)
                    .putString("alerts_error", "fetch").commit(), "Seed compact widget");
            for (float scale : new float[]{1.0f, 1.5f}) {
                android.content.res.Configuration config =
                        new android.content.res.Configuration(context.getResources().getConfiguration());
                config.fontScale = scale;
                Context host = context.createConfigurationContext(config);
                float density = host.getResources().getDisplayMetrics().density;
                int width = Math.round(180 * density), height = Math.round(140 * density);
                View widget = OrionWidget.views(host, 100007, 3).apply(host, new FrameLayout(host));
                widget.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
                widget.layout(0, 0, width, height);
                View next = widget.findViewById(R.id.next);
                android.graphics.Rect hit = new android.graphics.Rect();
                next.getDrawingRect(hit);
                ((android.view.ViewGroup) widget).offsetDescendantRectToMyCoords(next, hit);
                check(hit.left >= 0 && hit.top >= 0 && hit.right <= width && hit.bottom <= height
                        && hit.width() >= Math.round(48 * density) && hit.height() >= Math.round(48 * density)
                        && next.isEnabled() && next.hasOnClickListeners()
                        && "Volet suivant".contentEquals(next.getContentDescription()),
                        "Compact RemoteViews keeps the accessible Next hit area completely inside bounds");
                TextView body = widget.findViewById(R.id.body);
                check(body.getText().toString().startsWith("Flux : Périmé")
                        && body.getLayout() != null
                        && body.getLayout().getLineEnd(0) >= "Flux : Périmé".length()
                        && body.getLayout().getLineBottom(0) <= body.getHeight(),
                        "Stale status is in the first visible line even with a long failed bulletin");
            }
        } finally {
            android.content.SharedPreferences.Editor restore = cache.edit();
            for (int i = 0; i < keys.length; i++) {
                if (before[i] == null) restore.remove(keys[i]); else restore.putString(keys[i], before[i]);
            }
            restore.commit();
        }
    }

    private void runtimeStage(String stage) {
        Bundle progress = new Bundle();
        progress.putString("ORION_RUNTIME_STAGE", stage);
        sendStatus(0, progress);
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        Activity activity = null;
        try {
            if (launcherOnly) {
                checkLauncherWidgetPin();
                result.putString("ORION_LAUNCHER_WIDGET_OK", "1");
                finish(Activity.RESULT_OK, result);
                return;
            }
            if (upgradePhase != null) {
                upgradeCheck(getTargetContext(), upgradePhase, expectedVersion);
                result.putString("ORION_UPGRADE_OK", upgradePhase);
                finish(Activity.RESULT_OK, result);
                return;
            }
            if ("company-live".equals(runtimePhase)) {
                // Branch qualification only. The runner supplies a temporary, app-private
                // copy of the explicitly licensed official endpoint, never a packaged asset.
                java.io.File file = new java.io.File(getTargetContext().getCacheDir(), "orion-live-company.json");
                LocalAssetRegistry registry;
                try (java.io.InputStream input = new java.io.FileInputStream(file)) {
                    registry = LocalAssetRegistry.read(input);
                } catch (Exception invalid) {
                    // Do not leak the response body or any contact fields in CI diagnostics.
                    throw new AssertionError("Official company JSON rejected by native importer");
                } finally {
                    if (file.exists() && !file.delete()) throw new AssertionError("Temporary registry cleanup failed");
                }
                check(registry.index().size() > 100 && TwseCompanyRegistry.SOURCE.equals(registry.source()),
                        "Official company registry coverage and source");
                var issuer = registry.index().exactEntry("XTAI:1101");
                check(issuer != null && issuer.reportDate() != null
                        && TwseCompanyRegistry.fresh(issuer, LocalDate.now(java.time.ZoneId.of("Asia/Taipei")))
                        && !TwseCompanyRegistry.sector(issuer.industryCode()).isEmpty()
                        && issuer.isin().isEmpty() && issuer.cik().isEmpty()
                        && TwseDailyQuote.codeForRegistryKey("XTAI:1101").isEmpty(),
                        "Official company annotation remains separate from quote eligibility");
                result.putString("ORION_COMPANY_LIVE_OK", "1");
                result.putString("ORION_COMPANY_COUNT", Integer.toString(registry.index().size()));
                finish(Activity.RESULT_OK, result);
                return;
            }
            check(runtimePhase == null || "core".equals(runtimePhase) || "research".equals(runtimePhase),
                    "Unknown runtime phase");
            if (!"research".equals(runtimePhase)) {
            runtimeStage("core");
            // Run cache/layout fixtures before MainActivity schedules its public network refresh.
            checkUi(() -> {
                checkWidgetRefreshRequest(getTargetContext());
                checkRadarDuringOutage(getTargetContext());
                checkCompactWidgetLayout(getTargetContext());
                checkFxWidgetCache(getTargetContext());
                checkWidgetSettingsIsolation(getTargetContext());
                checkWidgetClockRedraw(getTargetContext());
            });
            // The public JobService uses the real clock and the same opt-in/attempt
            // preferences. A running job could reserve today's session while the
            // historical fixtures are enabled, suppressing the next synthetic day.
            // Fresh CI install, no launcher widget or MainActivity started yet.
            JobScheduler archiveScheduler = getTargetContext().getSystemService(JobScheduler.class);
            check(archiveScheduler != null && archiveScheduler.getPendingJob(OrionWidget.JOB_ID) == null,
                    "No scheduled public refresh before synthetic archive checks");
            checkRadarHeadlines();
            checkIndependentTwseSchedule();
            checkTwseArchiveRefresh();
            checkPositionSessionNotice();
            checkTwseAutomaticAnalysis();
            check(archiveScheduler.getPendingJob(OrionWidget.JOB_ID) == null,
                    "Synthetic archive checks do not schedule a public refresh");
            // Run the inbox before either real scheduling path: opening the
            // home or exercising opt-in can enqueue a public network refresh.
            checkPublicAlertInbox(getTargetContext());
            check(archiveScheduler.getPendingJob(OrionWidget.JOB_ID) == null,
                    "Synthetic inbox checks do not schedule a public refresh");
            // Keep the real opt-in, persisted scheduling, recovery, delivery
            // and opt-out checks. A previously enqueued public feed may now
            // legitimately run, so no empty-cache fixture follows this test.
            checkPublicNotifications(getTargetContext());
            Intent intent = new Intent(getTargetContext(), MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            // A missing native Fed job must recover from the actual home lifecycle,
            // not require opening the radar tab. A synthetic recent reservation
            // prevents any direct network request even if Android starts the job.
            var fedPrefs = FedDirect.prefs(getTargetContext());
            String fedReservation = Instant.now().toString();
            check(!FedDirect.enabled(fedPrefs.getAll())
                    && archiveScheduler.getPendingJob(FedDirect.JOB) == null,
                    "No direct Fed schedule before explicit consent");
            check(FedDirect.setConsent(fedPrefs, true)
                    && fedPrefs.edit().putString(FedDirect.ATTEMPT, fedReservation).commit(),
                    "Seed consent and existing reservation without networking");
            try {
                activity = startActivitySync(intent);
                waitForIdleSync();
                var fedJob = archiveScheduler.getPendingJob(FedDirect.JOB);
                check(fedJob != null && fedJob.isPersisted() && fedJob.isPeriodic()
                        && fedJob.getIntervalMillis() == 3600000L
                        && fedJob.getNetworkType() == android.app.job.JobInfo.NETWORK_TYPE_ANY
                        && fedJob.getService().getClassName().equals(FedDirectJob.class.getName()),
                        "Home restores the independent native Fed schedule");
                check(FedDirect.restore(getTargetContext())
                        && archiveScheduler.getAllPendingJobs().stream()
                        .filter(job -> job.getService().getClassName().equals(FedDirectJob.class.getName())).count() == 1
                        && fedReservation.equals(fedPrefs.getAll().get(FedDirect.ATTEMPT))
                        && !fedPrefs.contains(FedDirect.COMPLETED),
                        "Repeated recovery preserves reservation and never fabricates a completed check");
                check(FedDirect.setEnabled(getTargetContext(), false)
                        && !FedDirect.restore(getTargetContext())
                        && archiveScheduler.getPendingJob(FedDirect.JOB) == null
                        && fedReservation.equals(fedPrefs.getAll().get(FedDirect.ATTEMPT)),
                        "Revocation cancels the independent schedule without bypassing the reservation");
            } finally {
                FedDirect.setEnabled(getTargetContext(), false);
                fedPrefs.edit().remove(FedDirect.ATTEMPT).commit();
            }
            final Activity a = activity;
            check(awaitWidgetProvider(a), "Widget provider not registered after installation");
            final Throwable[] error = {null};
            runOnMainSync(() -> {
                try {
                    View content = a.getWindow().getDecorView();
                    check(containsShownText(content, "ORION"), "Activity title");
                    check(containsShownText(content, "Fil du radar") && containsShownText(content, "Positions")
                                    && containsShownText(content, "Analyse") && containsShownText(content, "Alertes")
                                    && !containsShownText(content, "État détaillé des sources du radar")
                                    && !containsShownText(content, MainActivity.NOTIFICATION_RETRY_LABEL),
                            "Dashboard opens on news and actions, keeping raw diagnostics and settings out of the way");
                    MainActivity dashboard = (MainActivity) a;
                    Instant sampleTime = Instant.parse("2026-02-04T16:21:00Z");
                    var sample = DashboardCheck.sample(sampleTime);
                    dashboard.renderAt(sampleTime, sample);
                    check(containsShownText(content, "4/5 sources") && containsShownText(content, "Contrôle partiel")
                                    && containsShownText(content, "500") && containsShownText(content, "Semi-conducteurs"),
                            "Native dashboard renders the validated title count and the partial check");
                    DashboardCheck.checkInsets(a);
                    CardCheck.run(a);
                    dashboard.renderAt(sampleTime.plusSeconds(10801), sample);
                    check(containsShownText(content, "Copie périmée") && containsShownText(content, "Contrôle périmé")
                                    && !containsShownText(content, "4/5 sources"),
                            "Stale counts are never reported as current coverage");
                    dashboard.renderAt(sampleTime.minusSeconds(301), sample);
                    check(!containsShownText(content, "Semi-conducteurs") && containsShownText(content, "Titres indisponibles"),
                            "Future copies disappear from the home feed");
                    dashboard.renderAt(sampleTime, sample);
                    View health = DashboardCheck.action(content, HomeDashboard.SOURCES);
                    check(health != null && health.performClick()
                                    && containsShownText(content, "État détaillé des sources du radar"),
                            "One tap reaches the complete diagnostics");
                    check(containsText(content, "Actualiser radar"), "Refresh button");
                    check(containsText(content, "État détaillé des sources du radar"), "Source health visible");
                    android.content.SharedPreferences radarCache =
                            a.getSharedPreferences(OrionWidget.CACHE, Context.MODE_PRIVATE);
                    Object previousSources = radarCache.getAll().get("radar_sources");
                    try {
                        radarCache.edit().putInt("radar_sources", 42).apply();
                        check(containsText(content, "Détail illisible"), "Corrupt radar detail does not crash the activity");
                        check(containsText(content, "Devises"), "Other sections remain visible");
                    } finally {
                        if (previousSources instanceof String prior)
                            radarCache.edit().putString("radar_sources", prior).apply();
                        else radarCache.edit().remove("radar_sources").apply();
                    }
                    // Re-evaluate the exact native home labels with one synthetic snapshot.
                    // No cache writes or network calls are necessary for the time transition.
                    Instant observed = Instant.parse("2026-01-05T10:00:00Z");
                    var fixture = java.util.Map.<String, Object>of(
                            "radar_date", observed.toString(), "radar_success", observed.toString(),
                            "radar_ok", 1, "radar_total", 2, "radar_error", "fetch",
                            PublicAlertInbox.KEY, "{\"schema_version\":1,\"updated_at\":\"" + observed + "\",\"alerts\":[]}",
                            "fx_date", "2026-01-05",
                            "fx_summary", "1 EUR = 1.1 USD · 0.8 GBP · 0.9 CHF · 160 JPY");
                    MainActivity home = (MainActivity) a;
                    home.renderAt(observed, fixture);
                    check(containsText(content, "1/2 sources accessibles")
                                    && containsText(content, "Flux : Daté du")
                                    && containsText(content, "Fixing du 2026-01-05")
                                    && containsText(content, "Dernière actualisation en échec"),
                            "Fresh home summaries retain partial coverage and failure");
                    home.renderAt(observed.plusSeconds(5 * 24 * 3600), fixture);
                    check(containsText(content, "Contrôle périmé")
                                    && containsText(content, "Flux : Périmé")
                                    && containsText(content, "Périmé · 2026-01-05")
                                    && containsText(content, "Dernière actualisation en échec"),
                            "Home ages all public summaries locally without replacing data");
                    home.renderAt(observed.minusSeconds(1), fixture);
                    check(containsText(content, "Bulletin local illisible ou date invalide")
                                    && !containsText(content, "Flux : Périmé"),
                            "Future alert bulletin is no longer presented after clock rollback");
                    home.renderAt(observed, fixture);
                    check(containsText(content, "Flux : Daté du"), "Home recovers valid local bulletin");
                    home.renderAt(Instant.now(), radarCache.getAll());
                    check(findButton(content, "Accueil").performClick() && containsShownText(content, "Fil du radar")
                            && !containsShownText(content, "État détaillé des sources du radar"), "Return to home");
                    View options = DashboardCheck.action(content, HomeDashboard.SETTINGS);
                    check(options != null && options.performClick()
                            && containsShownText(content, MainActivity.NOTIFICATION_SETTINGS_LABEL),
                            "One tap reaches the notification and widget preferences");
                    // Pure synthetic display snapshots, no automatic collection opt-in or reservation.
                    var archiveBefore = TwseArchiveRefresh.prefs(a).getAll();
                    Instant taipeiMidnight = Instant.parse("2026-01-05T16:00:00Z");
                    var archiveFixture = java.util.Map.<String, Object>of(
                            TwseArchiveStatus.ENABLED, true, TwseArchiveStatus.ATTEMPT, "2026-01-06",
                            TwseArchiveStatus.RESULT, "2");
                    CheckBox archiveOption = findOption(content, TwseArchiveRefresh.LABEL);
                    check(archiveOption != null && !archiveOption.isShown()
                                    && findButton(content, "Collecte TWSE").performClick() && archiveOption.isShown(),
                            "Deliberately open the automatic descriptive collection option");
                    check(findButton(content, "Dépannage des notifications").performClick()
                                    && findButton(content, "Contenu du widget").performClick(),
                            "Open the separate preference sections without changing consent");
                    home.renderTwseArchiveAt(taipeiMidnight, archiveFixture);
                    check(archiveOption.isChecked() && containsText(content, "Deux historiques confirmés"),
                            "Home confirms the attempt only on a compatible Taipei date");
                    home.renderTwseArchiveAt(taipeiMidnight.minusSeconds(1), archiveFixture);
                    check(archiveOption.isChecked() && containsText(content, "État de collecte illisible")
                                    && !containsText(content, "Deux historiques confirmés"),
                            "Clock rollback invalidates the displayed attempt without revoking consent");
                    home.renderTwseArchiveAt(taipeiMidnight, archiveFixture);
                    check(archiveOption.isChecked() && containsText(content, "Deux historiques confirmés"),
                            "Corrected clock restores the dated local result");
                    home.renderTwseArchiveAt(Instant.now(), archiveBefore);
                    check(archiveBefore.equals(TwseArchiveRefresh.prefs(a).getAll()),
                            "Clock-only rendering does not write collection preferences");
                    CheckBox notify = findOption(content, LocalAlertNotifications.LABEL);
                    check(notify != null && !notify.isChecked(), "Notification switch is visible and off");
                    var retry = findButton(content, MainActivity.NOTIFICATION_RETRY_LABEL);
                    check(retry != null && !retry.isEnabled(), "Schedule retry cannot opt in");
                    // Local synthetic preferences only: no permission request, schedule or platform post.
                    android.content.SharedPreferences notificationPrefs = LocalAlertNotifications.settings(a);
                    check(!notificationPrefs.contains("enabled_since"), "No consent before home status fixture");
                    String baseline = Instant.now().minusSeconds(1).toString();
                    try {
                        notificationPrefs.edit().putString("enabled_since", baseline)
                                .putString("seen_publication", baseline)
                                .putBoolean("last_platform_post_failed", true).apply();
                        check(notify.isChecked() && containsText(content, LocalAlertNotifications.POST_FAILURE_LABEL),
                                "Foreground home reflects notification diagnostic without reopening");
                        notificationPrefs.edit().remove("last_platform_post_failed").apply();
                        check(notify.isChecked() && !containsText(content, LocalAlertNotifications.POST_FAILURE_LABEL),
                                "Foreground home reflects cleared diagnostic");
                        check(retry.isEnabled(), "Existing consent exposes schedule retry");
                        notificationPrefs.edit().putString("seen_publication", "invalid").apply();
                        var invalidCursor = notificationPrefs.getAll();
                        retry.performClick();
                        check(invalidCursor.equals(notificationPrefs.getAll()) && notify.isChecked()
                                        && retry.isEnabled() && containsText(content, "État local invalide"),
                                "Retry with invalid cursor neither revokes consent nor repairs or replays it");
                    } finally {
                        notificationPrefs.edit().remove("enabled_since").remove("seen_publication")
                                .remove("last_platform_post_failed").apply();
                    }
                    check(!notify.isChecked() && !retry.isEnabled(), "Foreground home reflects restored opt-out");
                    check(findButton(content, MainActivity.NOTIFICATION_SETTINGS_LABEL) != null,
                            "Home offers a direct route to Android notification settings");
                    var beforeSettings = notificationPrefs.getAll();
                    var routes = new java.util.ArrayList<Intent>();
                    check(home.openNotificationSettings(routes::add) && routes.size() == 1
                                    && android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS.equals(routes.get(0).getAction())
                                    && a.getPackageName().equals(routes.get(0).getStringExtra(android.provider.Settings.EXTRA_APP_PACKAGE)),
                            "Notification settings route targets only ORION");
                    routes.clear();
                    check(home.openNotificationSettings(settingsIntent -> {
                        routes.add(settingsIntent);
                        if (routes.size() == 1) throw new android.content.ActivityNotFoundException();
                    }) && routes.size() == 2
                                    && android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS.equals(routes.get(1).getAction())
                                    && ("package:" + a.getPackageName()).equals(routes.get(1).getDataString()),
                            "Missing notification settings falls back to ORION app details");
                    routes.clear();
                    check(!home.openNotificationSettings(settingsIntent -> {
                        routes.add(settingsIntent);
                        throw new SecurityException();
                    }) && routes.size() == 2, "Unavailable settings stop after two attempts");
                    check(beforeSettings.equals(notificationPrefs.getAll()) && !notify.isChecked(),
                            "Settings navigation does not change consent or notification cursor");
                    check(containsText(content, "Analyser un historique de cours"), "Research entry point");
                    check(containsText(content, "Rechercher un actif par nom"), "Asset search entry point");
                    check(containsText(content, TwseQuoteActivity.LABEL), "TWSE quote entry point");
                    check(containsText(content, PublicRadarActivity.LABEL), "Native radar entry point");
                    for (int page = 0; page < WidgetStatus.PAGE_COUNT; page++) {
                        View v = OrionWidget.views(a, 100000 + page, page).apply(a, new FrameLayout(a));
                        TextView title = v.findViewById(R.id.title);
                        TextView body = v.findViewById(R.id.body);
                        check(title != null && title.getText().toString().equals("ORION · " + OrionWidget.PAGES[page]), "Widget title " + page);
                        check(body != null && body.getText().length() > 0, "Widget body " + page);
                        check(v.findViewById(R.id.next) != null, "Widget navigation " + page);
                        Class<?> destination = switch (page) {
                            case 0 -> PublicRadarActivity.class;
                            case 1 -> PositionsActivity.class;
                            case 2 -> ResearchActivity.class;
                            case 3 -> PublicAlertsActivity.class;
                            case WidgetStatus.TWSE_PAGE -> TwseQuoteActivity.class;
                            default -> MainActivity.class;
                        };
                        Intent open = OrionWidget.openIntent(a, page);
                        check(body.hasOnClickListeners()
                                        && new ComponentName(a, destination).equals(open.getComponent())
                                        && open.resolveActivity(a.getPackageManager()) != null
                                        && open.getExtras() == null && open.getData() == null,
                                "Explicit private widget destination without extras " + page);
                    }
                    checkStrategyWidget(a);
                    CheckBox option = findOption(content, OrionWidget.PAGES[1]);
                    check(option != null && option.isChecked(), "Default page option");
                    option.performClick();
                    int mask = a.getSharedPreferences(OrionWidget.SETTINGS, android.content.Context.MODE_PRIVATE)
                        .getInt(OrionWidget.PAGE_MASK, WidgetStatus.ALL_PAGES);
                    check((mask & 2) == 0 && WidgetStatus.nextPage(0, mask) == 2, "Page selection persisted");
                    option.performClick();
                    CheckBox archivePage = findOption(content, OrionWidget.PAGES[WidgetStatus.TWSE_PAGE]);
                    check(archivePage != null && !archivePage.isChecked(), "New archive page is opt-in");
                    check(OrionWidget.body(a, WidgetStatus.TWSE_PAGE).contains("masqué"), "No archive data before consent");
                    archivePage.performClick();
                    String archiveBody = OrionWidget.body(a, WidgetStatus.TWSE_PAGE);
                    check(archiveBody.startsWith("Auto :") && archiveBody.contains("TSMC :")
                            && archiveBody.contains("Hon Hai :") && archiveBody.contains("MediaTek (manuel) :"),
                            "Selected archive page renders automatic status first and all three local counts");
                    for (float scale : new float[]{1.0f, 1.5f}) {
                        android.content.res.Configuration config =
                                new android.content.res.Configuration(a.getResources().getConfiguration());
                        config.fontScale = scale;
                        Context host = a.createConfigurationContext(config);
                        float density = host.getResources().getDisplayMetrics().density;
                        int width = Math.round(180 * density), height = Math.round(140 * density);
                        View widget = OrionWidget.views(host, 100008, WidgetStatus.TWSE_PAGE).apply(host, new FrameLayout(host));
                        widget.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
                        widget.layout(0, 0, width, height);
                        TextView body = widget.findViewById(R.id.body);
                        check(body.getText().toString().startsWith("Auto :")
                                && body.getLayout() != null
                                && body.getLayout().getLineEnd(0) >= "Auto :".length()
                                && body.getLayout().getLineBottom(0) <= body.getHeight(),
                                "Compact archive widget preserves the first status line");
                        View next = widget.findViewById(R.id.next);
                        check(next.getWidth() >= Math.round(48 * density)
                                && next.getHeight() >= Math.round(48 * density) && next.hasOnClickListeners(),
                                "Compact archive widget keeps navigation");
                    }
                    archivePage.performClick();
                    check(OrionWidget.body(a, WidgetStatus.TWSE_PAGE).contains("masqué"), "Archive page revocation hides data");
                } catch (Throwable t) { error[0] = t; }
            });
            if (error[0] != null) throw new AssertionError(error[0]);
            }
            if ("core".equals(runtimePhase)) {
                result.putString("ORION_RUNTIME_CORE_OK", "1");
                finish(Activity.RESULT_OK, result);
                return;
            }
            runtimeStage("research");
            checkPublicFeedJson();
            FedDirectSmoke.run(getTargetContext());
            checkRadarSourceHealth();
            checkRadarCacheRecovery(getTargetContext());
            checkTpexCoverage(getTargetContext());
            runtimeStage("checkHistoryImport");
            checkHistoryImport();
            runtimeStage("checkCsvHistoryImport");
            checkCsvHistoryImport();
            runtimeStage("checkLicensedHistoryFiles");
            checkLicensedHistoryFiles();
            runtimeStage("checkSyntheticTwseHistoryExport");
            checkSyntheticTwseHistoryExport();
            runtimeStage("checkHonHaiHistoryExport");
            checkHonHaiHistoryExport();
            runtimeStage("checkTwseLocalHistory");
            checkTwseLocalHistory();
            runtimeStage("checkSelectedHistoryFlow");
            checkSelectedHistoryFlow();
            runtimeStage("checkResearchToOfficialQuote");
            checkResearchToOfficialQuote();
            runtimeStage("checkAssetSearch");
            checkAssetSearch();
            runtimeStage("checkLocalRegistry");
            checkLocalRegistry();
            runtimeStage("checkRegistryImportRecovery");
            checkRegistryImportRecovery();
            runtimeStage("checkRegistryPickerRecreation");
            checkRegistryPickerRecreation();
            runtimeStage("checkHistoryPickerRecreation");
            checkHistoryPickerRecreation();
            runtimeStage("checkCsvMetadataLifecycle");
            checkCsvMetadataLifecycle();
            runtimeStage("checkExportedTwseRegistry");
            checkExportedTwseRegistry();
            checkPositions(getTargetContext());
            checkKnownPositionCurrency(getTargetContext());
            checkCorruptPositionRecords(getTargetContext());
            checkTaipeiMidnight(getTargetContext());
            checkTwseCloseOnlyFallback();
            checkTwseQuoteCache();
            checkManualTwseEraseLease();
            checkTwsePositionAssociation(getTargetContext());
            checkTwseRefresh(getTargetContext());
            checkTwseBasis(getTargetContext());
            checkEncryptedBackup(getTargetContext());
            Activity research = startActivitySync(new Intent(getTargetContext(), ResearchActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(() -> {
                check(containsText(research.getWindow().getDecorView(), "Importer un historique OHLC"),
                        "Research file picker entry point");
                check(containsText(research.getWindow().getDecorView(), "Importer un CSV de cours"),
                        "Native CSV file picker entry point");
                android.widget.Button share = findButton(research.getWindow().getDecorView(), "Afficher le résumé de cette analyse dans le widget");
                check(share != null && !share.isEnabled() && !share.isShown()
                                && findButton(research.getWindow().getDecorView(), "Options du widget").performClick()
                                && share.isShown() && !share.isEnabled(), "Opening widget settings never enables sharing");
                android.widget.Button clear = findButton(research.getWindow().getDecorView(), "Masquer le résumé Stratégies du widget");
                check(clear != null && clear.isEnabled(), "Revocation available without import");
                research.finish();
            });
            Activity selectedResearch = startActivitySync(ResearchActivity.forSelection(getTargetContext(), "XPAR:EF")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(() -> {
                View screen = selectedResearch.getWindow().getDecorView();
                check(containsText(screen, "Identité déclarée sélectionnée : XPAR:EF")
                        && !containsText(screen, "Devise requise :"), "Other selected research identity has no inferred currency");
                check(!findButton(screen, "Associer la clôture à une position").isEnabled(), "No position association before import");
                selectedResearch.finish();
            });
            Activity pilotResearch = startActivitySync(ResearchActivity.forPilotSelection(getTargetContext(), "XTAI:2317")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(() -> {
                View screen = pilotResearch.getWindow().getDecorView();
                check(containsText(screen, "Identité déclarée sélectionnée : XTAI:2317")
                        && containsText(screen, "Devise requise : TWD")
                        && !findButton(screen, "Associer la clôture à une position").isEnabled(),
                        "Pilot research still requires the known currency before import");
                pilotResearch.finish();
            });
            LocalAssetRegistry localFixture = localRegistryFixture();
            Activity search = startActivitySync(new Intent(getTargetContext(), AssetSearchActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(() -> {
                View screen = search.getWindow().getDecorView();
                check(containsText(screen, "Rechercher dans Wikidata"), "Asset search screen");
                android.widget.Button local = findButton(screen, "Rechercher hors ligne");
                check(local != null && !local.isEnabled(), "Local search disabled until import");
                var ordinaryQuery = (android.widget.EditText) screen.findViewById(R.id.asset_search_query);
                ordinaryQuery.setText("Fixture de recherche privée");
                ordinaryQuery.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
                check(findButton(screen, "Rechercher dans Wikidata").isEnabled()
                                && ordinaryQuery.getError() != null
                                && !containsText(screen, "Recherche…"),
                        "Ordinary keyboard search must not send a term without explicit online action");
                ordinaryQuery.setText("");
                AssetSearchActivity assetScreen = (AssetSearchActivity) search;
                assetScreen.installRegistry(localFixture);
                check(local.isEnabled() && containsText(screen, "Fixture synthétique"), "Registry loaded");
                assetScreen.showLocalResults(localFixture.index().search("EF"));
                check(containsText(screen, "XPAR") && containsText(screen, "XBRU")
                        && findButton(screen, "Analyser un historique autorisé") != null
                        && findButton(screen, "Analyser XPAR:EF") != null
                        && findButton(screen, "Analyser XBRU:EF") != null, "Offline search result and per-market analysis route");
                assetScreen.showLocalResults(localFixture.index().search("énergie EF @XPAR"));
                check(findButton(screen, "Analyser XPAR:EF") != null
                        && findButton(screen, "Analyser XBRU:EF") == null,
                        "Mixed name and ticker search retains only the declared market route");
                ordinaryQuery.setText("Autre recherche privée");
                check(findButton(screen, "Analyser XPAR:EF") == null
                        && findButton(screen, "Analyser XBRU:EF") == null
                        && findButton(screen, "Analyser un historique autorisé") == null,
                        "Editing a query removes the old local analysis routes before the next search");
                var conflicting = new java.util.ArrayList<>(localFixture.index().search("EF").entries());
                conflicting.add(new LocalAssetIndex.Entry("Autre identité", "EF", "XPAR", "ZZ0000000001", ""));
                var ambiguousRegistry = new LocalAssetRegistry(new LocalAssetIndex(conflicting), "Fixture synthétique", "");
                assetScreen.installRegistry(ambiguousRegistry);
                assetScreen.showLocalResults(ambiguousRegistry.index().search("EF"));
                check(containsText(screen, "Clé ambiguë dans le registre")
                        && findButton(screen, "Analyser XPAR:EF") == null
                        && findButton(screen, "Analyser XBRU:EF") != null
                        && findButton(screen, "Analyser un historique autorisé") != null,
                        "Conflicting registry identities cannot open a falsely specific history route");
                assetScreen.showLocalResults(ambiguousRegistry.index().search("ZZ0000000001"));
                check(containsText(screen, "Clé ambiguë dans le registre")
                        && findButton(screen, "Analyser XPAR:EF") == null,
                        "Filtering to one ISIN cannot erase the collision in the full registry");
                var twseEntries = new java.util.ArrayList<LocalAssetIndex.Entry>();
                twseEntries.add(new LocalAssetIndex.Entry("Fixture Alpha", "2330", "XTAI", "", ""));
                twseEntries.add(new LocalAssetIndex.Entry("Fixture Beta", "2317", "XTAI", "", ""));
                twseEntries.add(new LocalAssetIndex.Entry("Fixture Gamma", "2454", "XTAI", "", ""));
                twseEntries.add(new LocalAssetIndex.Entry("Fixture autre place", "2330", "XNYS", "", ""));
                twseEntries.add(new LocalAssetIndex.Entry("Fixture non vérifiée", "9999", "XTAI", "", ""));
                var twseRegistry = new LocalAssetRegistry(new LocalAssetIndex(twseEntries), "Fixture synthétique", "");
                assetScreen.installRegistry(twseRegistry);
                assetScreen.showLocalResults(twseRegistry.index().search("Fixture"));
                check(findButton(screen, "Consulter la clôture officielle XTAI:2330") != null
                        && findButton(screen, "Consulter la clôture officielle XTAI:2317") != null
                        && findButton(screen, "Consulter la clôture officielle XTAI:2454") != null
                        && findButton(screen, "Préparer une position XTAI:2454 / TWD") == null
                        && findButton(screen, "Consulter la clôture officielle XNYS:2330") == null
                        && findButton(screen, "Consulter la clôture officielle XTAI:9999") == null
                        && findButton(screen, "Préparer une position XTAI:2330 / TWD") != null
                        && findButton(screen, "Préparer une position XTAI:2317 / TWD") != null
                        && findButton(screen, "Préparer une position XNYS:2330 / TWD") == null
                        && findButton(screen, "Préparer une position XTAI:9999 / TWD") == null,
                        "Only declared, supported TWSE listing keys offer the official quote route");
                twseEntries.add(new LocalAssetIndex.Entry("Fixture collision", "2330", "XTAI", "", ""));
                var twseCollision = new LocalAssetRegistry(new LocalAssetIndex(twseEntries), "Fixture synthétique", "");
                assetScreen.installRegistry(twseCollision);
                assetScreen.showLocalResults(twseCollision.index().search("Alpha"));
                check(findButton(screen, "Consulter la clôture officielle XTAI:2330") == null,
                        "Filtering cannot hide a TWSE registry collision");
                findButton(screen, "Oublier le registre local").performClick();
                check(!local.isEnabled() && !containsText(screen, "XBRU"), "Clear private registry");
                var pilotQuery = (android.widget.EditText) screen.findViewById(R.id.asset_search_query);
                var pilotButton = findButton(screen, "Rechercher dans les trois cotations TWSE");
                check(pilotButton.isEnabled(), "Pilot lookup without a registry");
                pilotQuery.setText("TSMC");
                pilotQuery.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
                check(findButton(screen, "Ouvrir la cotation TWSE XTAI:2330") != null
                        && findButton(screen, "Analyser un historique XTAI:2330 / TWD") != null
                        && findButton(screen, "Préparer une position XTAI:2330 / TWD") != null
                        && containsText(screen, "Aucun cours chargé")
                        && findButton(screen, "Rechercher dans Wikidata").isEnabled()
                        && !containsText(screen, "Recherche…"), "Keyboard exact name resolves the local listing without online search");
                pilotQuery.setText("TSMC ADR");
                check(findButton(screen, "Ouvrir la cotation TWSE XTAI:2330") == null
                        && findButton(screen, "Analyser un historique XTAI:2330 / TWD") == null
                        && findButton(screen, "Préparer une position XTAI:2330 / TWD") == null,
                        "Editing a pilot query immediately removes routes for the previous listing");
                pilotQuery.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
                check(pilotQuery.getError() != null
                        && findButton(screen, "Ouvrir la cotation TWSE XTAI:2330") == null
                        && findButton(screen, "Rechercher dans Wikidata").isEnabled()
                        && !containsText(screen, "Recherche…"), "Unknown keyboard lookup neither infers an ADR nor sends it online");
                pilotButton.performClick();
                check(findButton(screen, "Ouvrir la cotation TWSE XTAI:2330") == null
                        && findButton(screen, "Analyser un historique XTAI:2330 / TWD") == null
                        && findButton(screen, "Préparer une position XTAI:2330 / TWD") == null
                        && containsText(screen, "Aucune correspondance exacte"), "ADR is not inferred as TWSE");
                pilotQuery.setText("Hon Hai");
                pilotButton.performClick();
                check(findButton(screen, "Ouvrir la cotation TWSE XTAI:2317") != null
                        && findButton(screen, "Analyser un historique XTAI:2317 / TWD") != null
                        && findButton(screen, "Préparer une position XTAI:2317 / TWD") != null, "Second pilot listing");
                pilotQuery.setText("MediaTek");
                pilotQuery.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
                check(findButton(screen, "Ouvrir la cotation TWSE XTAI:2454") != null
                        && findButton(screen, "Analyser un historique XTAI:2454 / TWD") != null
                        && findButton(screen, "Préparer une position XTAI:2454 / TWD") == null,
                        "MediaTek exact lookup opens descriptive quote and history only");
                search.finish();
            });
            var selectionPrefs = getTargetContext().getSharedPreferences("private_positions", Context.MODE_PRIVATE);
            var positionsBeforeSelection = selectionPrefs.getAll();
            Activity pilotPosition = startActivitySync(PositionsActivity.forPilotSelection(getTargetContext(), "XTAI:2317")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(() -> {
                View root = pilotPosition.getWindow().getDecorView();
                check(containsText(root, "XTAI:2317 TWD")
                        && containsText(root, "Aucune nouvelle clôture associée")
                        && findButton(root, "Enregistrer la position") != null,
                        "Position route opens explicit form without automatic association");
                check(selectionPrefs.getAll().equals(positionsBeforeSelection), "Opening position route writes nothing");
                pilotPosition.finish();
            });
            boolean invalidPilotPosition = false;
            try { PositionsActivity.forPilotSelection(getTargetContext(), "NYSE:TSM"); }
            catch (IllegalArgumentException expected) { invalidPilotPosition = true; }
            check(invalidPilotPosition, "ADR cannot enter position pilot route");
            Activity pilotQuote = startActivitySync(TwseQuoteActivity.forPilotSelection(getTargetContext(), "XTAI:2317")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(() -> {
                View root = pilotQuote.getWindow().getDecorView();
                check("2317".contentEquals(((android.widget.EditText) root.findViewById(R.id.twse_quote_code)).getText())
                        && containsText(root, "Cotation choisie dans le pilote TWSE")
                        && !findButton(root, "Associer cette clôture à une position locale").isEnabled(),
                        "Pilot route has its own provenance and does not fetch or associate");
                var field = (android.widget.EditText) root.findViewById(R.id.twse_quote_code);
                var analysis = findButton(root, "Analyser un historique autorisé pour ce code");
                check(analysis != null && analysis.isEnabled(), "Selected quote offers a separate history import");
                field.setText("9999");
                check(!analysis.isEnabled(), "Edited unsupported code cannot open pilot analysis");
                field.setText("2330");
                check(analysis.isEnabled(), "Edited supported code enables the current listing");
                field.setText("");
                check(!analysis.isEnabled(), "Clearing quote code removes the history route");
                pilotQuote.finish();
            });
            Activity twse = startActivitySync(new Intent(getTargetContext(), TwseQuoteActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(() -> {
                View content = twse.getWindow().getDecorView();
                check(containsText(content, "Lire la dernière séance publiée"), "TWSE quote manual fetch");
                check(containsText(content, "Open Government Data License v1.0"), "TWSE attribution in app");
                android.widget.Button association = findButton(content, "Associer cette clôture à une position locale");
                check(association != null && !association.isEnabled(), "No association before a verified quote");
                check(!findButton(content, "Analyser un historique autorisé pour ce code").isEnabled(),
                        "No history route before a supported code is entered");
                twse.finish();
            });
            for (String key : new String[]{"XTAI:2330", "XTAI:2317", "XTAI:2454", "XNYS:2330"}) {
                Activity routed = startActivitySync(TwseQuoteActivity.forRegistrySelection(getTargetContext(), key)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                runOnMainSync(() -> {
                    View screen = routed.getWindow().getDecorView();
                    var field = (android.widget.EditText) screen.findViewById(R.id.twse_quote_code);
                    String expected = key.startsWith("XTAI:") ? key.substring(5) : "";
                    check(field.getText().toString().equals(expected), "Exact TWSE selection prefill");
                    check(findButton(screen, "Lire la dernière séance publiée").isEnabled()
                            && !findButton(screen, "Associer cette clôture à une position locale").isEnabled(),
                            "Route opens without fetching or associating a quote");
                    routed.finish();
                });
            }
            Activity positions = startActivitySync(new Intent(getTargetContext(), PositionsActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(() -> {
                check(containsText(positions.getWindow().getDecorView(), "Enregistrer la position"), "Positions screen");
                positions.finish();
            });
            Activity backup = startActivitySync(new Intent(getTargetContext(), PositionsBackupActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runOnMainSync(() -> {
                View screen = backup.getWindow().getDecorView();
                check(findButton(screen, "Vérifier une sauvegarde sans restauration").isEnabled()
                        && findButton(screen, "Restaurer sans écraser les positions").isEnabled(),
                        "Read-only backup verification and restoration are separate actions");
                backup.finish();
            });
            result.putString("ORION_RUNTIME_OK", "1");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable t) {
            result.putString("ORION_RUNTIME_ERROR", android.util.Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
