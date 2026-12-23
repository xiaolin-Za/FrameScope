package local.calmpad;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 帧迹「算力测试」页面（内部代号 Ignite）。
 *
 * This activity is deliberately self-contained. The only integration with the
 * existing app is the launch button in Lab and the Shizuku bridge passed in
 * through {@link #bridge}; no existing monitoring, cleaning or recording logic
 * is changed.
 */
public class GpuLabActivity extends Activity {
    public static volatile IBridge bridge;

    private static final String TAG = "IgniteLab";
    private static final String PREFS = "ignite";
    private static final String HISTORY = "history";

    private static final int BG = 0xfff3f0e7;
    private static final int INK = 0xff173f37;
    private static final int SOFT = 0xff526c63;
    private static final int MUTED = 0xff7c9187;
    private static final int LINE = 0xffe4e7dd;
    private static final int WHITE = 0xfffefdf8;
    private static final int DARK = 0xff093f38;
    private static final int MINT = 0xffd1eee1;
    private static final int ORANGE = 0xffff9a59;
    private static final int CORAL = 0xffe86f45;
    private static final int GOLD = 0xffefc16a;
    private static final int TEAL = 0xff0a7668;
    private static final int BLUE = 0xff4d84b5;

    private static final int[] DURATIONS = {30, 60, 180};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final AtomicBoolean cancel = new AtomicBoolean(false);
    private final ExecutorService engineExec = Executors.newSingleThreadExecutor();
    private final ExecutorService telemetryExec = Executors.newSingleThreadExecutor();
    private final ArrayList<GpuEngine.StressSample> liveStress = new ArrayList<>();
    private final ArrayList<Record> records = new ArrayList<>();

    private SharedPreferences prefs;
    private GpuEngine engine;
    private volatile boolean destroyed;
    private volatile boolean telemetryRunning;
    private volatile boolean telemetryBusy;
    private boolean ready;
    private boolean busy;
    private boolean stressRunning;
    private int runToken;
    private int stressDurationS = 60;
    private long stressDurationMs = 60000L;
    private long stressStartedAt;
    private GpuEngine.QuickResult currentQuick;
    private int livePassCount;

    private Telemetry latest = new Telemetry();
    private double runMaxGpu = -1;
    private double runMaxCpu = -1;
    private double runMaxLoad = -1;
    private double runMaxPower = Double.NaN;
    private int runMinBattery = 101;

    private IgniteDial dial;
    private TextView heroNumber;
    private TextView heroUnit;
    private TextView heroLabel;
    private TextView heroSub;
    private TextView mainButton;
    private TextView deviceName;
    private TextView deviceDetail;
    private TextView quickStatus;
    private final QuickRow[] quickRows = new QuickRow[3];
    private TextView stressStatus;
    private TextView stressStart;
    private TextView stressCurrent;
    private TextView stressAverage;
    private TextView stressPeak;
    private TextView stressMaxTemp;
    private TextView stressStatusLine;
    private ProgressBar stressProgress;
    private IgniteTrend stressChart;
    private final TextView[] durationChips = new TextView[DURATIONS.length];
    private TextView gpuTempVal;
    private TextView cpuTempVal;
    private TextView gpuLoadVal;
    private TextView battPowerVal;
    private TextView battDetailVal;
    private TextView telemetrySource;
    private LinearLayout historyList;
    private TextView clearHistory;

    private static final class QuickRow {
        LinearLayout box;
        TextView value;
        TextView unit;
        TextView note;
    }

    private static final class Telemetry {
        float gpuTemp = -1;
        float cpuTemp = -1;
        float gpuLoad = -1;
        float batteryTemp = -1;
        float batteryPct = -1;
        float batteryVoltage = -1;
        double batteryW = Double.NaN;
        boolean hasBridge;
    }

    private static final class Record {
        String type;
        long time;
        int durationS;
        boolean cancelled;
        double fp32 = -1;
        double half = -1;
        double bandwidth = -1;
        double peak = -1;
        double average = -1;
        double retention = -1;
        double maxGpuTemp = -1;
        double maxCpuTemp = -1;

        JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("type", type);
            o.put("time", time);
            o.put("durationS", durationS);
            o.put("cancelled", cancelled);
            o.put("fp32", fp32);
            o.put("half", half);
            o.put("bandwidth", bandwidth);
            o.put("peak", peak);
            o.put("average", average);
            o.put("retention", retention);
            o.put("maxGpuTemp", maxGpuTemp);
            o.put("maxCpuTemp", maxCpuTemp);
            return o;
        }

        static Record fromJson(JSONObject o) {
            Record r = new Record();
            r.type = o.optString("type", "quick");
            r.time = o.optLong("time", 0);
            r.durationS = o.optInt("durationS", 0);
            r.cancelled = o.optBoolean("cancelled", false);
            r.fp32 = o.optDouble("fp32", -1);
            r.half = o.optDouble("half", -1);
            r.bandwidth = o.optDouble("bandwidth", -1);
            r.peak = o.optDouble("peak", -1);
            r.average = o.optDouble("average", -1);
            r.retention = o.optDouble("retention", -1);
            r.maxGpuTemp = o.optDouble("maxGpuTemp", -1);
            r.maxCpuTemp = o.optDouble("maxCpuTemp", -1);
            return r;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        destroyed = false;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        loadHistory();
        buildUi();
        renderHistory();
        showIdleHero();
        applyTelemetry(latest);
        engine = new GpuEngine();
        engineExec.execute(() -> {
            try {
                engine.open();
                final GpuEngine.Info info = engine.info();
                ui.post(() -> {
                    if (destroyed) return;
                    ready = true;
                    deviceName.setText(info.renderer);
                    deviceDetail.setText(info.shortVersion + "  ·  compute shader");
                    updateControls();
                });
            } catch (final Throwable t) {
                Log.e(TAG, "GPU context initialization failed", t);
                ui.post(() -> {
                    if (destroyed) return;
                    fail("GPU 初始化失败", t);
                });
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        telemetryRunning = true;
        ui.removeCallbacks(telemetryTick);
        ui.post(telemetryTick);
    }

    @Override
    protected void onPause() {
        telemetryRunning = false;
        ui.removeCallbacks(telemetryTick);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        runToken++;
        cancel.set(true);
        telemetryRunning = false;
        ui.removeCallbacksAndMessages(null);
        engineExec.execute(() -> {
            if (engine != null) engine.close();
        });
        engineExec.shutdown();
        telemetryExec.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (busy) {
            new AlertDialog.Builder(this).setTitle("测试仍在进行")
                    .setMessage("返回会停止当前测试，确定返回帧迹吗？")
                    .setNegativeButton("继续测试", null)
                    .setPositiveButton("停止并返回", (d, w) -> {
                        cancel.set(true);
                        finish();
                    }).show();
        } else {
            super.onBackPressed();
        }
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private TextView text(String value, float sizeSp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        return view;
    }

    private LinearLayout rowBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        return box;
    }

    private LinearLayout colBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        return box;
    }

    private GradientDrawable rounded(int color, float radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private GradientDrawable roundedStroke(int color, int strokeColor, float radius) {
        GradientDrawable drawable = rounded(color, radius);
        drawable.setStroke(dp(1), strokeColor);
        return drawable;
    }

    private GradientDrawable oval(int color) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(color);
        return drawable;
    }

    private void add(LinearLayout parent, View child, int width, int height, float weight) {
        parent.addView(child, new LinearLayout.LayoutParams(width, height, weight));
    }

    private void addM(LinearLayout parent, View child, int width, int height, float weight,
                      int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, height, weight);
        lp.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        parent.addView(child, lp);
    }

    private void setPill(TextView view, String label, int bg, int fg) {
        view.setText(label);
        view.setTextColor(fg);
        view.setBackground(rounded(bg, 14));
    }

    private LinearLayout panel() {
        LinearLayout card = colBox();
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.TOP);
        card.setBackground(rounded(WHITE, 24));
        card.setElevation(dp(1.5f));
        card.setPadding(dp(20), dp(17), dp(20), dp(18));
        return card;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            int top = insets.getInsets(android.view.WindowInsets.Type.systemBars()
                    | android.view.WindowInsets.Type.displayCutout()).top;
            int bottom = insets.getInsets(android.view.WindowInsets.Type.systemBars()).bottom;
            view.setPadding(dp(22), top + dp(6), dp(22), bottom + dp(18));
            return insets;
        });
        LinearLayout page = colBox();
        page.setGravity(Gravity.TOP);
        scroll.addView(page, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        buildHeader(page);
        LinearLayout columns = rowBox();
        columns.setGravity(Gravity.TOP);
        addM(page, columns, LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 4, 0, 0);
        LinearLayout left = colBox();
        left.setGravity(Gravity.TOP);
        add(columns, left, 0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.66f);
        LinearLayout right = colBox();
        right.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        rlp.setMargins(dp(16), 0, 0, 0);
        columns.addView(right, rlp);
        left.addView(buildHero(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        addM(left, buildQuickCard(), LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 13, 0, 0);
        addM(left, buildStressCard(), LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, 0);
        right.addView(buildTelemetryCard(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        addM(right, buildHistoryCard(), LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 13, 0, 0);
        addM(right, buildAboutCard(), LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, 0);
        setContentView(scroll);
    }

    private void buildHeader(LinearLayout page) {
        LinearLayout header = rowBox();
        TextView back = text("‹  帧迹", 14, DARK, true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(roundedStroke(WHITE, 0xffdce5dc, 18));
        back.setPadding(dp(14), 0, dp(14), 0);
        back.setOnClickListener(v -> finish());
        add(header, back, dp(76), dp(38), 0);
        IgniteMark mark = new IgniteMark(this);
        addM(header, mark, dp(42), dp(42), 0, 10, 0, 0, 0);
        LinearLayout titleCol = colBox();
        titleCol.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titleRow = rowBox();
        add(titleRow, text("算力测试", 28, INK, true), -2, -2, 0);
        TextView badge = text("GPU 算力实验室", 11, 0xffa74425, true);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(rounded(0xffffe3d2, 10));
        badge.setPadding(dp(10), dp(4), dp(10), dp(4));
        addM(titleRow, badge, -2, -2, 0, 10, 2, 0, 0);
        add(titleCol, titleRow, -2, -2, 0);
        addM(titleCol, text("压出峰值，也看清持续输出。", 12, SOFT, false), -2, -2, 0, 1, 5, 0, 0);
        addM(header, titleCol, 0, -2, 1, 11, 0, 0, 0);
        LinearLayout deviceBox = colBox();
        deviceBox.setGravity(Gravity.CENTER_VERTICAL);
        deviceBox.setBackground(rounded(WHITE, 16));
        deviceBox.setPadding(dp(14), dp(7), dp(14), dp(7));
        deviceName = text("正在读取 GPU…", 14, INK, true);
        deviceDetail = text("OpenGL ES compute", 11, SOFT, false);
        add(deviceBox, deviceName, -2, -2, 0);
        addM(deviceBox, deviceDetail, -2, -2, 0, 0, 3, 0, 0);
        add(header, deviceBox, -2, -2, 0);
        addM(page, header, -1, -2, 0, 0, 0, 0, 0);
    }

    private View buildHero() {
        FrameLayout hero = new FrameLayout(this);
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xff042f2e, 0xff0b4c43, 0xff1a5c4d});
        background.setCornerRadius(dp(28));
        hero.setBackground(background);
        hero.setElevation(dp(2.5f));
        LinearLayout content = colBox();
        content.setGravity(Gravity.TOP);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        clp.setMargins(dp(24), dp(17), dp(166), dp(17));
        hero.addView(content, clp);
        TextView kicker = text("IGNITE  /  GPU COMPUTE LAB", 10, GOLD, true);
        kicker.setLetterSpacing(0.13f);
        add(content, kicker, -1, -2, 0);
        LinearLayout valueRow = rowBox();
        heroNumber = text("—", 65, 0xfff9fff8, true);
        heroNumber.setIncludeFontPadding(false);
        add(valueRow, heroNumber, -2, -2, 0);
        heroUnit = text("GFLOPS", 17, GOLD, true);
        addM(valueRow, heroUnit, -2, -2, 0, 8, 23, 0, 0);
        addM(content, valueRow, -1, -2, 0, 0, 2, 0, 0);
        heroLabel = text("FP32 单精度实测峰值", 14, MINT, true);
        addM(content, heroLabel, -1, -2, 0, 0, 3, 0, 0);
        heroSub = text("3 项测试 · 两种精度路径 · 可记录 · 可复测", 11, 0xffa9c9bd, false);
        addM(content, heroSub, -1, -2, 0, 0, 5, 0, 0);
        mainButton = text("正在载入 GPU…", 15, 0xff153b33, true);
        mainButton.setGravity(Gravity.CENTER);
        mainButton.setBackground(rounded(ORANGE, 15));
        mainButton.setPadding(dp(16), 0, dp(16), 0);
        mainButton.setOnClickListener(v -> {
            if (busy) cancelCurrent();
            else startQuick();
        });
        addM(content, mainButton, dp(232), dp(42), 0, 0, 10, 0, 0);
        dial = new IgniteDial(this);
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(dp(148), dp(148),
                Gravity.END | Gravity.CENTER_VERTICAL);
        dlp.rightMargin = dp(22);
        hero.addView(dial, dlp);
        return hero;
    }

    private LinearLayout buildQuickCard() {
        LinearLayout card = panel();
        LinearLayout head = rowBox();
        add(head, text("一轮体检", 21, INK, true), 0, -2, 1);
        quickStatus = text("待命", 11, SOFT, true);
        quickStatus.setGravity(Gravity.CENTER);
        quickStatus.setPadding(dp(12), dp(5), dp(12), dp(5));
        setPill(quickStatus, "待命", 0xffe6eee8, SOFT);
        add(head, quickStatus, -2, -2, 0);
        addM(card, head, -1, -2, 0, 0, 0, 0, 3);
        addM(card, text("FP32、半精度 mediump、共享内存拷贝，三项一次跑完。",
                12, SOFT, false), -1, -2, 0, 0, 0, 0, 7);
        quickRows[0] = quickRow("01", "FP32 单精度算力", "4 路 vec4 独立乘加 · 每轮 68.7 GFLOP",
                0xffdff2e8, TEAL, "GFLOPS", "等待测试");
        quickRows[1] = quickRow("02", "半精度 mediump", "同一内核负载 · 观察驱动半精度路径",
                0xffffeadf, CORAL, "GFLOPS", "等待测试");
        quickRows[2] = quickRow("03", "内存带宽", "64 MiB 双缓冲拷贝 · 读写合计 128 MiB / 轮",
                0xffe5edf8, BLUE, "GB/s", "等待测试");
        for (int i = 0; i < 3; i++) {
            if (i > 0) {
                View divider = new View(this);
                divider.setBackgroundColor(LINE);
                addM(card, divider, -1, dp(1), 0, 4, 0, 4, 0);
            }
            add(card, quickRows[i].box, -1, -2, 0);
        }
        addM(card, text("每项先热身，再三轮取中位数；结束前校验结果，成绩才算有效。",
                11, MUTED, false), -1, -2, 0, 0, 5, 0, 0);
        return card;
    }

    private QuickRow quickRow(String number, String title, String description,
                              int tint, int accent, String unit, String note) {
        QuickRow row = new QuickRow();
        LinearLayout line = rowBox();
        line.setPadding(dp(5), dp(9), dp(5), dp(9));
        row.box = line;
        TextView badge = text(number, 11, accent, true);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(rounded(tint, 11));
        add(line, badge, dp(33), dp(33), 0);
        LinearLayout middle = colBox();
        middle.setGravity(Gravity.CENTER_VERTICAL);
        addM(line, middle, 0, -2, 1, 11, 0, 8, 0);
        add(middle, text(title, 16, INK, true), -1, -2, 0);
        addM(middle, text(description, 11.5f, SOFT, false), -1, -2, 0, 0, 5, 0, 0);
        LinearLayout numbers = colBox();
        numbers.setGravity(Gravity.END);
        LinearLayout valueRow = rowBox();
        valueRow.setGravity(Gravity.CENTER_VERTICAL);
        row.value = text("—", 23, INK, true);
        row.unit = text(unit, 10.5f, SOFT, true);
        add(valueRow, row.value, -2, -2, 0);
        addM(valueRow, row.unit, -2, -2, 0, 4, 6, 0, 0);
        add(numbers, valueRow, -2, -2, 0);
        row.note = text(note, 11.5f, MUTED, false);
        row.note.setGravity(Gravity.END);
        addM(numbers, row.note, -2, -2, 0, 0, 4, 0, 0);
        add(line, numbers, -2, -2, 0);
        return row;
    }

    private LinearLayout buildStressCard() {
        LinearLayout card = panel();
        LinearLayout head = rowBox();
        add(head, text("稳定烤机", 21, INK, true), 0, -2, 1);
        stressStatus = text("未开始", 11, SOFT, true);
        stressStatus.setGravity(Gravity.CENTER);
        stressStatus.setPadding(dp(12), dp(5), dp(12), dp(5));
        setPill(stressStatus, "未开始", 0xffe6eee8, SOFT);
        add(head, stressStatus, -2, -2, 0);
        addM(card, head, -1, -2, 0, 0, 0, 0, 3);
        addM(card, text("同一颗 FP32 内核持续运转，看温度上来后还能留下多少算力。",
                12, SOFT, false), -1, -2, 0, 0, 0, 0, 7);
        LinearLayout controls = rowBox();
        add(controls, text("持续时长", 11.5f, MUTED, true), -2, -2, 0);
        for (int i = 0; i < DURATIONS.length; i++) {
            final int index = i;
            TextView chip = text(DURATIONS[i] + " 秒", 12, INK, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(4), 0, dp(4), 0);
            chip.setOnClickListener(v -> selectDuration(index));
            addM(controls, chip, dp(55), dp(32), 0, 6, 0, 0, 0);
            durationChips[i] = chip;
        }
        add(controls, new View(this), 0, 1, 1);
        stressStart = text("▶ 开始烤机", 13, WHITE, true);
        stressStart.setGravity(Gravity.CENTER);
        stressStart.setBackground(rounded(DARK, 14));
        stressStart.setPadding(dp(13), 0, dp(13), 0);
        stressStart.setOnClickListener(v -> {
            if (busy) cancelCurrent();
            else startStress();
        });
        addM(controls, stressStart, dp(126), dp(38), 0, 6, 0, 0, 0);
        addM(card, controls, -1, -2, 0, 0, 9, 0, 0);
        LinearLayout stats = rowBox();
        stats.setGravity(Gravity.TOP);
        stressCurrent = addStressStat(stats, "当前 GFLOPS", "—");
        stressAverage = addStressStat(stats, "平均 GFLOPS", "—");
        stressPeak = addStressStat(stats, "峰值 GFLOPS", "—");
        stressMaxTemp = addStressStat(stats, "最高 GPU", "—");
        addM(card, stats, -1, -2, 0, 0, 10, 0, 0);
        stressChart = new IgniteTrend(this);
        stressChart.clear(stressDurationMs);
        addM(card, stressChart, -1, dp(154), 0, 0, 9, 0, 0);
        stressProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        stressProgress.setMax(1000);
        stressProgress.setProgress(0);
        stressProgress.setProgressTintList(ColorStateList.valueOf(CORAL));
        stressProgress.setProgressBackgroundTintList(ColorStateList.valueOf(0xffe5e7de));
        addM(card, stressProgress, -1, dp(7), 0, 0, 5, 0, 0);
        stressStatusLine = text("等待点火。持续烤机会升温，建议保持通风并从 30 秒开始。", 11.5f, SOFT, false);
        addM(card, stressStatusLine, -1, -2, 0, 0, 4, 0, 0);
        updateDurationChips();
        return card;
    }

    private TextView addStressStat(LinearLayout parent, String label, String value) {
        LinearLayout col = colBox();
        col.setGravity(Gravity.CENTER_VERTICAL);
        addM(parent, col, 0, -2, 1, 0, 0, 7, 0);
        add(col, text(label, 11, MUTED, true), -1, -2, 0);
        TextView amount = text(value, 22, INK, true);
        addM(col, amount, -1, -2, 0, 0, 3, 0, 0);
        return amount;
    }

    private LinearLayout metricTile(String label, TextView show, int background) {
        LinearLayout tile = colBox();
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setBackground(rounded(background, 17));
        tile.setPadding(dp(13), dp(10), dp(13), dp(10));
        add(tile, text(label, 11, 0xffaccac0, true), -1, -2, 0);
        addM(tile, show, -1, -2, 0, 0, 4, 0, 0);
        return tile;
    }

    private LinearLayout buildTelemetryCard() {
        LinearLayout card = colBox();
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.TOP);
        card.setBackground(rounded(0xff123f39, 24));
        card.setElevation(dp(1.5f));
        card.setPadding(dp(20), dp(17), dp(20), dp(17));
        LinearLayout head = rowBox();
        add(head, text("实时遥测", 21, 0xfff7fff8, true), 0, -2, 1);
        telemetrySource = text("正在读取…", 11, 0xffa9c9bd, true);
        add(head, telemetrySource, -2, -2, 0);
        addM(card, head, -1, -2, 0, 0, 0, 0, 3);
        addM(card, text("这些数字来自设备传感器，不代表测试得分。", 12, 0xff9ebdb3, false),
                -1, -2, 0, 0, 0, 0, 9);
        gpuTempVal = text("—", 25, 0xfff7fff8, true);
        cpuTempVal = text("—", 25, 0xfff7fff8, true);
        gpuLoadVal = text("—", 25, 0xfff7fff8, true);
        battPowerVal = text("—", 25, 0xfff7fff8, true);
        LinearLayout row1 = rowBox();
        row1.setGravity(Gravity.TOP);
        add(row1, metricTile("GPU 温度", gpuTempVal, 0x1dffffff), 0, -2, 1);
        addM(row1, metricTile("CPU 温度", cpuTempVal, 0x1dffffff), 0, -2, 1, 8, 0, 0, 0);
        addM(card, row1, -1, -2, 0, 0, 0, 0, 0);
        LinearLayout row2 = rowBox();
        row2.setGravity(Gravity.TOP);
        add(row2, metricTile("GPU 负载", gpuLoadVal, 0x1dffffff), 0, -2, 1);
        addM(row2, metricTile("电池端功率", battPowerVal, 0x1dffffff), 0, -2, 1, 8, 0, 0, 0);
        addM(card, row2, -1, -2, 0, 0, 8, 0, 0);
        battDetailVal = text("电池信息等待中…", 11.5f, 0xffa9c9bd, false);
        addM(card, battDetailVal, -1, -2, 0, 0, 10, 0, 0);
        return card;
    }

    private LinearLayout buildHistoryCard() {
        LinearLayout card = panel();
        LinearLayout head = rowBox();
        add(head, text("测试档案", 21, INK, true), 0, -2, 1);
        clearHistory = text("清空", 11.5f, CORAL, true);
        clearHistory.setGravity(Gravity.CENTER);
        clearHistory.setPadding(dp(9), dp(5), dp(9), dp(5));
        clearHistory.setOnClickListener(v -> confirmClearHistory());
        add(head, clearHistory, -2, -2, 0);
        addM(card, head, -1, -2, 0, 0, 0, 0, 4);
        historyList = colBox();
        historyList.setGravity(Gravity.TOP);
        add(card, historyList, -1, -2, 0);
        return card;
    }

    private LinearLayout buildAboutCard() {
        LinearLayout card = colBox();
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.TOP);
        card.setBackground(rounded(0xfffff1e3, 24));
        card.setPadding(dp(20), dp(16), dp(20), dp(16));
        add(card, text("读分说明", 17, INK, true), -1, -2, 0);
        TextView how = text("HOW TO READ THE SCORE", 9.5f, 0xffa95132, true);
        how.setLetterSpacing(0.11f);
        addM(card, how, -1, -2, 0, 0, 4, 0, 7);
        TextView body = text(
                "• GFLOPS = 每秒十亿次浮点运算。内核使用 4 路 vec4 独立乘加，每路每轮计 2 FLOPs，三轮取中位数。\n"
                        + "• 半精度 mediump 是否真正走 FP16，由 GPU 驱动决定；这里比较同一内核的两条精度路径。\n"
                        + "• 内存带宽是 64 MiB 双缓冲拷贝的读写合计，单轮移动 128 MiB。\n"
                        + "• 成绩为离屏墙钟实测并用 glFinish 同步，不是硬件理论峰值；温度、供电和后台负载都会影响结果。关闭悬浮窗可减少干扰。",
                12, SOFT, false);
        body.setLineSpacing(dp(3), 1.18f);
        addM(card, body, -1, -2, 0, 0, 0, 0, 0);
        return card;
    }

    private void showIdleHero() {
        if (heroNumber == null) return;
        heroNumber.setText("待测");
        heroNumber.setTextSize(48);
        heroUnit.setText("GFLOPS");
        heroLabel.setText("FP32 单精度实测峰值");
        heroSub.setText("3 项测试 · 两种精度路径 · 可记录 · 可复测");
        dial.setAccent(ORANGE);
        dial.setState(0, "待命", "3 项基准");
    }

    private void updateControls() {
        if (mainButton == null) return;
        boolean quick = busy && !stressRunning;
        boolean stress = busy && stressRunning;
        if (!ready) {
            mainButton.setText("正在载入 GPU…");
            mainButton.setAlpha(0.6f);
            mainButton.setEnabled(false);
            stressStart.setText("正在载入…");
            stressStart.setAlpha(0.55f);
            stressStart.setEnabled(false);
        } else if (quick) {
            mainButton.setText("■  停止闪测");
            mainButton.setBackground(rounded(0xfff2b58e, 15));
            mainButton.setTextColor(0xff123c34);
            mainButton.setAlpha(1f);
            mainButton.setEnabled(true);
            stressStart.setText("闪测中");
            stressStart.setBackground(rounded(0xffa6c2b5, 14));
            stressStart.setTextColor(0xffedf6ef);
            stressStart.setAlpha(0.7f);
            stressStart.setEnabled(false);
        } else if (stress) {
            mainButton.setText("■  停止烤机");
            mainButton.setBackground(rounded(0xfff2b58e, 15));
            mainButton.setTextColor(0xff123c34);
            mainButton.setAlpha(1f);
            mainButton.setEnabled(true);
            stressStart.setText("■ 停止烤机");
            stressStart.setBackground(rounded(CORAL, 14));
            stressStart.setTextColor(0xfffffff5);
            stressStart.setAlpha(1f);
            stressStart.setEnabled(true);
        } else {
            mainButton.setText("▶  开始闪测");
            mainButton.setBackground(rounded(ORANGE, 15));
            mainButton.setTextColor(0xff153b33);
            mainButton.setAlpha(1f);
            mainButton.setEnabled(true);
            stressStart.setText("▶ 开始烤机");
            stressStart.setBackground(rounded(DARK, 14));
            stressStart.setTextColor(WHITE);
            stressStart.setAlpha(1f);
            stressStart.setEnabled(true);
        }
        for (TextView chip : durationChips) chip.setAlpha(busy ? 0.55f : 1f);
    }

    private void updateDurationChips() {
        for (int i = 0; i < DURATIONS.length; i++) {
            boolean selected = DURATIONS[i] == stressDurationS;
            durationChips[i].setTextColor(selected ? WHITE : INK);
            durationChips[i].setBackground(rounded(selected ? DARK : 0xffe9efe8, 12));
        }
    }

    private void selectDuration(int index) {
        if (busy || !ready) return;
        stressDurationS = DURATIONS[index];
        stressDurationMs = stressDurationS * 1000L;
        updateDurationChips();
        resetStressDisplay();
    }

    private void resetStressDisplay() {
        liveStress.clear();
        if (stressChart != null) stressChart.clear(stressDurationMs);
        if (stressCurrent != null) {
            stressCurrent.setText("—");
            stressAverage.setText("—");
            stressPeak.setText("—");
            stressMaxTemp.setText("—");
            stressProgress.setProgress(0);
            stressStatusLine.setText("已选 " + stressDurationS + " 秒。等待点火；持续烤机会升温，建议保持通风。");
            setPill(stressStatus, "未开始", 0xffe6eee8, SOFT);
        }
    }

    private void resetRunExtremes() {
        runMaxGpu = -1;
        runMaxCpu = -1;
        runMaxLoad = -1;
        runMaxPower = Double.NaN;
        runMinBattery = 101;
        if (latest != null) observeTelemetry(latest);
    }

    private void observeTelemetry(Telemetry t) {
        if (t.gpuTemp >= 0) runMaxGpu = Math.max(runMaxGpu, t.gpuTemp);
        if (t.cpuTemp >= 0) runMaxCpu = Math.max(runMaxCpu, t.cpuTemp);
        if (t.gpuLoad >= 0) runMaxLoad = Math.max(runMaxLoad, t.gpuLoad);
        if (Double.isFinite(t.batteryW)) {
            double abs = Math.abs(t.batteryW);
            runMaxPower = Double.isNaN(runMaxPower) ? abs : Math.max(runMaxPower, abs);
        }
        if (t.batteryPct >= 0) runMinBattery = Math.min(runMinBattery, Math.round(t.batteryPct));
    }

    private void startQuick() {
        if (busy || !ready) return;
        busy = true;
        stressRunning = false;
        cancel.set(false);
        final int token = ++runToken;
        resetRunExtremes();
        stressStartedAt = SystemClock.elapsedRealtime();
        setPill(quickStatus, "测量中", 0xffffe8d8, 0xffa64827);
        for (QuickRow row : quickRows) {
            row.value.setText("…");
            row.note.setText("测量中");
        }
        heroNumber.setText("…");
        heroNumber.setTextSize(65);
        heroUnit.setText("GFLOPS");
        heroLabel.setText("FP32 单精度 · 正在测量");
        heroSub.setText("先热身，再测三轮；结果会进行有限值校验。");
        dial.setAccent(ORANGE);
        dial.setState(3, "点火", "0 / 3");
        updateControls();
        engineExec.execute(() -> {
            try {
                GpuEngine.QuickResult result = engine.runQuick(new GpuEngine.Callback() {
                    @Override
                    public void onStage(int stage) {
                        ui.post(() -> onQuickStage(token, stage));
                    }

                    @Override
                    public void onLiveResult(int stage, double value) {
                        ui.post(() -> onQuickLive(token, stage, value));
                    }

                    @Override
                    public void onStressSample(long elapsedMs, double gflops) {
                    }
                }, cancel);
                ui.post(() -> onQuickDone(token, result));
            } catch (GpuEngine.CancelledException ce) {
                ui.post(() -> onQuickCancelled(token));
            } catch (Throwable t) {
                Log.e(TAG, "Quick benchmark failed", t);
                ui.post(() -> onEngineRunFailed(token, t));
            }
        });
    }

    private void onQuickStage(int token, int stage) {
        if (destroyed || token != runToken || !busy) return;
        heroUnit.setText("GFLOPS");
        if (stage == 0) {
            livePassCount = 0;
            dial.setState(9, "01/03", "FP32 单精度");
            heroLabel.setText("FP32 单精度 · 正在测量");
        } else if (stage == 1) {
            livePassCount = 0;
            dial.setState(42, "02/03", "半精度 mediump");
            heroLabel.setText("FP32 单精度实测峰值");
        } else {
            livePassCount = 0;
            dial.setState(76, "03/03", "内存带宽");
            heroLabel.setText("FP32 单精度实测峰值");
        }
    }

    private void onQuickLive(int token, int stage, double value) {
        if (destroyed || token != runToken || !busy) return;
        QuickRow row = quickRows[stage];
        livePassCount++;
        int base = stage == 0 ? 9 : stage == 1 ? 42 : 76;
        int progress = Math.min(98, base + livePassCount * 7);
        if (stage == 0) dial.setState(progress, "01/03", "FP32 单精度");
        else if (stage == 1) dial.setState(progress, "02/03", "半精度 mediump");
        else dial.setState(progress, "03/03", "内存带宽");
        String note = "第 " + Math.min(3, livePassCount) + " 轮 · 即时值";
        if (stage == 0) {
            row.value.setText(fmt0(value));
            row.note.setText(note);
            heroNumber.setText(fmt0(value));
        } else if (stage == 1) {
            row.value.setText(fmt0(value));
            row.note.setText(note);
        } else {
            row.value.setText(fmt1(value));
            row.note.setText(note);
        }
    }

    private void onQuickDone(int token, GpuEngine.QuickResult result) {
        if (destroyed || token != runToken) return;
        busy = false;
        stressRunning = false;
        currentQuick = result;
        quickRows[0].value.setText(fmt0(result.fp32.gflops));
        quickRows[0].note.setText("波动 " + fmt2(result.fp32.variabilityPct) + "% · 校验通过");
        quickRows[1].value.setText(fmt0(result.half.gflops));
        double ratio = result.fp32.gflops > 0 ? result.half.gflops / result.fp32.gflops * 100.0 : 0;
        quickRows[1].note.setText("为 FP32 的 " + fmt1(ratio) + "% · 波动 " + fmt2(result.half.variabilityPct) + "%");
        quickRows[2].value.setText(fmt1(result.bandwidth.gbPerSec));
        quickRows[2].note.setText("波动 " + fmt2(result.bandwidth.variabilityPct) + "% · 校验通过");
        heroNumber.setText(fmt0(result.fp32.gflops));
        heroNumber.setTextSize(65);
        heroUnit.setText("GFLOPS");
        heroLabel.setText("FP32 单精度实测峰值 · 已完成");
        heroSub.setText("半精度为 FP32 的 " + fmt1(ratio) + "% · 三轮中位数已校验");
        dial.setAccent(GOLD);
        dial.setState(100, "完成", "一轮体检");
        setPill(quickStatus, "已完成", 0xffd9f1e5, 0xff0a665b);
        Record rec = new Record();
        rec.type = "quick";
        rec.time = System.currentTimeMillis();
        rec.fp32 = result.fp32.gflops;
        rec.half = result.half.gflops;
        rec.bandwidth = result.bandwidth.gbPerSec;
        rec.maxGpuTemp = runMaxGpu;
        rec.maxCpuTemp = runMaxCpu;
        addRecord(rec);
        updateControls();
    }

    private void onQuickCancelled(int token) {
        if (destroyed || token != runToken) return;
        busy = false;
        stressRunning = false;
        cancel.set(false);
        setPill(quickStatus, "已停止", 0xfff4ead8, 0xff856226);
        for (QuickRow row : quickRows) {
            row.value.setText("—");
            row.note.setText("未完成");
        }
        showIdleHero();
        heroLabel.setText("闪测已停止 · 本次未计入档案");
        heroSub.setText("可以调整状态后重新开始。");
        updateControls();
    }

    private void onEngineRunFailed(int token, Throwable t) {
        if (destroyed || token != runToken) return;
        busy = false;
        stressRunning = false;
        cancel.set(false);
        fail("测试未完成", t);
    }

    private void startStress() {
        if (busy || !ready) return;
        busy = true;
        stressRunning = true;
        cancel.set(false);
        final int token = ++runToken;
        liveStress.clear();
        stressDurationMs = stressDurationS * 1000L;
        stressStartedAt = SystemClock.elapsedRealtime();
        resetRunExtremes();
        resetStressDisplay();
        setPill(stressStatus, "烤机中", 0xffffe2d2, 0xffa33f1c);
        stressStatusLine.setText("预热中，马上开始记录第一组样本…");
        heroNumber.setText("…");
        heroNumber.setTextSize(65);
        heroUnit.setText("GFLOPS");
        heroLabel.setText("稳定烤机 · 实时算力");
        heroSub.setText("FP32 持续负载 · " + stressDurationS + " 秒 · 随时可停");
        dial.setAccent(CORAL);
        dial.setState(0, "预热", "准备点火");
        stressCurrent.setText("…");
        stressAverage.setText("—");
        stressPeak.setText("—");
        stressMaxTemp.setText("—");
        stressChart.clear(stressDurationMs);
        stressProgress.setProgress(0);
        updateControls();
        ui.removeCallbacks(stressUpdater);
        ui.post(stressUpdater);
        engineExec.execute(() -> {
            try {
                GpuEngine.StressResult result = engine.runStress(stressDurationMs,
                        new GpuEngine.Callback() {
                            @Override
                            public void onStage(int stage) {
                            }

                            @Override
                            public void onLiveResult(int stage, double value) {
                            }

                            @Override
                            public void onStressSample(long elapsedMs, double gflops) {
                                ui.post(() -> onStressLive(token, elapsedMs, gflops));
                            }
                        }, cancel);
                ui.post(() -> onStressDone(token, result));
            } catch (Throwable t) {
                Log.e(TAG, "Stress benchmark failed", t);
                ui.post(() -> onEngineRunFailed(token, t));
            }
        });
    }

    private final Runnable stressUpdater = new Runnable() {
        @Override
        public void run() {
            if (destroyed || !busy || !stressRunning) return;
            long elapsed = SystemClock.elapsedRealtime() - stressStartedAt;
            float pct = stressDurationMs > 0 ? Math.min(100f, elapsed * 100f / stressDurationMs) : 0f;
            stressProgress.setProgress((int) Math.min(1000, pct * 10));
            dial.setState(pct, mmss(elapsed), "剩 " + mmss(Math.max(0, stressDurationMs - elapsed)));
            if (liveStress.isEmpty()) {
                stressStatusLine.setText("预热中，马上开始记录第一组样本…");
            } else if (busy) {
                stressStatusLine.setText("已记录 " + liveStress.size() + " 个采样点 · 当前 "
                        + fmt0(liveStress.get(liveStress.size() - 1).gflops) + " GFLOPS");
            }
            ui.postDelayed(this, 250);
        }
    };

    private void onStressLive(int token, long elapsedMs, double gflops) {
        if (destroyed || token != runToken || !busy || !stressRunning) return;
        liveStress.add(new GpuEngine.StressSample(elapsedMs, gflops));
        stressChart.setSamples(liveStress, stressDurationMs, elapsedMs);
        stressCurrent.setText(fmt0(gflops));
        heroNumber.setText(fmt0(gflops));
        heroLabel.setText("稳定烤机 · 实时算力");
        double sum = 0;
        double peak = 0;
        for (GpuEngine.StressSample sample : liveStress) {
            sum += sample.gflops;
            peak = Math.max(peak, sample.gflops);
        }
        stressAverage.setText(fmt0(sum / liveStress.size()));
        stressPeak.setText(fmt0(peak));
        stressMaxTemp.setText(temp(runMaxGpu));
        stressStatusLine.setText("已记录 " + liveStress.size() + " 个采样点 · 当前 "
                + fmt0(gflops) + " GFLOPS");
    }

    private void onStressDone(int token, GpuEngine.StressResult result) {
        if (destroyed || token != runToken) return;
        busy = false;
        stressRunning = false;
        cancel.set(false);
        ui.removeCallbacks(stressUpdater);
        liveStress.clear();
        liveStress.addAll(result.samples);
        stressChart.setSamples(liveStress, stressDurationMs, result.durationMs);
        stressProgress.setProgress(result.cancelled
                ? Math.min(1000, (int) (result.durationMs * 1000.0 / stressDurationMs))
                : 1000);
        if (result.samples.isEmpty()) {
            setPill(stressStatus, "已停止", 0xfff4ead8, 0xff856226);
            stressStatusLine.setText("没有采集到有效样本，本次不留下成绩。");
            dial.setAccent(ORANGE);
            dial.setState(0, "待命", "3 项基准");
            showIdleHero();
        } else {
            GpuEngine.StressSample last = result.samples.get(result.samples.size() - 1);
            stressCurrent.setText(fmt0(last.gflops));
            stressAverage.setText(fmt0(result.averageGflops));
            stressPeak.setText(fmt0(result.peakGflops));
            stressMaxTemp.setText(temp(runMaxGpu));
            heroNumber.setText(fmt0(result.averageGflops));
            heroNumber.setTextSize(65);
            heroUnit.setText("GFLOPS");
            heroLabel.setText(result.cancelled ? "烤机已中止 · 平均算力" : "烤机平均算力 · 已完成");
            heroSub.setText("峰值 " + fmt0(result.peakGflops) + " · 尾段保持 "
                    + fmt1(result.retentionPct) + "% · 最高 GPU " + temp(runMaxGpu));
            stressStatusLine.setText((result.cancelled ? "已中止" : "已完成")
                    + " · " + result.samples.size() + " 个采样点 · 尾段保持 "
                    + fmt1(result.retentionPct) + "% · 平均 " + fmt0(result.averageGflops) + " GFLOPS");
            setPill(stressStatus, result.cancelled ? "已中止" : "已完成",
                    result.cancelled ? 0xfff4ead8 : 0xffd9f1e5,
                    result.cancelled ? 0xff856226 : 0xff0a665b);
            dial.setAccent(result.cancelled ? ORANGE : GOLD);
            dial.setState(result.cancelled ? stressProgress.getProgress() / 10f : 100f,
                    result.cancelled ? "已停" : "完成", "稳定烤机");
            Record rec = new Record();
            rec.type = "stress";
            rec.time = System.currentTimeMillis();
            rec.durationS = (int) Math.round(result.durationMs / 1000.0);
            rec.cancelled = result.cancelled;
            rec.average = result.averageGflops;
            rec.peak = result.peakGflops;
            rec.retention = result.retentionPct;
            rec.maxGpuTemp = runMaxGpu;
            rec.maxCpuTemp = runMaxCpu;
            addRecord(rec);
        }
        updateControls();
    }

    private void cancelCurrent() {
        if (!busy) return;
        cancel.set(true);
        if (stressRunning) {
            stressStart.setText("停止中…");
            stressStart.setEnabled(false);
        } else {
            mainButton.setText("停止中…");
            mainButton.setEnabled(false);
        }
    }

    private void fail(String title, Throwable t) {
        if (destroyed) return;
        String message = t.getMessage();
        if (message == null || message.isEmpty()) message = t.toString();
        Log.e(TAG, title + ": " + message, t);
        ready = false;
        heroNumber.setText("暂停");
        heroNumber.setTextSize(48);
        heroUnit.setText("GFLOPS");
        heroLabel.setText(title);
        heroSub.setText("可返回帧迹后重新进入算力测试。");
        dial.setState(0, "暂停", "GPU 不可用");
        updateControls();
        new AlertDialog.Builder(this).setTitle(title).setMessage(message)
                .setPositiveButton("知道了", null).show();
    }

    private final Runnable telemetryTick = new Runnable() {
        @Override
        public void run() {
            if (destroyed || !telemetryRunning) return;
            if (!telemetryBusy) {
                telemetryBusy = true;
                telemetryExec.execute(() -> {
                    Telemetry sample = readTelemetry();
                    runOnUiThread(() -> {
                        telemetryBusy = false;
                        if (destroyed) return;
                        latest = sample;
                        if (busy) observeTelemetry(sample);
                        applyTelemetry(sample);
                    });
                });
            }
            ui.postDelayed(this, 1000);
        }
    };

    private Telemetry readTelemetry() {
        Telemetry out = new Telemetry();
        try {
            Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (battery != null) {
                out.batteryTemp = battery.getIntExtra("temperature", 0) / 10f;
                int scale = Math.max(1, battery.getIntExtra("scale", 100));
                out.batteryPct = battery.getIntExtra("level", 0) * 100f / scale;
                if (battery.hasExtra("voltage")) {
                    out.batteryVoltage = battery.getIntExtra("voltage", 0) / 1000f;
                }
                BatteryManager bm = getSystemService(BatteryManager.class);
                if (bm != null) {
                    int ua = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
                    if (ua != Integer.MIN_VALUE && out.batteryVoltage > 0) {
                        out.batteryW = ua * 1.0 * out.batteryVoltage * 1000.0 / 1e9;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        IBridge api = bridge;
        if (api != null) {
            try {
                String raw = api.call(15, "", 0);
                if (raw != null && !raw.contains("仅支持 ADB 模式")) {
                    boolean sawThermal = false;
                    float gpuTemp = -1;
                    float cpuTemp = -1;
                    float gpuLoad = -1;
                    for (String row : raw.split("\n")) {
                        String[] q = row.trim().split("\\s+");
                        try {
                            if (q[0].equals("thermal") && q.length >= 3) {
                                int type = Integer.parseInt(q[1]);
                                float value = Float.parseFloat(q[2]);
                                if (type == 1) {
                                    gpuTemp = Math.max(gpuTemp, value);
                                    sawThermal = true;
                                } else if (type == 0) {
                                    cpuTemp = Math.max(cpuTemp, value);
                                }
                            } else if (q[0].equals("gpu") && q.length >= 3) {
                                float busy = Float.parseFloat(q[1]);
                                float total = Float.parseFloat(q[2]);
                                if (total > 0) gpuLoad = Math.min(100f, busy * 100f / total);
                            }
                        } catch (Exception ignored) {
                        }
                    }
                    out.gpuTemp = gpuTemp;
                    out.cpuTemp = cpuTemp;
                    out.gpuLoad = gpuLoad;
                    out.hasBridge = sawThermal;
                }
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    private void applyTelemetry(Telemetry t) {
        if (gpuTempVal == null) return;
        gpuTempVal.setText(temp(t.gpuTemp));
        cpuTempVal.setText(temp(t.cpuTemp));
        gpuLoadVal.setText(t.gpuLoad >= 0 ? String.format(Locale.US, "%.0f%%", t.gpuLoad) : "—");
        if (Double.isFinite(t.batteryW)) {
            if (Math.abs(t.batteryW) < 0.005) battPowerVal.setText("<0.01 W");
            else battPowerVal.setText(String.format(Locale.US, "%+.2f W", t.batteryW));
        } else {
            battPowerVal.setText("—");
        }
        if (t.batteryPct >= 0) {
            battDetailVal.setText(String.format(Locale.US, "电池 %.0f%%  ·  %.2f V  ·  %.1f°C",
                    t.batteryPct, t.batteryVoltage, t.batteryTemp));
        } else {
            battDetailVal.setText("电池信息暂不可用");
        }
        telemetrySource.setText(t.hasBridge ? "Shizuku · 每秒刷新" : "仅电池 · Shizuku 未连接");
        telemetrySource.setTextColor(t.hasBridge ? 0xffa9e9d5 : 0xffffc09a);
    }

    private void loadHistory() {
        records.clear();
        String raw = prefs.getString(HISTORY, "[]");
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length() && i < 20; i++) {
                JSONObject object = array.optJSONObject(i);
                if (object != null) records.add(Record.fromJson(object));
            }
        } catch (Exception ignored) {
        }
    }

    private void saveHistory() {
        JSONArray array = new JSONArray();
        for (Record record : records) {
            try {
                array.put(record.toJson());
            } catch (Exception ignored) {
            }
        }
        prefs.edit().putString(HISTORY, array.toString()).apply();
    }

    private void addRecord(Record record) {
        records.add(0, record);
        while (records.size() > 20) records.remove(records.size() - 1);
        saveHistory();
        renderHistory();
    }

    private void renderHistory() {
        if (historyList == null) return;
        historyList.removeAllViews();
        if (records.isEmpty()) {
            TextView empty = text("还没有档案。完成一次闪测，结果会留在这里。", 12, MUTED, false);
            empty.setLineSpacing(dp(2), 1.15f);
            addM(historyList, empty, -1, -2, 0, 0, 3, 0, 2);
            clearHistory.setVisibility(View.GONE);
            return;
        }
        clearHistory.setVisibility(View.VISIBLE);
        int shown = Math.min(4, records.size());
        for (int i = 0; i < shown; i++) {
            Record r = records.get(i);
            if (i > 0) {
                View divider = new View(this);
                divider.setBackgroundColor(LINE);
                addM(historyList, divider, -1, dp(1), 0, 0, 8, 0, 8);
            }
            LinearLayout block = colBox();
            block.setGravity(Gravity.CENTER_VERTICAL);
            String when = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                    .format(new Date(r.time));
            TextView title;
            if ("stress".equals(r.type)) {
                title = text("烤机 " + r.durationS + " 秒  ·  " + when
                        + (r.cancelled ? "  ·  已中止" : ""), 13, INK, true);
                add(block, title, -1, -2, 0);
                TextView line1 = text("平均 " + fmt0(r.average) + "  ·  峰值 "
                        + fmt0(r.peak) + " GFLOPS", 12, SOFT, false);
                addM(block, line1, -1, -2, 0, 0, 5, 0, 0);
                TextView line2 = text("尾段保持 " + fmt1(r.retention) + "%  ·  最高 GPU "
                        + temp(r.maxGpuTemp), 11.5f, MUTED, false);
                addM(block, line2, -1, -2, 0, 0, 4, 0, 0);
            } else {
                title = text("闪测  ·  " + when, 13, INK, true);
                add(block, title, -1, -2, 0);
                TextView line1 = text("FP32 " + fmt0(r.fp32) + "  ·  mediump "
                        + fmt0(r.half) + " GFLOPS", 12, SOFT, false);
                addM(block, line1, -1, -2, 0, 0, 5, 0, 0);
                TextView line2 = text("拷贝带宽 " + fmt1(r.bandwidth) + " GB/s  ·  最高 GPU "
                        + temp(r.maxGpuTemp), 11.5f, MUTED, false);
                addM(block, line2, -1, -2, 0, 0, 4, 0, 0);
            }
            add(historyList, block, -1, -2, 0);
        }
    }

    private void confirmClearHistory() {
        if (records.isEmpty()) return;
        new AlertDialog.Builder(this).setTitle("清空测试档案？")
                .setMessage("只会清除算力测试的档案，不影响帧迹原有的监测记录。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清空", (d, w) -> {
                    records.clear();
                    prefs.edit().remove(HISTORY).apply();
                    renderHistory();
                }).show();
    }

    private static String fmt0(double value) {
        return Double.isFinite(value) ? String.format(Locale.US, "%,.0f", value) : "—";
    }

    private static String fmt1(double value) {
        return Double.isFinite(value) ? String.format(Locale.US, "%,.1f", value) : "—";
    }

    private static String fmt2(double value) {
        return Double.isFinite(value) ? String.format(Locale.US, "%.2f", value) : "—";
    }

    private static String temp(double value) {
        return value >= 0 && Double.isFinite(value)
                ? String.format(Locale.US, "%.1f°C", value) : "—";
    }

    private static String mmss(long ms) {
        long s = Math.max(0, ms / 1000L);
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }
}
