package local.calmpad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/** Multi-series Android-native trend chart for remote host dashboards. */
final class RemoteTrendChartView extends View {
    private static final class Series {
        final String name;
        final int color;
        final Deque<Float> values = new ArrayDeque<>();
        Series(String name, int color) { this.name = name; this.color = color; }
    }

    private final String title;
    private final int capacity;
    private final float fixedMin, fixedMax;
    private final List<Series> series = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;

    RemoteTrendChartView(Context context, String title, int capacity, float fixedMin, float fixedMax) {
        super(context);
        this.title = title;
        this.capacity = capacity;
        this.fixedMin = fixedMin;
        this.fixedMax = fixedMax;
        this.d = context.getResources().getDisplayMetrics().density;
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xff0b1b16); bg.setCornerRadius(p(18)); setBackground(bg);
        setWillNotDraw(false);
    }

    private float p(float value) { return value * d; }

    void addSeries(String name, int color) { series.add(new Series(name, color)); }

    void addValues(float... values) {
        for (int i = 0; i < series.size(); i++) {
            Series s = series.get(i);
            s.values.addLast(i < values.length ? values[i] : Float.NaN);
            while (s.values.size() > capacity) s.values.removeFirst();
        }
        postInvalidateOnAnimation();
    }

    void clear() {
        for (Series s : series) s.values.clear();
        postInvalidateOnAnimation();
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float left = p(48), right = w - p(16), top = p(58), bottom = h - p(25);
        float dataMin = 0, dataMax = 0;
        for (Series s : series) for (Float boxed : s.values) {
            float v = boxed == null ? Float.NaN : boxed;
            if (!Float.isFinite(v)) continue;
            dataMin = Math.min(dataMin, v); dataMax = Math.max(dataMax, v);
        }
        float min = Float.isFinite(fixedMin) ? fixedMin : (dataMin < 0 ? dataMin : 0);
        float max;
        if (Float.isFinite(fixedMax)) max = fixedMax;
        else if (dataMax > 0) max = niceMax(dataMax * 1.12f);
        else if (dataMin < 0) max = 0;
        else max = Float.isFinite(fixedMin) && fixedMin == 0 ? 60 : 10;
        float span = Math.max(.001f, max - min);

        paint.setTypeface(Typeface.DEFAULT_BOLD); paint.setTextSize(p(13)); paint.setColor(0xffeff8f4);
        c.drawText(title, p(17), p(24), paint);
        float lx = p(17);
        paint.setTypeface(Typeface.DEFAULT); paint.setTextSize(p(10.5f));
        for (Series s : series) {
            Float last = s.values.peekLast();
            paint.setColor(s.color);
            c.drawCircle(lx + p(4), p(39), p(3.2f), paint);
            paint.setColor(0xffb7cbc1);
            String label = s.name + " " + (last != null && Float.isFinite(last)
                    ? String.format(Locale.US, "%.2f", last) : "—");
            c.drawText(label, lx + p(12), p(43), paint);
            paint.measureText(label);
            lx += p(12) + paint.measureText(label) + p(15);
        }
        paint.setTextSize(p(10));
        for (int i = 0; i <= 4; i++) {
            float y = top + (bottom - top) * i / 4f;
            paint.setColor(0xff224039); paint.setStrokeWidth(p(.8f));
            c.drawLine(left, y, right, y, paint);
            float tick = max - span * i / 4f;
            paint.setColor(0xff7e9b8e);
            String text = String.format(Locale.US, span <= 10 ? "%.1f" : "%.0f", tick);
            c.drawText(text, p(7), y + p(3.5f), paint);
        }
        paint.setColor(0xff224039); c.drawLine(left, top, left, bottom, paint);
        paint.setColor(0xff638174);
        c.drawText("-" + capacity + "s", left, h - p(7), paint);
        String now = "现在";
        c.drawText(now, right - paint.measureText(now), h - p(7), paint);
        float spacing = (right - left) / (float) Math.max(1, capacity - 1);
        boolean any = false;
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(p(2)); paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        for (Series s : series) {
            paint.setColor(s.color);
            Path path = new Path();
            boolean open = false;
            int n = s.values.size(), i = 0;
            for (Float boxed : s.values) {
                float v = boxed == null ? Float.NaN : boxed;
                if (!Float.isFinite(v)) { open = false; i++; continue; }
                any = true;
                float x = right - (n - 1 - i) * spacing;
                if (x < left) x = left;
                float clamped = Math.max(min, Math.min(max, v));
                float y = bottom - (clamped - min) / span * (bottom - top);
                if (!open) { path.moveTo(x, y); open = true; } else path.lineTo(x, y);
                i++;
            }
            c.drawPath(path, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        if (!any) {
            paint.setColor(0xff7b9a8e); paint.setTextSize(p(12));
            String empty = "等待受测端数据…";
            c.drawText(empty, left + ((right - left) - paint.measureText(empty)) / 2, top + (bottom - top) / 2, paint);
        }
    }

    private static float niceMax(float value) {
        if (value <= 3) return (float) (Math.ceil(value * 2) / 2.0);
        if (value <= 10) return (float) Math.ceil(value);
        float step = value <= 30 ? 5 : value <= 120 ? 15 : value <= 240 ? 30 : 60;
        return (float) Math.ceil(value / step) * step;
    }
}
