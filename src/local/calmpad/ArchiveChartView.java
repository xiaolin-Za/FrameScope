package local.calmpad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.Locale;

/** Scrubbable point chart for saved benchmark archives. */
final class ArchiveChartView extends View {
    static final class Series {
        final String name;
        final int color;
        final long[] times;
        final float[] values;
        Series(String name, int color, long[] times, float[] values) {
            this.name = name;
            this.color = color;
            this.times = times;
            this.values = values;
        }
    }

    private final ArrayList<Series> series = new ArrayList<>();
    private final String unit;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private long cursorTime = -1L;
    private boolean hasCursor;

    ArchiveChartView(Context context, String unit) {
        super(context);
        this.unit = unit == null ? "" : unit;
        density = context.getResources().getDisplayMetrics().density;
        setContentDescription("可点按或拖动查看某一时刻数据的趋势图");
    }

    void addSeries(String name, int color, long[] times, float[] values) {
        if (times == null || values == null || times.length == 0) return;
        int n = Math.min(times.length, values.length);
        long[] tt = new long[n];
        float[] vv = new float[n];
        System.arraycopy(times, 0, tt, 0, n);
        System.arraycopy(values, 0, vv, 0, n);
        series.add(new Series(name, color, tt, vv));
        invalidate();
    }

    private float timeMax() {
        long end = 1L;
        for (Series s : series) if (s.times.length > 0) end = Math.max(end, s.times[s.times.length - 1]);
        return (float) end;
    }

    private long nearest(Series s, long target) {
        int lo = 0, hi = s.times.length - 1;
        while (lo < hi) {
            int mid = (lo + hi) / 2;
            if (s.times[mid] < target) lo = mid + 1;
            else hi = mid;
        }
        if (lo > 0 && Math.abs(s.times[lo - 1] - target) <= Math.abs(s.times[lo] - target)) lo--;
        return s.times[lo];
    }

    private int nearestIndex(Series s, long target) {
        int lo = 0, hi = s.times.length - 1;
        while (lo < hi) {
            int mid = (lo + hi) / 2;
            if (s.times[mid] < target) lo = mid + 1;
            else hi = mid;
        }
        if (lo > 0 && Math.abs(s.times[lo - 1] - target) <= Math.abs(s.times[lo] - target)) lo--;
        return lo;
    }

    private static String fmtNumber(float value) {
        float abs = Math.abs(value);
        if (abs >= 1000f) return String.format(Locale.US, "%.0f", value);
        if (abs >= 100f) return String.format(Locale.US, "%.1f", value);
        return String.format(Locale.US, "%.2f", value);
    }

    private static String fmtTime(long ms) {
        if (ms < 60000L) return String.format(Locale.US, "%.1f s", ms / 1000.0);
        long s = ms / 1000L;
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float left = d(46), right = w - d(13), top = d(37), bottom = h - d(25);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(d(10.5f));
        paint.setStrokeWidth(d(1));
        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        for (Series s : series) for (float v : s.values) if (Float.isFinite(v)) {
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        if (min == Float.MAX_VALUE) {
            paint.setColor(0xff8a9c94);
            canvas.drawText("这份档案没有记录到该指标的有效点", d(12), d(22), paint);
            return;
        }
        if (max <= min) {
            float padding = Math.max(1f, Math.abs(max) * 0.05f);
            max += padding;
            min -= padding;
        } else {
            float padding = (max - min) * 0.10f;
            max += padding;
            min -= padding;
        }
        float span = Math.max(0.0001f, max - min);
        float end = timeMax();
        paint.setColor(0xffe0e8e2);
        for (int i = 0; i <= 3; i++) {
            float y = top + (bottom - top) * i / 3f;
            canvas.drawLine(left, y, right, y, paint);
            paint.setColor(0xff6b8178);
            float tick = max - span * i / 3f;
            canvas.drawText(fmtNumber(tick), d(4), y + d(3.5f), paint);
            paint.setColor(0xffe0e8e2);
        }
        for (Series s : series) {
            paint.setColor(s.color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(d(2));
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeCap(Paint.Cap.ROUND);
            Path path = new Path();
            boolean open = false;
            for (int i = 0; i < s.times.length; i++) {
                float v = s.values[i];
                if (!Float.isFinite(v)) { open = false; continue; }
                float x = left + (right - left) * s.times[i] / end;
                float y = bottom - (Math.max(min, Math.min(max, v)) - min) / span * (bottom - top);
                if (!open) { path.moveTo(x, y); open = true; } else path.lineTo(x, y);
            }
            canvas.drawPath(path, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        if (hasCursor) {
            float x = left + (right - left) * Math.max(0L, Math.min((long) end, cursorTime)) / end;
            paint.setStrokeWidth(d(1.2f));
            paint.setColor(0x99334f47);
            canvas.drawLine(x, top, x, bottom, paint);
            for (Series s : series) {
                int i = nearestIndex(s, cursorTime);
                if (i < 0 || i >= s.times.length) continue;
                float v = s.values[i];
                if (!Float.isFinite(v)) continue;
                float y = bottom - (Math.max(min, Math.min(max, v)) - min) / span * (bottom - top);
                float px = left + (right - left) * s.times[i] / end;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xffffffff);
                canvas.drawCircle(px, y, d(5.2f), paint);
                paint.setColor(s.color);
                canvas.drawCircle(px, y, d(3.1f), paint);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setTextSize(d(11f));
            float tx = d(9);
            paint.setColor(AppTheme.tone(0xff173f37,0xffe9f6f2));
            String time = "回看 " + fmtTime(cursorTime) + "  ";
            canvas.drawText(time, tx, d(18), paint);
            tx += paint.measureText(time);
            for (Series s : series) {
                int i = nearestIndex(s, cursorTime);
                if (i < 0 || i >= s.values.length || !Float.isFinite(s.values[i])) continue;
                String value = s.name + " " + fmtNumber(s.values[i]) + (unit.isEmpty() ? "" : " " + unit) + "  ";
                paint.setColor(s.color);
                canvas.drawText(value, tx, d(18), paint);
                tx += paint.measureText(value);
            }
        } else {
            paint.setTextSize(d(10.5f));
            float tx = d(9);
            for (Series s : series) {
                paint.setColor(s.color);
                String label = s.name + "  ";
                canvas.drawText(label, tx, d(18), paint);
                tx += paint.measureText(label);
            }
            paint.setColor(0xff81938b);
            String hint = "点按或拖动曲线查看该时刻";
            canvas.drawText(hint, Math.max(tx + d(4), right - paint.measureText(hint)), d(18), paint);
        }
        paint.setColor(0xff6b8178);
        paint.setTextSize(d(10f));
        canvas.drawText("00:00.0", left, h - d(6), paint);
        String endText = fmtTime((long) end);
        canvas.drawText(endText, right - paint.measureText(endText), h - d(6), paint);
    }

    private float d(float value) { return value * density; }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (series.isEmpty() || series.get(0).times.length == 0) return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP) {
            float left = d(46), right = getWidth() - d(13);
            float fraction = Math.max(0f, Math.min(1f, (event.getX() - left) / Math.max(1f, right - left)));
            long time = (long) (fraction * timeMax());
            cursorTime = nearest(series.get(0), time);
            hasCursor = true;
            if (action == MotionEvent.ACTION_MOVE) {
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            }
            invalidate();
            return true;
        }
        if (action == MotionEvent.ACTION_CANCEL) {
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
            return true;
        }
        return super.onTouchEvent(event);
    }
}
