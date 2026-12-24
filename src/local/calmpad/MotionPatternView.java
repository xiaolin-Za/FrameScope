package local.calmpad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.Choreographer;
import android.view.View;

/**
 * Original motion-clarity pattern for FrameScope: a hard-edged "photon comb"
 * travelling across a dark bench, with a fixed reference line. It is drawn
 * from scratch with Canvas rectangles and has no image/texture assets.
 */
final class MotionPatternView extends View {
    interface FrameListener {
        void onAnimationFrame(long frameTimeNanos);
    }

    static final float PERIOD_DP = 360f;
    private static final float[] BAR_WIDTH_DP = {44, 10, 5, 76, 14, 8, 42, 7, 12};
    private static final float[] GAP_DP = {18, 12, 10, 24, 16, 8, 22, 12, 20};
    private static final int[] BAR_COLOR = {
            0xfff6fff7, 0xffffc56b, 0xff70e1ef,
            0xfff6fff7, 0xffffc56b, 0xff70e1ef,
            0xfff6fff7, 0xffffc56b, 0xff70e1ef
    };
    private static final int BACKGROUND = 0xff061713;
    private static final int TRACK = 0xff0c2520;
    private static final int TRACK_LINE = 0xff27564c;
    private static final int HINT = 0xff76b3a5;
    private static final int REFERENCE = 0x88c5f8e7;

    private final float density;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint crisp = new Paint();
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final Choreographer choreographer;
    private boolean running;
    private long lastNanos;
    private float phasePx;
    private float speedDps = 360f;
    private FrameListener listener;

    private final Choreographer.FrameCallback tick = new Choreographer.FrameCallback() {
        @Override public void doFrame(long frameTimeNanos) {
            if (!running) return;
            if (lastNanos != 0L && frameTimeNanos > lastNanos) {
                float dt = (frameTimeNanos - lastNanos) / 1_000_000_000f;
                phasePx = (phasePx + dt * speedDps * density) % periodPx();
            }
            lastNanos = frameTimeNanos;
            FrameListener current = listener;
            if (current != null) current.onAnimationFrame(frameTimeNanos);
            invalidate();
            choreographer.postFrameCallback(this);
        }
    };

    MotionPatternView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        choreographer = Choreographer.getInstance();
        crisp.setAntiAlias(false);
        crisp.setStyle(Paint.Style.FILL);
        line.setStyle(Paint.Style.STROKE);
        text.setStyle(Paint.Style.FILL);
        setContentDescription("流萤光栅拖影观察画面：高对比矩形光条匀速横向移动，中央固定参照线静止");
    }

    private float periodPx() { return PERIOD_DP * density; }
    private float d(float value) { return value * density; }

    void setSpeedDps(float dps) {
        speedDps = dps > 0 ? dps : 360f;
        invalidate();
    }

    float speedDps() { return speedDps; }

    void setFrameListener(FrameListener value) { listener = value; }

    void resumeMotion() {
        running = true;
        lastNanos = 0L;
        choreographer.removeFrameCallback(tick);
        choreographer.postFrameCallback(tick);
    }

    void pauseMotion() {
        running = false;
        lastNanos = 0L;
        choreographer.removeFrameCallback(tick);
    }

    @Override protected void onDetachedFromWindow() {
        pauseMotion();
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        canvas.drawColor(BACKGROUND);
        float laneLeft = d(14), laneRight = w - d(14);
        float laneTop = Math.max(d(12), h * 0.06f);
        float laneBottom = h - Math.max(d(12), h * 0.06f);
        float radius = d(24);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(TRACK);
        canvas.drawRoundRect(laneLeft, laneTop, laneRight, laneBottom, radius, radius, fill);

        float plotTop = laneTop + d(38);
        float plotBottom = laneBottom - d(20);
        if (plotBottom <= plotTop + d(20)) return;

        text.setTextSize(d(10.5f));
        text.setColor(0xffa9dfd0);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("流萤光栅  /  PHOTON COMB", laneLeft + d(15), laneTop + d(23), text);
        text.setColor(HINT);
        text.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText("高对比移动条 · 观察重影和拖尾", laneRight - d(15), laneTop + d(23), text);

        clip.reset();
        clip.addRoundRect(laneLeft, laneTop, laneRight, laneBottom, radius, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        Paint track = fill;
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(d(1));
        track.setColor(TRACK_LINE);
        canvas.drawLine(laneLeft, plotTop - d(4), laneRight, plotTop - d(4), track);
        canvas.drawLine(laneLeft, plotBottom + d(5), laneRight, plotBottom + d(5), track);

        float period = periodPx();
        float start = laneLeft - period + (phasePx % period);
        for (float base = start; base < laneRight; base += period) {
            float cursor = base;
            for (int i = 0; i < BAR_WIDTH_DP.length; i++) {
                float by = BAR_WIDTH_DP[i] * density;
                float bx = cursor;
                if (bx + by >= laneLeft && bx <= laneRight) {
                    int family = i % 3;
                    float inset = family == 0 ? 0 : family == 1 ? d(15) : d(27);
                    crisp.setColor(BAR_COLOR[i]);
                    canvas.drawRect(bx, plotTop + inset, bx + by, plotBottom - inset, crisp);
                }
                cursor += by + GAP_DP[i] * density;
            }
        }
        canvas.restore();

        // The reference line and its diamond cap stay put while the comb moves.
        float refX = laneLeft + (laneRight - laneLeft) * 0.5f;
        line.setStrokeWidth(d(1.4f));
        line.setColor(REFERENCE);
        canvas.drawLine(refX, laneTop + d(29), refX, laneBottom - d(8), line);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0xffd9fff2);
        Path cap = new Path();
        cap.moveTo(refX, plotTop - d(8));
        cap.lineTo(refX + d(4.5f), plotTop - d(1));
        cap.lineTo(refX, plotTop + d(6));
        cap.lineTo(refX - d(4.5f), plotTop - d(1));
        cap.close();
        canvas.drawPath(cap, fill);
        text.setTextSize(d(9.5f));
        text.setColor(REFERENCE);
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("定点参照", refX + d(8), plotTop - d(1), text);
    }
}
