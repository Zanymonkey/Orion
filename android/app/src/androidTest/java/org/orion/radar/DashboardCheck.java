package org.orion.radar;

import android.view.View;
import android.view.ViewGroup;
import java.time.Instant;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/** Fixtures for navigation, system insets and public headline freshness. */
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

    static void checkInsets(android.app.Activity activity) {
        if (android.os.Build.VERSION.SDK_INT < 35) return;
        ViewGroup content = activity.findViewById(android.R.id.content);
        View frame = content.getChildAt(0);
        android.view.WindowInsets window = frame.getRootWindowInsets();
        if (window == null) throw new AssertionError("Android did not supply the window insets");
        var edges = window.getInsets(android.view.WindowInsets.Type.systemBars()
                | android.view.WindowInsets.Type.displayCutout());
        if (frame.getPaddingTop() < edges.top || frame.getPaddingBottom() < edges.bottom
                || frame.getPaddingLeft() < edges.left || frame.getPaddingRight() < edges.right)
            throw new AssertionError("Dashboard content overlaps Android system bars");
    }
}
