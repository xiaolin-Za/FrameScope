package local.calmpad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Small, self-contained canvas views for the Ignite GPU lab. */
final class IgniteViews {
    private IgniteViews() {
    }
}

class IgniteMark extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final Paint logoStroke = new Paint(Paint.ANTI_ALIAS_FLAG);

    IgniteMark(Context context) {
        super(context);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float inset = w * 0.035f;
        box.set(inset, inset, w - inset, h - inset);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(inset, inset, w - inset, h - inset,
                new int[]{0xff0c594e, 0xff062e2c, 0xff0b3f39}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(box, w * 0.28f, w * 0.28f, paint);
        paint.setShader(null);
        logoStroke.setStyle(Paint.Style.STROKE);
        logoStroke.setStrokeWidth(w * 0.026f);
        logoStroke.setColor(0x40fff3d0);
        canvas.drawRoundRect(new RectF(inset + w * 0.035f, inset + w * 0.035f,
                w - inset - w * 0.035f, h - inset - w * 0.035f),
                w * 0.235f, w * 0.235f, logoStroke);
        Path flame = new Path();
        flame.moveTo(w * 0.55f, h * 0.13f);
        flame.cubicTo(w * 0.64f, h * 0.29f, w * 0.82f, h * 0.42f, w * 0.80f, h * 0.63f);
        flame.cubicTo(w * 0.79f, h * 0.82f, w * 0.65f, h * 0.91f, w * 0.49f, h * 0.91f);
        flame.cubicTo(w * 0.30f, h * 0.91f, w * 0.19f, h * 0.77f, w * 0.22f, h * 0.59f);
        flame.cubicTo(w * 0.25f, h * 0.44f, w * 0.38f, h * 0.36f, w * 0.39f, h * 0.23f);
        flame.cubicTo(w * 0.47f, h * 0.29f, w * 0.53f, h * 0.35f, w * 0.52f, h * 0.46f);
        flame.cubicTo(w * 0.62f, h * 0.38f, w * 0.62f, h * 0.24f, w * 0.55f, h * 0.13f);
        paint.setShader(new LinearGradient(w * 0.25f, h * 0.2f, w * 0.72f, h * 0.92f,
                new int[]{0xffffd27b, 0xffffa257, 0xfff06d48}, null, Shader.TileMode.CLAMP));
        canvas.drawPath(flame, paint);
        paint.setShader(null);
        Path core = new Path();
        core.moveTo(w * 0.50f, h * 0.52f);
        core.cubicTo(w * 0.60f, h * 0.63f, w * 0.62f, h * 0.72f, w * 0.55f, h * 0.81f);
        core.cubicTo(w * 0.48f, h * 0.84f, w * 0.37f, h * 0.80f, w * 0.40f, h * 0.69f);
        core.cubicTo(w * 0.42f, h * 0.62f, w * 0.47f, h * 0.59f, w * 0.50f, h * 0.52f);
        paint.setColor(0xddfff4cf);
        canvas.drawPath(core, paint);
    }
}

class IgniteDial extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private float progress = 0f;
    private String center = "待命";
    private String caption = "等待点火";
    private int accent = 0xffffa15c;
    private final float density;

    IgniteDial(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    }

    void setState(float progress, String center, String caption) {
        this.progress = Math.max(0f, Math.min(100f, progress));
        this.center = center == null ? "" : center;
        this.caption = caption == null ? "" : caption;
        invalidate();
    }

    void setAccent(int accent) {
        this.accent = accent;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float size = Math.min(w, h);
        float cx = w / 2f;
        float cy = h / 2f;
        float radius = size * 0.39f;
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x18000000);
        canvas.drawCircle(cx, cy + density * 1.5f, size * 0.45f, paint);
        paint.setColor(0x22ffffff);
        canvas.drawCircle(cx, cy, size * 0.455f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(density * 1.1f);
        paint.setColor(0x33ffffff);
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * 2.0 * i / 48.0 - Math.PI / 2.0;
            float r1 = size * 0.435f;
            float r2 = size * (i % 4 == 0 ? 0.465f : 0.452f);
            canvas.drawLine(cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1,
                    cx + (float) Math.cos(a) * r2, cy + (float) Math.sin(a) * r2, paint);
        }
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(size * 0.049f);
        paint.setColor(0x2effffff);
        canvas.drawArc(oval, -90f, 360f, false, paint);
        if (progress > 0f) {
            paint.setColor(accent);
            canvas.drawArc(oval, -90f, 360f * progress / 100f, false, paint);
            double end = Math.PI * 2.0 * progress / 100.0 - Math.PI / 2.0;
            float ex = cx + (float) Math.cos(end) * radius;
            float ey = cy + (float) Math.sin(end) * radius;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(AppTheme.tone(0xfffff2d9,0xff442f26));
            canvas.drawCircle(ex, ey, size * 0.035f, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(0xfff9fff8);
        paint.setTextSize(size * (center.length() > 5 ? 0.175f : 0.215f));
        canvas.drawText(center, cx, cy + size * 0.022f, paint);
        paint.setTypeface(Typeface.DEFAULT);
        paint.setColor(0xffa9cbc0);
        paint.setTextSize(size * 0.098f);
        canvas.drawText(caption, cx, cy + size * 0.16f, paint);
    }
}

class IgniteTrend extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF background = new RectF();
    private final float density;
    private float[] values = new float[0];
    private long[] times = new long[0];
    private int count;
    private long totalMs;
    private long elapsedMs;
    private long elapsedWall;
    private long lastSampleGapMs;
    private int cursor = -1;
    private int drawableCount;
    private int fillTop = 0x55ff9a5a, fillBottom = 0x08ff9a5a, lineColor = 0xffef7547;
    private int dotHalo = 0x33ef7547, dotInner = AppTheme.tone(0xfffff6e5,0xff442f26), dotCore = 0xffef7547;

    IgniteTrend(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        ChartMotion.register(this);
    }

    void clear(long totalMs) {
        this.totalMs = totalMs;
        elapsedMs = 0;
        elapsedWall = 0L;
        lastSampleGapMs = 0L;
        count = 0;
        cursor = -1;
        drawableCount = 0;
        invalidate();
    }

    void setColors(int fillTop,int fillBottom,int lineColor,int dotHalo,int dotInner,int dotCore) {
        this.fillTop=fillTop;this.fillBottom=fillBottom;this.lineColor=lineColor;
        this.dotHalo=dotHalo;this.dotInner=dotInner;this.dotCore=dotCore;
        invalidate();
    }

    void setSamples(List<GpuEngine.StressSample> samples, long totalMs, long elapsedMs) {
        this.totalMs = Math.max(1L, totalMs);
        this.elapsedMs = elapsedMs;
        int n = samples.size();
        if (values.length < n) {
            values = new float[Math.max(16, n)];
            times = new long[values.length];
        }
        count = n;
        for (int i = 0; i < n; i++) {
            GpuEngine.StressSample sample = samples.get(i);
            values[i] = (float) sample.gflops;
            times[i] = sample.elapsedMs;
        }
        if (n >= 2) {
            long gap = times[n - 1] - times[n - 2];
            if (gap > 0L) lastSampleGapMs = gap;
        }
        elapsedWall = SystemClock.elapsedRealtime();
        invalidate();
    }

    private static String mmss(long ms) {
        long s = Math.max(0, ms / 1000L);
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float left = density * 12f;
        float right = w - density * 12f;
        float top = density * 28f;
        float bottom = h - density * 27f;
        background.set(0, 0, w, h);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(AppTheme.tone(0xfff7f6ee,0xff1b2827));
        canvas.drawRoundRect(background, density * 17f, density * 17f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(density * 1f);
        paint.setColor(AppTheme.tone(0xffe1e7df,0xff243834));
        for (int i = 0; i < 3; i++) {
            float y = top + (bottom - top) * i / 2f;
            canvas.drawLine(left, y, right, y, paint);
        }
        text.setStyle(Paint.Style.FILL);
        text.setColor(AppTheme.tone(0xff788b83,0xffacbfb9));
        text.setTextSize(density * 10.5f);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(mmss(0), left, h - density * 9f, text);
        text.setTextAlign(Paint.Align.RIGHT);
        long end = totalMs > 0 ? totalMs : elapsedMs;
        canvas.drawText(mmss(end), right, h - density * 9f, text);
        if (count == 0) {
            text.setTextAlign(Paint.Align.CENTER);
            text.setColor(AppTheme.tone(0xff82938b,0xffacbfb9));
            text.setTextSize(density * 12f);
            canvas.drawText("点火后，每 0.5 秒画出一个算力点", w / 2f, (top + bottom) / 2f + density * 4f, text);
            return;
        }
        boolean smooth = ChartMotion.smooth(getContext());
        long nowElapsed = elapsedMs;
        if (elapsedWall > 0L) {
            nowElapsed += Math.max(0L, SystemClock.elapsedRealtime() - elapsedWall);
        }
        // A fixed-length stress run knows its end. For an open-ended run the
        // caller updates totalMs alongside elapsedMs, so do not cap between
        // those updates or playback would advance only once per UI tick.
        if (totalMs > elapsedMs) nowElapsed = Math.min(totalMs, nowElapsed);
        long target = smooth
                ? Math.max(0L, nowElapsed - ChartMotion.delayFor(lastSampleGapMs))
                : times[count - 1];
        target = Math.max(times[0], Math.min(times[count - 1], target));
        int shown = 0;
        while (shown < count && times[shown] <= target) shown++;
        drawableCount = shown;
        if (cursor >= shown) cursor = shown - 1;
        boolean hasTail = false;
        float tail = Float.NaN;
        if (smooth && shown < count && target > times[shown - 1]) {
            long gap = times[shown] - times[shown - 1];
            if (gap > 0L) {
                float fraction = Math.max(0f, Math.min(1f, (target - times[shown - 1]) / (float) gap));
                tail = ChartPlayback.lerp(values[shown - 1], values[shown], fraction);
                hasTail = Float.isFinite(tail);
            }
        }
        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        for (int i = 0; i < shown; i++) {
            if (Float.isFinite(values[i])) {
                min = Math.min(min, values[i]);
                max = Math.max(max, values[i]);
            }
        }
        if (hasTail) {
            min = Math.min(min, tail);
            max = Math.max(max, tail);
        }
        if (!Float.isFinite(min) || !Float.isFinite(max)) {
            min = 0f;
            max = 1f;
        }
        if (max - min < Math.max(20f, max * 0.008f)) {
            float mid = (max + min) / 2f;
            float pad = Math.max(15f, max * 0.012f);
            min = mid - pad;
            max = mid + pad;
        } else {
            float pad = (max - min) * 0.18f;
            min -= pad;
            max += pad;
        }
        if (min < 0) min = 0;
        if (max <= min) max = min + 1f;
        float span = max - min;
        float axisSpan = Math.max(density * 100f, totalMs);
        Path line = new Path();
        float lastX = left;
        float lastY = bottom;
        for (int i = 0; i < shown; i++) {
            float x = left + (right - left) * Math.min(1f, times[i] / axisSpan);
            float y = bottom - (values[i] - min) / span * (bottom - top);
            if (i == 0) line.moveTo(x, y);
            else line.lineTo(x, y);
            lastX = x;
            lastY = y;
        }
        if (hasTail) {
            float x = left + (right - left) * Math.min(1f, target / axisSpan);
            float y = bottom - (tail - min) / span * (bottom - top);
            line.lineTo(x, y);
            lastX = x;
            lastY = y;
        }
        Path fill = new Path(line);
        fill.lineTo(lastX, bottom);
        fill.lineTo(left, bottom);
        fill.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, top, 0, bottom,
                new int[]{fillTop, fillBottom}, null, Shader.TileMode.CLAMP));
        canvas.drawPath(fill, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(density * 2.2f);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(lineColor);
        canvas.drawPath(line, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(dotHalo);
        canvas.drawCircle(lastX, lastY, density * 7f, paint);
        paint.setColor(dotInner);
        canvas.drawCircle(lastX, lastY, density * 3.8f, paint);
        paint.setColor(dotCore);
        canvas.drawCircle(lastX, lastY, density * 2.2f, paint);
        if (cursor >= 0 && cursor < shown) {
            float cursorX = left + (right - left) * Math.min(1f, times[cursor] / axisSpan);
            float cursorY = bottom - (values[cursor] - min) / span * (bottom - top);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(density * 1.1f);
            paint.setColor(0x88314f47);
            canvas.drawLine(cursorX, top, cursorX, bottom, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(dotInner);
            canvas.drawCircle(cursorX, cursorY, density * 5.2f, paint);
            paint.setColor(lineColor);
            canvas.drawCircle(cursorX, cursorY, density * 3.2f, paint);
        }
        text.setColor(AppTheme.tone(0xff5e766e,0xffacbfb9));
        text.setTextSize(density * 10.5f);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(String.format(Locale.US, "%.0f", max), left, density * 17f, text);
        text.setTextAlign(Paint.Align.RIGHT);
        text.setColor(0xff8b9a94);
        if (cursor >= 0 && cursor < shown) {
            canvas.drawText(String.format(Locale.US, "回看 %s · %.0f GFLOPS",
                    mmss(times[cursor]), values[cursor]), right, density * 17f, text);
        } else {
            float current = hasTail ? tail : values[shown - 1];
            canvas.drawText(String.format(Locale.US, "当前 %.0f GFLOPS", current),
                    right, density * 17f, text);
        }
        if (smooth && target < times[count - 1]) postInvalidateOnAnimation();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            if (drawableCount <= 0 || count <= 0) return false;
            float left = density * 12f, right = getWidth() - density * 12f;
            float fraction = Math.max(0f, Math.min(1f,
                    (event.getX() - left) / Math.max(1f, right - left)));
            long axisSpan = Math.max((long) (density * 100f), totalMs > 0 ? totalMs : elapsedMs);
            long target = (long) (fraction * axisSpan);
            int best = 0;
            long distance = Long.MAX_VALUE;
            for (int i = 0; i < drawableCount; i++) {
                long d = Math.abs(times[i] - target);
                if (d < distance) { distance = d; best = i; }
            }
            if (cursor != best) { cursor = best; invalidate(); }
            return true;
        }
        return action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                || super.onTouchEvent(event);
    }
}

/**
 * Compact last-60-sample chart used by the live hardware status card.
 * Independently coloured series share one scale; NaN breaks a line.
 * Most charts use two series, while the CPU frequency chart passes eight.
 */
class IgniteHistoryChart extends View {
    static final int CAPACITY = 60;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF background = new RectF();
    private final float[][] series;
    private final int[] colors;
    private final float density;
    private final String unit;
    private final int decimals;
    private final boolean zeroBased;
    private final boolean percentScale;
    private final float minFullScale;
    private final long[] stamps = new long[CAPACITY];
    private int count;
    private long lastArrivalWall;
    private long lastIntervalMs;

    IgniteHistoryChart(Context context, int colorA, int colorB, String unit, int decimals,
                       boolean zeroBased, boolean percentScale, float minFullScale) {
        this(context, new int[]{colorA, colorB}, unit, decimals, zeroBased, percentScale, minFullScale);
    }

    IgniteHistoryChart(Context context, int[] colors, String unit, int decimals,
                       boolean zeroBased, boolean percentScale, float minFullScale) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        this.colors = colors == null ? new int[0] : colors.clone();
        this.series = new float[this.colors.length][CAPACITY];
        this.unit = unit;
        this.decimals = decimals;
        this.zeroBased = zeroBased;
        this.percentScale = percentScale;
        this.minFullScale = minFullScale;
        ChartMotion.register(this);
    }

    void add(float first, float second) {
        add(new float[]{first, second});
    }

    void add(float[] sample) {
        long now = SystemClock.elapsedRealtime();
        if (lastArrivalWall > 0L) {
            long gap = now - lastArrivalWall;
            if (gap > 0L) lastIntervalMs = gap;
        }
        lastArrivalWall = now;
        if (count == CAPACITY) {
            for (float[] values : series) System.arraycopy(values, 1, values, 0, CAPACITY - 1);
            System.arraycopy(stamps, 1, stamps, 0, CAPACITY - 1);
            count--;
        }
        for (int k = 0; k < series.length; k++) {
            series[k][count] = sample != null && k < sample.length ? sample[k] : Float.NaN;
        }
        stamps[count] = now;
        count++;
        invalidate();
    }

    void clear() {
        count = 0;
        lastArrivalWall = 0L;
        lastIntervalMs = 0L;
        invalidate();
    }

    private static boolean finite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        background.set(0, 0, w, h);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(0x15ffffff);
        canvas.drawRoundRect(background, density * 16f, density * 16f, paint);
        float left = density * 11f;
        float right = w - density * 11f;
        float top = density * 24f;
        float bottom = h - density * 12f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(density * 1f);
        paint.setColor(0x1fffffff);
        for (int i = 0; i < 3; i++) {
            float y = top + (bottom - top) * i / 2f;
            canvas.drawLine(left, y, right, y, paint);
        }
        float min = Float.MAX_VALUE;
        float max = -Float.MAX_VALUE;
        for (float[] values : series) for (int i = 0; i < count; i++) if (finite(values[i])) {
            min = Math.min(min, values[i]);
            max = Math.max(max, values[i]);
        }
        label.setStyle(Paint.Style.FILL);
        label.setTextSize(density * 10f);
        if (min == Float.MAX_VALUE) {
            label.setColor(0x88c6d8d2);
            label.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("等待遥测采样…", w / 2f, bottom, label);
            return;
        }
        if (percentScale) {
            min = 0f;
            max = 100f;
        } else if (zeroBased) {
            min = 0f;
            max = Math.max(minFullScale, (float) Math.ceil(max * 1.15f));
        } else {
            float pad = Math.max(decimals == 0 ? 1f : 0.1f, (max - min) * 0.15f);
            min -= pad;
            max += pad;
            if (max - min < 0.01f) max = min + 0.01f;
        }
        float span = Math.max(0.001f, max - min);
        boolean smooth = ChartMotion.smooth(getContext());
        long targetWall = 0L;
        ChartPlayback.Frame frame = null;
        if (smooth && count > 0) {
            targetWall = SystemClock.elapsedRealtime() - ChartMotion.delayFor(lastIntervalMs);
            frame = ChartPlayback.locate(stamps, count, targetWall);
            min = Float.MAX_VALUE;
            max = -Float.MAX_VALUE;
            for (float[] values : series) for (int i = 0; i <= frame.index; i++) if (finite(values[i])) {
                min = Math.min(min, values[i]);
                max = Math.max(max, values[i]);
            }
            if (frame.fraction > 0f && frame.index + 1 < count) {
                for (float[] values : series) {
                    float next = ChartPlayback.lerp(values[frame.index], values[frame.index + 1], frame.fraction);
                    if (finite(next)) {
                        min = Math.min(min, next);
                        max = Math.max(max, next);
                    }
                }
            }
            if (min == Float.MAX_VALUE) {
                label.setColor(0x88c6d8d2);
                label.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("等待遥测采样…", w / 2f, bottom, label);
                return;
            }
            if (percentScale) {
                min = 0f;
                max = 100f;
            } else if (zeroBased) {
                min = 0f;
                max = Math.max(minFullScale, (float) Math.ceil(max * 1.15f));
            } else {
                float smoothPad = Math.max(decimals == 0 ? 1f : 0.1f, (max - min) * 0.15f);
                min -= smoothPad;
                max += smoothPad;
                if (max - min < 0.01f) max = min + 0.01f;
            }
            span = Math.max(0.001f, max - min);
        }
        label.setColor(0x88d7e6df);
        label.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(formatAxis(max), right, density * 14f, label);
        label.setColor(0x66d7e6df);
        canvas.drawText(formatAxis(min), right, h - density * 3f, label);
        float step = (right - left) / (CAPACITY - 1f);
        float startX = right - Math.max(0, count - 1) * step;
        for (int k = 0; k < series.length; k++) {
            drawSeries(canvas, series[k], colors[k], startX, step, left, right, top, bottom, min, span, frame);
        }
        if (smooth && count >= 2 && targetWall < stamps[count - 1]) {
            postInvalidateOnAnimation();
        }
    }

    private String formatAxis(float value) {
        String number = String.format(Locale.US, "%." + decimals + "f", value);
        return "%".equals(unit) ? number + "%" : number + " " + unit;
    }

    private void drawSeries(Canvas canvas, float[] values, int color, float startX, float step,
                            float left, float right, float top, float bottom, float min, float span,
                            ChartPlayback.Frame frame) {
        Path path = new Path();
        boolean drawing = false;
        float lastX = 0;
        float lastY = 0;
        int lastIndex = frame == null ? count - 1 : frame.index;
        for (int i = 0; i <= lastIndex; i++) {
            if (!finite(values[i])) {
                drawing = false;
                continue;
            }
            float x = frame == null ? startX + i * step
                    : right - (frame.position - i) * step;
            x = Math.max(left, Math.min(right, x));
            float y = bottom - (Math.max(min, Math.min(min + span, values[i])) - min) / span
                    * (bottom - top);
            if (!drawing) path.moveTo(x, y);
            else path.lineTo(x, y);
            drawing = true;
            lastX = x;
            lastY = y;
        }
        if (frame != null && frame.fraction > 0f && frame.index + 1 < count) {
            float value = ChartPlayback.lerp(values[frame.index], values[frame.index + 1], frame.fraction);
            if (finite(value)) {
                float x = right;
                float y = bottom - (Math.max(min, Math.min(min + span, value)) - min) / span
                        * (bottom - top);
                if (!drawing) path.moveTo(x, y);
                else path.lineTo(x, y);
                drawing = true;
                lastX = x;
                lastY = y;
            }
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(density * 2.1f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
        canvas.drawPath(path, paint);
        if (drawing) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            canvas.drawCircle(lastX, lastY, density * 3.4f, paint);
            paint.setColor(0xfffffff5);
            canvas.drawCircle(lastX, lastY, density * 1.35f, paint);
        }
    }
}
