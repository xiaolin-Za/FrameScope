package local.calmpad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Multi-series Android-native trend chart for remote host dashboards. */
final class RemoteTrendChartView extends View {
    private static final class Series {
        final String name;
        final int color;
        final float[] values;
        int size;
        Series(String name, int color, int capacity) {
            this.name = name;
            this.color = color;
            this.values = new float[capacity];
        }
        void add(float value) {
            if (size == values.length) {
                System.arraycopy(values, 1, values, 0, values.length - 1);
                size--;
            }
            values[size++] = value;
        }
    }

    private final String title;
    private final int capacity;
    private final float fixedMin, fixedMax;
    private final List<Series> series = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    private final long[] stamps;
    private int stampCount;
    private long lastArrivalWall;
    private long lastIntervalMs;

    RemoteTrendChartView(Context context, String title, int capacity, float fixedMin, float fixedMax) {
        super(context);
        this.title = title;
        this.capacity = capacity;
        this.fixedMin = fixedMin;
        this.fixedMax = fixedMax;
        this.d = context.getResources().getDisplayMetrics().density;
        this.stamps = new long[capacity];
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xff0b1b16); bg.setCornerRadius(p(18)); setBackground(bg);
        setWillNotDraw(false);
        ChartMotion.register(this);
    }

    private float p(float value) { return value * d; }

    void addSeries(String name, int color) { series.add(new Series(name, color, capacity)); }

    void addValues(float... values) {
        long now = SystemClock.elapsedRealtime();
        if (lastArrivalWall > 0L) {
            long gap = now - lastArrivalWall;
            if (gap > 0L) lastIntervalMs = gap > 5000L ? 0L : gap;
        }
        lastArrivalWall = now;
        if (stampCount == capacity) {
            System.arraycopy(stamps, 1, stamps, 0, capacity - 1);
            stampCount--;
        }
        stamps[stampCount++] = now;
        for (int i = 0; i < series.size(); i++) {
            series.get(i).add(i < values.length ? values[i] : Float.NaN);
        }
        postInvalidateOnAnimation();
    }

    void clear() {
        for (Series s : series) s.size = 0;
        stampCount = 0;
        lastArrivalWall = 0L;
        lastIntervalMs = 0L;
        postInvalidateOnAnimation();
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float left = p(48), right = w - p(16), top = p(58), bottom = h - p(25);
        boolean smooth = ChartMotion.smooth(getContext());
        int sampleCount = series.isEmpty() ? 0 : series.get(0).size;
        int timedCount = Math.min(stampCount, sampleCount);
        long targetWall = 0L;
        ChartPlayback.Frame frame = null;
        if (smooth && timedCount > 0) {
            targetWall = SystemClock.elapsedRealtime() - ChartMotion.delayFor(lastIntervalMs);
            frame = ChartPlayback.locate(stamps, timedCount, targetWall);
        }
        float dataMin = 0, dataMax = 0;
        for (Series s : series) {
            if (frame == null) {
                for (int i = 0; i < s.size; i++) {
                    float v = s.values[i];
                    if (!Float.isFinite(v)) continue;
                    dataMin = Math.min(dataMin, v); dataMax = Math.max(dataMax, v);
                }
            } else {
                int last = Math.min(frame.index, s.size - 1);
                for (int i = 0; i <= last; i++) {
                    float v = s.values[i];
                    if (!Float.isFinite(v)) continue;
                    dataMin = Math.min(dataMin, v); dataMax = Math.max(dataMax, v);
                }
                if (frame.fraction > 0f && frame.index + 1 < s.size) {
                    float v = ChartPlayback.lerp(s.values[frame.index], s.values[frame.index + 1], frame.fraction);
                    if (Float.isFinite(v)) {
                        dataMin = Math.min(dataMin, v); dataMax = Math.max(dataMax, v);
                    }
                }
            }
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
            float last = frame == null
                    ? (s.size > 0 ? s.values[s.size - 1] : Float.NaN)
                    : ChartPlayback.valueAt(s.values, s.size, frame);
            paint.setColor(s.color);
            c.drawCircle(lx + p(4), p(39), p(3.2f), paint);
            paint.setColor(0xffb7cbc1);
            String label = s.name + " " + (Float.isFinite(last)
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
            if (frame == null) {
                for (int i = 0; i < s.size; i++) {
                    float v = s.values[i];
                    if (!Float.isFinite(v)) { open = false; continue; }
                    any = true;
                    float x = right - (s.size - 1 - i) * spacing;
                    if (x < left) x = left;
                    float clamped = Math.max(min, Math.min(max, v));
                    float y = bottom - (clamped - min) / span * (bottom - top);
                    if (!open) { path.moveTo(x, y); open = true; } else path.lineTo(x, y);
                }
            } else {
                int last = Math.min(frame.index, s.size - 1);
                for (int i = 0; i <= last; i++) {
                    float v = s.values[i];
                    if (!Float.isFinite(v)) { open = false; continue; }
                    any = true;
                    float x = right - (frame.position - i) * spacing;
                    x = Math.max(left, Math.min(right, x));
                    float clamped = Math.max(min, Math.min(max, v));
                    float y = bottom - (clamped - min) / span * (bottom - top);
                    if (!open) { path.moveTo(x, y); open = true; } else path.lineTo(x, y);
                }
                if (frame.fraction > 0f && frame.index + 1 < s.size) {
                    float v = ChartPlayback.lerp(s.values[frame.index], s.values[frame.index + 1], frame.fraction);
                    if (Float.isFinite(v)) {
                        any = true;
                        float clamped = Math.max(min, Math.min(max, v));
                        float y = bottom - (clamped - min) / span * (bottom - top);
                        if (!open) { path.moveTo(right, y); open = true; } else path.lineTo(right, y);
                    }
                }
            }
            c.drawPath(path, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        if (!any) {
            paint.setColor(0xff7b9a8e); paint.setTextSize(p(12));
            String empty = "等待受测端数据…";
            c.drawText(empty, left + ((right - left) - paint.measureText(empty)) / 2, top + (bottom - top) / 2, paint);
        }
        if (smooth && frame != null && timedCount >= 2 && targetWall < stamps[timedCount - 1]) {
            postInvalidateOnAnimation();
        }
    }

    private static float niceMax(float value) {
        if (value <= 3) return (float) (Math.ceil(value * 2) / 2.0);
        if (value <= 10) return (float) Math.ceil(value);
        float step = value <= 30 ? 5 : value <= 120 ? 15 : value <= 240 ? 30 : 60;
        return (float) Math.ceil(value / step) * step;
    }
}
