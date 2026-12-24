package local.calmpad;

import android.content.SharedPreferences;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Original FrameScope motion-clarity bench: an animated photon comb reveals
 * trailing/ghosting by eye while Choreographer timestamps measure delivered
 * callback cadence. Nothing is captured by a camera and no frames are uploaded.
 */
public final class MotionTestActivity extends RefreshActivity {
    private static final int BG = 0xff061612, CARD = 0xff0b231e, PANEL = 0xff173d35;
    private static final int WHITE = 0xfff4fff9, SOFT = 0xff9fc8bd, MUTED = 0xff6f9c90;
    private static final int MINT = 0xff8ef0d2, GOLD = 0xffffc56b, DARK = 0xff07251e;
    private static final float[] SPEEDS = {180f, 360f, 720f};
    private static final String[] SPEED_LABELS = {"慢 · 180 dp/s", "中 · 360 dp/s", "快 · 720 dp/s"};
    private static final String PREFS = "motion_lab";
    private static final long WARMUP_NS = 400_000_000L;
    private static final long SAMPLE_NS = 5_000_000_000L;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ArrayList<Long> frameTimes = new ArrayList<>();
    private SharedPreferences prefs;
    private MotionPatternView stage;
    private TextView systemPill, speedButton, refreshButton, testButton, stepLabel;
    private TextView resultTitle, resultDetail, footer;
    private int speedIndex = 1;
    private boolean measuring;
    private long anchorNanos, firstSampleNanos;
    private float density;
    private boolean resumed;

    private final Runnable uiTick = new Runnable() {
        @Override public void run() {
            if (!resumed) return;
            updateSystemReadout();
            ui.postDelayed(this, 500);
        }
    };

    private float dp(float value) { return value * density; }

    private TextView text(String value, float sp, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER_VERTICAL);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private GradientDrawable rounded(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private LinearLayout.LayoutParams params(int width, int height, float weight,
                                              int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, height, weight);
        lp.setMargins(Math.round(dp(left)), Math.round(dp(top)),
                Math.round(dp(right)), Math.round(dp(bottom)));
        return lp;
    }

    private void makeButton(TextView button, String label, int bg, int fg) {
        button.setText(label);
        button.setGravity(Gravity.CENTER);
        button.setTextSize(13.5f);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextColor(fg);
        button.setBackground(rounded(bg, 18));
        button.setPadding(Math.round(dp(15)), Math.round(dp(9)),
                Math.round(dp(15)), Math.round(dp(9)));
        button.setClickable(true);
        button.setFocusable(true);
        button.setMinHeight(Math.round(dp(40)));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        density = getResources().getDisplayMetrics().density;
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        speedIndex = Math.max(0, Math.min(SPEEDS.length - 1, prefs.getInt("speed", 1)));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setGravity(Gravity.TOP);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Math.round(dp(15)), 0, Math.round(dp(16)), 0);
        TextView back = text("‹ 返回", 14, MINT, true);
        back.setGravity(Gravity.CENTER);
        back.setPadding(Math.round(dp(8)), Math.round(dp(9)), Math.round(dp(12)), Math.round(dp(9)));
        back.setBackground(rounded(0xff143c34, 16));
        back.setContentDescription("返回上一页");
        back.setOnClickListener(v -> finish());
        header.addView(back, new LinearLayout.LayoutParams(-2, -2));

        LinearLayout heading = new LinearLayout(this);
        heading.setOrientation(LinearLayout.VERTICAL);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("流萤光栅", 21, WHITE, true);
        TextView sub = text("屏幕刷新率 · 原创拖影观察", 11.5f, SOFT, false);
        heading.addView(title, new LinearLayout.LayoutParams(-2, -2));
        heading.addView(sub, new LinearLayout.LayoutParams(-2, -2));
        header.addView(heading, new LinearLayout.LayoutParams(0, -1, 1f));

        systemPill = text("面板 — Hz", 11.5f, GOLD, true);
        systemPill.setGravity(Gravity.CENTER);
        systemPill.setBackground(rounded(0xff193c33, 15));
        systemPill.setPadding(Math.round(dp(11)), Math.round(dp(7)),
                Math.round(dp(11)), Math.round(dp(7)));
        systemPill.setContentDescription("系统当前显示的刷新率");
        header.addView(systemPill, new LinearLayout.LayoutParams(-2, -2));
        root.addView(header, new LinearLayout.LayoutParams(-1, Math.round(dp(58))));

        stage = new MotionPatternView(this);
        stage.setSpeedDps(SPEEDS[speedIndex]);
        stage.setFrameListener(this::onAnimationFrame);
        stage.setContentDescription("流萤光栅拖影观察画面：高对比光条以 "
                + Math.round(SPEEDS[speedIndex]) + " dp 每秒匀速横向移动，定点参照线保持静止");
        root.addView(stage, params(-1, 0, 1f, 10, 3, 10, 6));

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(rounded(CARD, 22));
        panel.setPadding(Math.round(dp(16)), Math.round(dp(12)),
                Math.round(dp(16)), Math.round(dp(12)));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        resultTitle = text("待测量", 20, WHITE, true);
        resultTitle.setContentDescription("刷新率实测结果");
        titleRow.addView(resultTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        testButton = text("开始测刷新", 13.5f, DARK, true);
        makeButton(testButton, "开始测刷新", MINT, DARK);
        testButton.setContentDescription("开始测量五秒的帧回调频率");
        testButton.setOnClickListener(v -> toggleMeasure());
        titleRow.addView(testButton, new LinearLayout.LayoutParams(-2, -2));
        panel.addView(titleRow, new LinearLayout.LayoutParams(-1, -2));

        resultDetail = text("点击测量会采样约 5 秒帧回调；光栅一直匀速移动，先找拖影再测刷新更直观。",
                12, SOFT, false);
        resultDetail.setLineSpacing(dp(2.5f), 1.1f);
        resultDetail.setPadding(0, Math.round(dp(6)), 0, Math.round(dp(4)));
        panel.addView(resultDetail, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        speedButton = text("", 12, GOLD, true);
        makeButton(speedButton, "", PANEL, GOLD);
        speedButton.setPadding(Math.round(dp(11)), Math.round(dp(7)),
                Math.round(dp(11)), Math.round(dp(7)));
        speedButton.setContentDescription("切换光栅移动速度");
        speedButton.setOnClickListener(v -> cycleSpeed());
        controls.addView(speedButton, new LinearLayout.LayoutParams(-2, -2));

        refreshButton = text("", 12, MINT, true);
        makeButton(refreshButton, "", PANEL, MINT);
        refreshButton.setPadding(Math.round(dp(11)), Math.round(dp(7)),
                Math.round(dp(11)), Math.round(dp(7)));
        refreshButton.setContentDescription("开启或关闭最高刷新率请求");
        refreshButton.setOnClickListener(v -> toggleMaxRefreshFromPage());
        controls.addView(refreshButton, params(-2, -2, 0, 8, 0, 0, 0));

        stepLabel = text("", 11, MUTED, false);
        stepLabel.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        controls.addView(stepLabel, new LinearLayout.LayoutParams(0, -2, 1f));
        panel.addView(controls, new LinearLayout.LayoutParams(-1, -2));
        root.addView(panel, params(-1, -2, 0, 10, 0, 10, 10));

        footer = text("目视法：看移动光条边缘的重影、拖尾和跳步，再对照实测帧率。"
                + "这是屏幕/帧回调的观察，不是相机测得的像素响应时间；结果不上传。",
                10.5f, MUTED, false);
        footer.setLineSpacing(dp(2), 1.1f);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(Math.round(dp(20)), 0, Math.round(dp(20)), Math.round(dp(2)));
        root.addView(footer, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
        updateButtons();
        updateSystemReadout();
    }

    private float currentDisplayHz() {
        try {
            Display d = getDisplay();
            return d == null ? -1f : d.getRefreshRate();
        } catch (Throwable ignored) {
            return -1f;
        }
    }

    private void updateSystemReadout() {
        if (systemPill == null) return;
        float hz = currentDisplayHz();
        systemPill.setText(hz > 0 ? String.format(Locale.US, "面板 %.0f Hz", hz) : "面板 — Hz");
        if (stepLabel != null) {
            if (hz > 0) {
                stepLabel.setText(String.format(Locale.US, "当前速度约 %.1f dp/帧 @ %.0f Hz",
                        SPEEDS[speedIndex] / hz, hz));
            } else {
                stepLabel.setText("当前速度：" + Math.round(SPEEDS[speedIndex]) + " dp/s");
            }
        }
    }

    private void cycleSpeed() {
        if (measuring) return;
        speedIndex = (speedIndex + 1) % SPEEDS.length;
        prefs.edit().putInt("speed", speedIndex).apply();
        stage.setSpeedDps(SPEEDS[speedIndex]);
        stage.setContentDescription("流萤光栅拖影观察画面：高对比光条以 "
                + Math.round(SPEEDS[speedIndex]) + " dp 每秒匀速横向移动，定点参照线保持静止");
        updateButtons();
        updateSystemReadout();
    }

    private void updateButtons() {
        boolean high = DisplayRefresh.isEnabled(this);
        speedButton.setText("速度：" + SPEED_LABELS[speedIndex]);
        refreshButton.setText("高刷请求：" + (high ? "开" : "关"));
        refreshButton.setBackground(rounded(high ? 0xff235547 : PANEL, 18));
        refreshButton.setTextColor(high ? 0xffb8ffe8 : MINT);
        speedButton.setEnabled(!measuring);
        refreshButton.setEnabled(!measuring);
        speedButton.setAlpha(measuring ? 0.45f : 1f);
        refreshButton.setAlpha(measuring ? 0.45f : 1f);
        testButton.setText(measuring ? "停止测量" : "开始测刷新");
        testButton.setContentDescription(measuring ? "停止本轮刷新率测量" : "开始测量五秒的帧回调频率");
        testButton.setBackground(rounded(measuring ? 0xffffc08b : MINT, 18));
    }

    private void toggleMaxRefreshFromPage() {
        if (measuring) return;
        boolean on = !DisplayRefresh.isEnabled(this);
        int hz = setMaxRefreshOption(on);
        updateButtons();
        if (on) {
            if (hz > 0) toast("已向系统请求 " + hz + " Hz 窗口偏好 · 实际由系统决定");
            else toast("已开启请求，但当前面板没有同分辨率的可用模式");
        } else {
            toast("已关闭最高刷新率请求，交还系统控制");
        }
        ui.removeCallbacks(uiTick);
        ui.postDelayed(uiTick, 350);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void toggleMeasure() {
        if (measuring) {
            cancelMeasurement("已取消本轮测量，光栅保持移动可继续目视观察。");
        } else {
            startMeasurement();
        }
    }

    private void startMeasurement() {
        measuring = true;
        frameTimes.clear();
        anchorNanos = 0L;
        firstSampleNanos = 0L;
        resultTitle.setText("正在测刷新…");
        resultDetail.setText("先稳定画面 0.4 秒，再采样 5 秒本应用收到的帧回调。请保持页面在前台。");
        updateButtons();
    }

    private void cancelMeasurement(String message) {
        measuring = false;
        frameTimes.clear();
        resultTitle.setText("测量已取消");
        resultDetail.setText(message);
        updateButtons();
    }

    private void onAnimationFrame(long frameTimeNanos) {
        if (!measuring || !resumed) return;
        if (anchorNanos == 0L) {
            anchorNanos = frameTimeNanos;
            return;
        }
        long fromAnchor = frameTimeNanos - anchorNanos;
        if (fromAnchor < WARMUP_NS) return;
        if (firstSampleNanos == 0L) firstSampleNanos = frameTimeNanos;
        frameTimes.add(frameTimeNanos);
        long sampled = frameTimeNanos - firstSampleNanos;
        if (sampled >= SAMPLE_NS) {
            finishMeasurement();
            return;
        }
        if (frameTimes.size() % 12 == 0) {
            resultDetail.setText(String.format(Locale.US,
                    "正在采样 %.1f / %.1f 秒 · 已收到 %d 个帧回调；请保持页面在前台。",
                    sampled / 1_000_000_000.0, SAMPLE_NS / 1_000_000_000.0, frameTimes.size()));
        }
    }

    private void finishMeasurement() {
        measuring = false;
        long[] stamps = new long[frameTimes.size()];
        for (int i = 0; i < stamps.length; i++) stamps[i] = frameTimes.get(i);
        FramePacing.Result r = FramePacing.analyze(stamps);
        updateButtons();
        updateSystemReadout();
        if (r == null) {
            resultTitle.setText("采样不足");
            resultDetail.setText("这段没有收到足够的帧回调，请保持帧迹在前台后再测一次。");
            return;
        }
        float reported = currentDisplayHz();
        resultTitle.setText(String.format(Locale.US, "实测 %.1f 帧/秒", r.framesPerSecond));
        String display = reported > 0 ? String.format(Locale.US, "系统模式约 %.0f Hz", reported) : "系统模式未读取";
        String gaps = "长间隔 " + r.longIntervals + " 次";
        resultDetail.setText(String.format(Locale.US,
                "%s · 采样 %d 帧 / %.2f 秒 · %s\n平均间隔 %.2f ms · 中位 %.2f ms · P95 %.2f ms · 最大 %.2f ms\n当前速度 %.0f dp/s，按实测帧率约 %.1f dp/帧；长间隔指≥1.5倍中位，可能是掉帧或动态降/升频。",
                display, r.frames, r.durationMs / 1000.0, gaps, r.averageMs, r.medianMs, r.p95Ms,
                r.maxMs, SPEEDS[speedIndex], SPEEDS[speedIndex] / r.framesPerSecond));
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        if (stage != null) {
            stage.resumeMotion();
            updateButtons();
            updateSystemReadout();
        }
        ui.removeCallbacks(uiTick);
        ui.postDelayed(uiTick, 500);
    }

    @Override protected void onPause() {
        resumed = false;
        ui.removeCallbacks(uiTick);
        if (measuring) cancelMeasurement("切到后台，本轮测量未保存；回到页面后可重新开始。");
        if (stage != null) stage.pauseMotion();
        super.onPause();
    }

    @Override protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        if (stage != null) stage.setFrameListener(null);
        super.onDestroy();
    }
}
