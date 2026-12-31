package org.orion.radar;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import java.io.File;
import java.io.FileOutputStream;
import java.time.Instant;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/** Real native layout measured on the Android test runner, with synthetic news only. */
final class DashboardCheck {
    private DashboardCheck() {}

    static View action(View v, String suffix) {
        if (v.isShown() && v.getContentDescription() != null
                && v.getContentDescription().toString().endsWith(suffix)) return v;
        if (v instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = action(group.getChildAt(i), suffix);
                if (found != null) return found;
            }
        }
        return null;
    }

    static Map<String, Object> sample(Instant now) throws Exception {
        String[] channels = {"Banques centrales", "Marchés", "Industrie", "Devises", "Énergie"};
        String[] titles = {"Politique monétaire : les prochaines dates à suivre en Europe",
                "Semi-conducteurs : le calendrier des résultats du trimestre",
                "Énergie : les projets de modernisation du réseau électrique"};
        JSONArray articles = new JSONArray();
        JSONArray sources = new JSONArray();
        for (int i = 0; i < channels.length; i++) {
            sources.put(new JSONObject().put("name", channels[i]).put("ok", i < 4)
                    .put("last", i < 4 ? now.toString() : ""));
        }
        for (int i = 0; i < 500; i++) {
            articles.put(new JSONObject().put("id", "sample-" + i).put("title", titles[i % 3])
                    .put("source", channels[i % 3]).put("published", now.minusSeconds(660 + i * 1680L).toString()));
        }
        return Map.of("radar_date", now.toString(), "radar_ok", 4, "radar_total", 5,
                "radar_success", now.toString(), "radar_sources", sources.toString(),
                RadarHeadlines.KEY, new JSONObject().put("checked_at", now.toString())
                        .put("items", articles).toString());
    }

    static void export(Activity host, Instant now, Map<String, Object> sample) throws Exception {
        // Detached view never reads the activity's actual feed, settings or positions.
        HomeDashboard preview = new HomeDashboard(host);
        preview.render(now, sample);
        View root = preview.frame;
        int w = OrionUi.dp(host, 390), h = OrionUi.dp(host, 822);
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h);
        Bitmap bitmap = Bitmap.createBitmap(780, 1644, Bitmap.Config.ARGB_8888);
        try (FileOutputStream stream = new FileOutputStream(new File(host.getCacheDir(), "home.png"))) {
            Canvas canvas = new Canvas(bitmap);
            canvas.scale(780f / w, 1644f / h);
            root.draw(canvas);
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream))
                throw new AssertionError("Android dashboard render failed");
        } finally {
            bitmap.recycle();
        }
    }
}
