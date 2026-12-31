package org.orion.radar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;
import android.widget.LinearLayout;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import static org.orion.radar.OrionUi.*;

/** Either an ordered series of observed closes, or a single close on a stop-to-target scale. */
final class PricePlot extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path(), wash = new Path();
    private final float[] points;
    private final int tint;
    private Shader gradient;

    private PricePlot(Context c, float[] points, int tint) {
        super(c);
        this.points = points;
        this.tint = tint;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    private static String compactDate(PriceResearch.Bar bar) {
        return bar.date().format(DateTimeFormatter.ofPattern("dd MMM yy", Locale.FRANCE));
    }

    static void history(LinearLayout card, List<PriceResearch.Bar> bars) {
        Context c = card.getContext();
        int n = Math.min(60, bars.size());
        List<PriceResearch.Bar> tail = bars.subList(bars.size() - n, bars.size());
        double min = Double.POSITIVE_INFINITY, max = 0;
        for (var b : tail) { min = Math.min(min, b.close()); max = Math.max(max, b.close()); }
        float[] points = new float[n];
        for (int i = 0; i < n; i++)
            points[i] = max == min ? .5f : (float)((tail.get(i).close() - min) / (max - min));
        String range = "Bas " + InvestmentCard.shortPrice(min) + "   ·   Haut " + InvestmentCard.shortPrice(max);
        PricePlot plot = new PricePlot(c, points, 0xff70bcff);
        plot.setContentDescription("Clôtures sur " + n + " séances. " + range);
        card.addView(plot, FULL, dp(c, 86));
        LinearLayout dates = add(card, box(c, true), 1);
        fill(dates, text(c, compactDate(tail.get(0)), 12, SOFT, false));
        dates.addView(text(c, n + " clôtures", 12, WHITE, true));
        var end = text(c, compactDate(tail.get(n - 1)), 12, SOFT, false);
        end.setGravity(android.view.Gravity.END);
        fill(dates, end);
        add(card, text(c, range, 12, SOFT, false), 5);
    }

    static void thresholds(LinearLayout card, PositionBook.Position position, int color) {
        BigDecimal span = position.target().subtract(position.stop());
        float entry = position.entry().subtract(position.stop()).divide(span, MathContext.DECIMAL64).floatValue();
        BigDecimal close = position.quote().close().max(position.stop()).min(position.target());
        float mark = close.subtract(position.stop()).divide(span, MathContext.DECIMAL64).floatValue();
        PricePlot line = new PricePlot(card.getContext(), new float[]{entry, mark}, color);
        line.setContentDescription("Clôture " + position.quote().close().toPlainString()
                + " sur l’échelle du stop à l’objectif, bornée aux deux seuils.");
        card.addView(line, FULL, dp(card.getContext(), 32));
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        if (w == 0 || h == 0 || points.length < 3) return;
        path.reset();
        float inset = dp(getContext(), 7);
        for (int i = 0; i < points.length; i++) {
            float x = inset + (w - 2 * inset) * i / (points.length - 1);
            float y = h - inset - points[i] * (h - 2 * inset);
            if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        wash.set(path);
        wash.lineTo(w - inset, h);
        wash.lineTo(inset, h);
        wash.close();
        gradient = new LinearGradient(0, 0, 0, h, 0x5670bcff, 0x0070bcff, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        float d = getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight();
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStyle(Paint.Style.FILL);
        if (points.length == 2) {
            float x = d * 8, span = w - 2*x, y = h/2, entry = x + span*points[0];
            p.setStrokeWidth(d * 4);
            p.setColor(InvestmentCard.CORAL);
            canvas.drawLine(x, y, entry, y, p);
            p.setColor(MINT);
            canvas.drawLine(entry, y, w-x, y, p);
            p.setColor(WHITE);
            p.setStrokeWidth(2*d);
            canvas.drawLine(entry, y - 6*d, entry, y + 6*d, p);
            marker(canvas, x + span*points[1], y, d);
            return;
        }
        p.setColor(LINE);
        p.setStrokeWidth(d);
        for (int i = 1; i < 4; i++) canvas.drawLine(0, h*i/4, w, h*i/4, p);
        p.setShader(gradient);
        canvas.drawPath(wash, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(tint);
        p.setStrokeWidth(d * 2.3f);
        canvas.drawPath(path, p);
        float inset = dp(getContext(), 7);
        marker(canvas, w-inset, h-inset-points[points.length-1]*(h-2*inset), d);
    }

    private void marker(Canvas g, float x, float y, float density) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(INK);
        g.drawCircle(x,y,7*density,p);
        p.setColor(tint);
        g.drawCircle(x,y,4.7f*density,p);
    }
}
