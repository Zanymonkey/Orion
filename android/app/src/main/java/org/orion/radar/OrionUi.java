package org.orion.radar;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared system-bar protection and small, dependency-free native controls. */
final class OrionUi {
    static final int INK = 0xff090f19, SURFACE = 0xff121c2a, LINE = 0xff223042;
    static final int WHITE = 0xfff5f8fe, SOFT = 0xffa5b6cc, MINT = 0xff68efcf, AMBER = 0xffffc477;
    static final int FULL = -1, WRAP = -2;
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    private OrionUi() {}

    static void install(Activity activity, View container) {
        container.setBackgroundColor(INK);
        // API 35 enforces edge-to-edge. Older releases already inset the content.
        if (Build.VERSION.SDK_INT >= 35) {
            container.setOnApplyWindowInsetsListener((view, insets) -> {
                var safe = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return insets;
            });
        }
        activity.setContentView(container);
    }

    static int dp(Context c, int value) {
        return Math.round(c.getResources().getDisplayMetrics().density * value);
    }

    static void pad(View v, int x, int y) {
        int h = dp(v.getContext(), x), w = dp(v.getContext(), y);
        v.setPadding(h, w, h, w);
    }

    static LinearLayout box(Context c, boolean row) {
        LinearLayout result = new LinearLayout(c);
        result.setOrientation(row ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        if (row) result.setGravity(Gravity.CENTER_VERTICAL);
        return result;
    }

    static <T extends View> T add(LinearLayout parent, T view, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(FULL, WRAP);
        lp.topMargin = dp(parent.getContext(), top);
        parent.addView(view, lp);
        return view;
    }

    static void fill(LinearLayout row, View v) {
        row.addView(v, new LinearLayout.LayoutParams(0, WRAP, 1));
    }

    static GradientDrawable shape(Context c, int color, int radius, int stroke) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(c, radius));
        if (stroke != 0) bg.setStroke(dp(c, 1), stroke);
        return bg;
    }

    static RippleDrawable tap(Context c, int color, int radius, int stroke) {
        return new RippleDrawable(ColorStateList.valueOf(0x2568efcf),
                shape(c, color, radius, stroke), shape(c, WHITE, radius, 0));
    }

    static void type(TextView view, float size, int color, boolean strong) {
        view.setTextColor(color);
        view.setTextSize(size);
        view.setIncludeFontPadding(false);
        view.setTypeface(strong ? MEDIUM : Typeface.DEFAULT);
        view.setLineSpacing(dp(view.getContext(), 2), 1f);
    }

    static TextView text(Context c, String label, float size, int color, boolean strong) {
        TextView value = new TextView(c);
        value.setText(label);
        type(value, size, color, strong);
        return value;
    }

    static Button button(Context c, String label) {
        Button b = new Button(c);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(dp(c, 48));
        b.setMinimumHeight(dp(c, 48));
        b.setAllCaps(false);
        b.setLetterSpacing(0);
        b.setText(label);
        b.setStateListAnimator(null);
        b.setElevation(0);
        type(b, 15, WHITE, true);
        b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},
                new int[]{0xff91a0b6, WHITE}));
        b.setBackground(tap(c, SURFACE, 14, LINE));
        pad(b, 14, 12);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(FULL, WRAP);
        lp.topMargin = dp(c, 9);
        b.setLayoutParams(lp);
        return b;
    }

    static void primary(Button action) {
        action.setBackground(tap(action.getContext(), MINT, 14, 0));
        action.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},
                new int[]{0xff41665e, INK}));
    }

    static void input(android.widget.EditText field) {
        Context c = field.getContext();
        field.setBackground(shape(c, SURFACE, 14, LINE));
        field.setTextSize(16);
        field.setTextColor(WHITE);
        field.setHintTextColor(SOFT);
        field.setMinimumHeight(dp(c, 50));
        pad(field, 14, 14);
    }

    static void note(TextView label) {
        type(label, 14, SOFT, false);
        pad(label, 0, 9);
    }

    /** A disclosure never opts in, performs I/O or changes a saved setting. */
    static LinearLayout fold(LinearLayout parent, String label) {
        Context c = parent.getContext();
        Button header = add(parent, button(c, label), 10);
        header.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        header.setTextColor(SOFT);
        header.setBackground(tap(c, 0, 12, LINE));
        LinearLayout body = add(parent, box(c, false), 0);
        body.setVisibility(View.GONE);
        Runnable sync = () -> {
            boolean open = body.getVisibility() == View.VISIBLE;
            header.setContentDescription((open ? "Replier · " : "Déplier · ") + label);
            header.setCompoundDrawables(null, null, icon(c, open ? Icon.LESS : Icon.MORE, MINT, 18), null);
        };
        sync.run();
        header.setOnClickListener(v -> {
            body.setVisibility(body.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            sync.run();
        });
        return body;
    }

    static String local(java.time.Instant instant) {
        return instant == null ? "Date inconnue" : instant.atZone(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yy · HH:mm", java.util.Locale.FRANCE));
    }

    enum Icon { ORBIT, REFRESH, SETTINGS, SEARCH, NEXT, HOME, CHART, BELL, WALLET, BACK, MORE, LESS }

    static Drawable icon(Context c, Icon icon, int color, int size) {
        int px = dp(c, size);
        Drawable d = new Drawable() {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();
            @Override public int getIntrinsicWidth() { return px; }
            @Override public int getIntrinsicHeight() { return px; }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
            @Override public void setAlpha(int alpha) { p.setAlpha(alpha); }
            @Override public void setColorFilter(ColorFilter filter) { p.setColorFilter(filter); }

            @Override public void draw(Canvas g) {
                int save = g.save();
                g.translate(getBounds().left, getBounds().top);
                g.scale(px / 24f, px / 24f);
                p.setStyle(Paint.Style.STROKE);
                p.setColor(color);
                p.setStrokeWidth(1.75f);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
                path.reset();
                switch (icon) {
                    case ORBIT -> {
                        g.rotate(-36, 12, 12);
                        p.setStrokeWidth(2.6f);
                        g.drawCircle(12, 12, 8, p);
                        p.setStrokeWidth(1.2f);
                        g.drawOval(.4f, 9.1f, 23.6f, 14.9f, p);
                        p.setStyle(Paint.Style.FILL);
                        g.drawCircle(18.6f, 14.4f, 2.2f, p);
                    }
                    case REFRESH -> {
                        g.drawArc(4,4,20,20,18,142,false,p);
                        g.drawArc(4,4,20,20,198,142,false,p);
                        path.moveTo(15,9); path.lineTo(20,9); path.lineTo(20,4);
                        path.moveTo(9,15); path.lineTo(4,15); path.lineTo(4,20);
                    }
                    case SETTINGS -> {
                        g.drawLine(3,7,6,7,p); g.drawCircle(9,7,3,p); g.drawLine(12,7,21,7,p);
                        g.drawLine(3,17,12,17,p); g.drawCircle(15,17,3,p); g.drawLine(18,17,21,17,p);
                    }
                    case MORE, LESS -> {
                        g.drawLine(4,12,20,12,p);
                        if (icon == Icon.MORE) g.drawLine(12,4,12,20,p);
                    }
                    case SEARCH -> { g.drawCircle(10,10,6.6f,p); g.drawLine(15,15,21,21,p); }
                    case NEXT -> { path.moveTo(9,6); path.lineTo(15,12); path.lineTo(9,18); }
                    case BACK -> { path.moveTo(11,5); path.lineTo(4,12); path.lineTo(11,19); g.drawLine(4,12,21,12,p); }
                    case HOME -> {
                        path.moveTo(3,10); path.lineTo(12,3); path.lineTo(21,10);
                        path.lineTo(21,20); path.lineTo(3,20); path.close();
                        g.drawLine(10,16,14,16,p);
                    }
                    case CHART -> {
                        g.drawLine(3,3,3,21,p); g.drawLine(3,21,21,21,p);
                        path.moveTo(7,15); path.lineTo(11,10); path.lineTo(14,13); path.lineTo(21,5);
                    }
                    case BELL -> {
                        path.moveTo(4,17); path.lineTo(6,13); path.lineTo(6,9);
                        path.cubicTo(6,1,18,1,18,9); path.lineTo(18,13); path.lineTo(20,17); path.close();
                        g.drawArc(10,17,14,21,25,130,false,p);
                    }
                    case WALLET -> {
                        g.drawRoundRect(3,6,21,20,3,3,p);
                        path.moveTo(4,7); path.lineTo(16,3); path.lineTo(17,6);
                        g.drawRoundRect(14,11,21,15,2,2,p);
                    }
                }
                g.drawPath(path,p);
                g.restoreToCount(save);
            }
        };
        d.setBounds(0, 0, px, px);
        return d;
    }
}
