package org.orion.radar;

import android.app.Activity;
import android.app.Instrumentation;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.TextView;

/** No external test dependencies; only runs in the separate test APK. */
public final class RuntimeSmoke extends Instrumentation {
    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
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
    @Override public void onStart() {
        Bundle result = new Bundle();
        Activity activity = null;
        try {
            Intent intent = new Intent(getTargetContext(), MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity = startActivitySync(intent);
            final Activity a = activity;
            final Throwable[] error = {null};
            runOnMainSync(() -> {
                try {
                    View content = a.getWindow().getDecorView();
                    check(containsText(content, "ORION"), "Activity title");
                    check(containsText(content, "Actualiser radar"), "Refresh button");
                    boolean provider = AppWidgetManager.getInstance(a).getInstalledProviders().stream()
                        .anyMatch(p -> new ComponentName(a, OrionWidget.class).equals(p.provider));
                    check(provider, "Widget provider not registered");
                    for (int page = 0; page < WidgetStatus.PAGE_COUNT; page++) {
                        View v = OrionWidget.views(a, 100000 + page, page).apply(a, new FrameLayout(a));
                        TextView title = v.findViewById(R.id.title);
                        TextView body = v.findViewById(R.id.body);
                        check(title != null && title.getText().toString().equals("ORION · " + OrionWidget.PAGES[page]), "Widget title " + page);
                        check(body != null && body.getText().length() > 0, "Widget body " + page);
                        check(v.findViewById(R.id.next) != null, "Widget navigation " + page);
                    }
                    CheckBox option = findOption(content, OrionWidget.PAGES[1]);
                    check(option != null && option.isChecked(), "Default page option");
                    option.performClick();
                    int mask = a.getSharedPreferences(OrionWidget.SETTINGS, android.content.Context.MODE_PRIVATE)
                        .getInt(OrionWidget.PAGE_MASK, WidgetStatus.ALL_PAGES);
                    check((mask & 2) == 0 && WidgetStatus.nextPage(0, mask) == 2, "Page selection persisted");
                    option.performClick();
                } catch (Throwable t) { error[0] = t; }
            });
            if (error[0] != null) throw new AssertionError(error[0]);
            result.putString("ORION_RUNTIME_OK", "1");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable t) {
            result.putString("ORION_RUNTIME_ERROR", android.util.Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
