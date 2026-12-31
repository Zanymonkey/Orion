package org.orion.radar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.widget.LinearLayout;

/** Decorative sweep only. No fabricated time series, prices or buy signals. */
final class RadarPanel extends LinearLayout {
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private Shader background, glow, sweep;
    private float radius, cx, cy;

    RadarPanel(Context c) {
        super(c);
        setOrientation(VERTICAL);
        setWillNotDraw(false);
        setBackground(OrionUi.shape(c, 0xff122932, 24, 0));
        setClipToOutline(true);
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w == 0 || h == 0) return;
        float corner = OrionUi.dp(getContext(), 24);
        clip.reset();
        clip.addRoundRect(0, 0, w, h, corner, corner, Path.Direction.CW);
        radius = Math.min(w * .29f, h * .55f);
        cx = w * .80f;
        cy = Math.min(h * .37f, radius * .85f);
        background = new LinearGradient(0, 0, w, h, new int[]{0xff13363b,0xff103038,0xff0f202e},
                null, Shader.TileMode.CLAMP);
        glow = new RadialGradient(cx, cy, radius * 1.18f, 0x5624c4a0, 0x0024c4a0, Shader.TileMode.CLAMP);
        sweep = new SweepGradient(cx, cy, new int[]{0x006fffe4, 0x006fffe4, 0x6a6fffe4, 0x006fffe4},
                new float[]{0f, .73f, .999f, 1f});
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (radius <= 0) return;
        int saved = canvas.save();
        canvas.clipPath(clip);
        brush.setStyle(Paint.Style.FILL);
        brush.setShader(background);
        canvas.drawPaint(brush);
        brush.setShader(glow);
        canvas.drawPaint(brush);
        canvas.rotate(-37, cx, cy);
        brush.setShader(sweep);
        canvas.drawCircle(cx, cy, radius, brush);
        brush.setShader(null);
        brush.setStyle(Paint.Style.STROKE);
        brush.setStrokeWidth(radius * .008f);
        brush.setColor(0x387dfde0);
        for (int ring = 1; ring <= 4; ring++) canvas.drawCircle(cx, cy, radius * ring / 4, brush);
        for (int tick = 0; tick < 72; tick++) {
            if (tick % 9 == 0) canvas.drawLine(cx, cy, cx + radius, cy, brush);
            canvas.drawLine(cx + radius * (tick % 3 == 0 ? .948f : .98f), cy, cx + radius, cy, brush);
            canvas.rotate(5, cx, cy);
        }
        brush.setColor(0xc180ffe2);
        brush.setStrokeWidth(radius * .015f);
        canvas.drawLine(cx, cy, cx + radius, cy, brush);
        brush.setStyle(Paint.Style.FILL);
        brush.setColor(OrionUi.MINT);
        canvas.drawCircle(cx, cy, radius * .038f, brush);
        canvas.restoreToCount(saved);
    }
}
