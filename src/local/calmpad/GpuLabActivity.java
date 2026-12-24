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
import android.hardware.display.DisplayManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.util.Log;
import android.view.Gravity;
import android.view.Display;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 帧迹「算力测试」页面（内部代号 Ignite）。
 *
 * This activity is deliberately self-contained. The only integration with the
 * existing app is the launch button in Lab and the Shizuku bridge passed in
 * through {@link #bridge}; no existing monitoring, cleaning or recording logic
 * is changed.
 */
public class GpuLabActivity extends RefreshActivity {
    public static volatile IBridge bridge;

    private static final String TAG = "IgniteLab";
    private static final String PREFS = "ignite";
    private static final String HISTORY = "history";
    private static final String BEST_SCORE = "quick_best_score";
    private static final String INTRO_TEXT =
            "GPU 专项｜所选 OpenGL ES 3.1 算力内核持续运行到设定时长，可选 FP32 / mediump、vec4 / vec3 / vec2 / 标量、MADD / MUL / ADD / MADD+ADD；每次提交用 glFinish 等待完成，按实际完成的 FLOPs 统计 GFLOPS。\n"
                    + "CPU 专项｜可选 FP32 / FP64、MADD / MUL / ADD / MADD+ADD 和 1 / 2 / 4 线程或全核；每个线程有 4 条独立累加链持续做浮点运算，按完成的运算量统计 CPU GFLOPS。\n"
                    + "CPU + GPU 双烤｜GPU 内核和 CPU 浮点内核按各自配置同步起停，两路 GFLOPS、尾段保持和最高温度分开显示与留档；时长可选 30 / 60 / 180 秒、自定义 5–3600 秒或永续手动停止。\n"
                    + "3D 渲染跑分｜潮汐环站独立保留，自选 OpenGL ES / Vulkan、分辨率、光线追踪质量与时长，按离屏帧率独立计分。\n"
                    + "口径｜烤机使用自定义内核与时长，不生成综合分；GFLOPS 为所选运算口径下的实测吞吐，不是硬件理论峰值，温度、供电和后台负载都会影响结果。";
    private static final String SCORE_TEXT =
            "帧迹算力分是帧迹内部的相对跑分，只比较本应用标准五项体检：\n\n"
                    + "分数 = 1000 ×（FP32 ÷ 1787.7 + mediump ÷ 1964.0 + 矩阵 ÷ 2101.3 + INT32 ÷ 797.6 + 带宽 ÷ 24.7）÷ 5\n\n"
                    + "五项等权，FP32、mediump、矩阵单位 GFLOPS，INT32 单位 GOPS，带宽单位 GB/s；结果四舍五入到整数。参考值来自 YLP-W00 的公开实测样本，恰好对应 1000 分。\n\n"
                    + "它不是安兔兔、3DMark 等第三方跑分，也不代表游戏帧率。分数受温度、供电、驱动和后台负载影响，请结合原始五项成绩和测试状态判断。\n\n"
                    + "结果卡同时显示最近一次完整闪测的「本次」分数和历史最高的「最高」分数，两者都保存在本机，重启应用后仍保留。清空测试档案会同时清空最高分。\n\n"
                    + "只有标准「一轮体检」会生成算力分。烤机使用自定义内核和时长，不生成这项分数。双烤时 CPU 与 GPU 同时加载，但页面 GFLOPS、平均值和峰值只统计 GPU 内核，并同时记录最高 GPU 与 CPU 温度。潮汐环站在独立的 3D 渲染入口计分。";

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
    private static final int MIN_STRESS_SECONDS = 5;
    private static final int MAX_STRESS_SECONDS = 3600;
    private static final double SCORE_FP32 = 1787.7;
    private static final double SCORE_HALF = 1964.0;
    private static final double SCORE_MATRIX = 2101.3;
    private static final double SCORE_INTEGER = 797.6;
    private static final double SCORE_BANDWIDTH = 24.7;
    private static final String[] OPS = {"MADD", "MUL", "ADD", "MIX"};
    private static final int[] WIDTHS = {4, 3, 2, 1};
    private static final String[] QUICK_CAPTIONS =
            {"FP32 单精度", "半精度 mediump", "FP32 矩阵向量", "INT32 整数", "内存带宽"};
    private static final String[] HW_TITLES = {
            "GPU 温度", "CPU 温度", "GPU 负载", "CPU 负载", "CPU 最高频", "可用内存",
            "电池净放电", "电池净充入", "电池电量", "电池温度", "电池电压", "电池电流",
            "屏幕刷新率", "GPU 频率（点按采样）"
    };
    private static final int HW_METRIC_COUNT = 14;
    private static final long DEFAULT_HW_MASK = 0xffL | (1L << 13);
    private static final int CURVE_COUNT = 8;
    private static final long DEFAULT_CURVE_MASK = (1L << 0) | (1L << 1);
    private static final String[] CURVE_TITLES = {
            "温度曲线", "电池净功率曲线", "CPU 频率曲线", "负载曲线",
            "可用内存曲线", "电池温度曲线", "电池电量曲线", "电池电流曲线"
    };
    private static final String[] CURVE_SERIES_A = {"GPU", "净放电", "核心0–7 各一条", "GPU", "可用", "电池", "电量", "电流"};
    private static final String[] CURVE_SERIES_B = {"CPU", "净充入", "", "CPU", "", "", "", ""};
    private static final String[] CURVE_UNITS = {"°C", "W", "MHz", "%", "GiB", "°C", "%", "mA"};
    private static final int[] CURVE_DECIMALS = {1, 1, 0, 0, 2, 1, 0, 0};
    private static final int[] CURVE_COLOR_A = {
            ORANGE, 0xffffa15c, 0xffb9bbff, 0xffffd166,
            0xff7fd1ff, 0xffffc67a, 0xff9fe8a8, 0xffe2b8ff
    };
    private static final int[] CURVE_COLOR_B = {
            0xff8debd0, 0xff75d9f0, 0xffffd166, 0xff8debd0, 0, 0, 0, 0
    };
    /** One distinct line per CPU core, in core-number order. */
    private static final int[] CORE_COLORS = {
            0xff70d6ff, 0xff8ef0d2, 0xffb7e56b, 0xffffd166,
            0xffff9f68, 0xffff8cab, 0xffd2a6ff, 0xff9cb8ff
    };
    private static final int[] CURVE_ORDER = {1, 0, 2, 3, 4, 5, 6, 7};
    private static final int[] HW_REFRESH_MS = {500, 1000, 2000, 5000};
    private static final String[] HW_REFRESH_LABELS =
            {"0.5 秒 · 高频", "1 秒 · 默认", "2 秒", "5 秒"};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final AtomicBoolean cancel = new AtomicBoolean(false);
    private final ExecutorService engineExec = Executors.newSingleThreadExecutor();
    private final ExecutorService telemetryExec = Executors.newSingleThreadExecutor();
    private final ExecutorService freqExec = Executors.newSingleThreadExecutor();
    private final ExecutorService perfExec = Executors.newSingleThreadExecutor();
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
    private static final String PERF_OPT_IN = "perf_request_opt_in";
    private static final String PERF_HELD = "perf_request_held";
    private boolean perfRequestOptIn;
    private boolean perfHeld;
    private boolean perfReleasing;
    private String perfError = "";
    private static final int MODE_GPU = 0, MODE_CPU = 1, MODE_DUAL = 2;
    private int stressMode = MODE_DUAL, runMode = MODE_GPU;
    private int runCpuThreads;
    private int runToken;
    private int stressDurationS = 60;
    private long stressDurationMs = 60000L;
    private long stressStartedAt;
    private GpuEngine.QuickResult currentQuick;
    private int livePassCount;
    private String kernelOp = "MADD";
    private int kernelWidth = 4;
    private boolean kernelHalf = false;
    private String cpuOp = "MADD";
    private boolean cpuDouble = false;
    private int cpuThreadRequested = 0;
    private final TextView[] opChips = new TextView[4];
    private final TextView[] widthChips = new TextView[4];
    private final TextView[] precisionChips = new TextView[2];
    private TextView kernelSummary;
    private final TextView[] cpuOpChips = new TextView[4];
    private final TextView[] cpuPrecisionChips = new TextView[2];
    private final TextView[] cpuThreadChips = new TextView[4];
    private TextView cpuKernelSummary;
    private LinearLayout gpuChooserBox, cpuChooserBox;
    private final ArrayList<GpuEngine.StressSample> liveCpuStress = new ArrayList<>();
    private GpuEngine.StressResult runGpuResult, runCpuResult;
    private boolean gpuResultReady, cpuResultReady;
    private final ExecutorService cpuExec = Executors.newSingleThreadExecutor();

    private Telemetry latest = new Telemetry();
    private double runMaxGpu = -1;
    private double runMaxCpu = -1;
    private double runMaxLoad = -1;
    private double runMaxDischarge = -1;
    private double runMaxCharge = -1;
    private int runMinBattery = 101;
    private long prevCpuTotal;
    private long prevCpuIdle;
    private long hwMask = DEFAULT_HW_MASK;
    private long curveMask = DEFAULT_CURVE_MASK;
    private int hwRefreshMs = 1000;
    private boolean gpuFreqSampling;
    private double gpuFreqLastMhz = Double.NaN;
    private double gpuFreqPeakMhz = Double.NaN;
    private int gpuFreqEvents;

    private IgniteDial dial;
    private TextView heroNumber;
    private TextView heroUnit;
    private TextView heroLabel;
    private TextView heroSub;
    private TextView mainButton;
    private TextView deviceName;
    private TextView deviceDetail;
    private TextView quickStatus;
    private final QuickRow[] quickRows = new QuickRow[5];
    private TextView stressStatus;
    private TextView quickScore;
    private TextView quickBest;
    private double quickLatestScore = -1;
    private long quickBestScore = -1;
    private TextView stressStart;
    private TextView stressModeNote;
    private TextView perfChip, perfStatus;
    private TextView stressMaxTempLabel;
    private TextView stressCurrent;
    private TextView stressAverage;
    private TextView stressPeak;
    private TextView stressMaxTemp;
    private LinearLayout stressGpuStats, stressCpuStats;
    private TextView stressCpuCurrent, stressCpuAverage, stressCpuPeak, stressCpuMaxTemp;
    private TextView stressStatusLine;
    private ProgressBar stressProgress;
    private IgniteTrend stressChart;
    private IgniteTrend stressCpuChart;
    private TextView gpuOnlyChip;
    private TextView cpuOnlyChip;
    private TextView dualBurnChip;
    private final TextView[] durationChips = new TextView[DURATIONS.length];
    private TextView customDurationChip;
    private TextView unlimitedDurationChip;
    private final TextView[] hwValues = new TextView[HW_METRIC_COUNT];
    private LinearLayout hwGrid;
    private LinearLayout curveContainer;
    private TextView curvesEmpty;
    private final LinearLayout[] curveBlocks = new LinearLayout[CURVE_COUNT];
    private final TextView[] curveTitles = new TextView[CURVE_COUNT];
    private final TextView[] curveLegendA = new TextView[CURVE_COUNT];
    private final TextView[] curveLegendB = new TextView[CURVE_COUNT];
    private final TextView[] coreLegends = new TextView[8];
    private final IgniteHistoryChart[] curveCharts = new IgniteHistoryChart[CURVE_COUNT];
    private TextView refreshButton;
    private TextView battDetailVal;
    private TextView powerHintVal;
    private TextView telemetrySource;
    private LinearLayout historyList;
    private TextView clearHistory;
    private boolean historyExpanded;
    private BenchmarkArchive.Data runArchive;
    private ScrollView mainScroll;

    private static final class QuickRow {
        LinearLayout box;
        TextView value;
        TextView unit;
        TextView note;
    }

    private static final class Telemetry {
        long atMs;
        float gpuTemp = -1;
        float cpuTemp = -1;
        float gpuLoad = -1;
        float cpuLoad = -1;
        float cpuMaxMhz = -1;
        float[] cpuFreqMhz = {-1, -1, -1, -1, -1, -1, -1, -1};
        int thermalStatus = -1;
        float memAvailGiB = -1;
        float memTotalGiB = -1;
        float refreshHz = -1;
        float batteryTemp = -1;
        float batteryPct = -1;
        float batteryVoltage = -1;
        int plugged;
        int batteryStatus = BatteryManager.BATTERY_STATUS_UNKNOWN;
        double currentMa = Double.NaN;
        double netW = Double.NaN;
        double dischargeW = Double.NaN;
        double chargeW = Double.NaN;
        boolean unitCalibrated;
        boolean hasBridge;
    }

    private static final class Record {
        String type;
        long time;
        int durationS;
        boolean cancelled;
        boolean unlimited;
        double fp32 = -1;
        double half = -1;
        double matrix = -1;
        double integer = -1;
        double bandwidth = -1;
        double score = -1;
        double peak = -1;
        double average = -1;
        double retention = -1;
        double maxGpuTemp = -1;
        double maxCpuTemp = -1;
        double maxDischarge = -1;
        double maxCharge = -1;
        boolean gpuBurn = true;
        boolean cpuBurn;
        int cpuThreads;
        double cpuAverage = -1;
        double cpuPeak = -1;
        double cpuRetention = -1;
        String cpuMode = "";
        String mode = "";
        String archiveId = "";

        JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("type", type);
            o.put("time", time);
            o.put("durationS", durationS);
            o.put("cancelled", cancelled);
            o.put("unlimited", unlimited);
            o.put("fp32", fp32);
            o.put("half", half);
            o.put("matrix", matrix);
            o.put("integer", integer);
            o.put("bandwidth", bandwidth);
            o.put("score", score);
            o.put("peak", peak);
            o.put("average", average);
            o.put("retention", retention);
            o.put("maxGpuTemp", maxGpuTemp);
            o.put("maxCpuTemp", maxCpuTemp);
            o.put("maxDischarge", maxDischarge);
            o.put("maxCharge", maxCharge);
            o.put("gpuBurn", gpuBurn);
            o.put("cpuBurn", cpuBurn);
            o.put("cpuThreads", cpuThreads);
            o.put("cpuAverage", cpuAverage);
            o.put("cpuPeak", cpuPeak);
            o.put("cpuRetention", cpuRetention);
            o.put("cpuMode", cpuMode == null ? "" : cpuMode);
            o.put("mode", mode == null ? "" : mode);
            o.put("archiveId", archiveId == null ? "" : archiveId);
            return o;
        }

        static Record fromJson(JSONObject o) {
            Record r = new Record();
            r.type = o.optString("type", "quick");
            r.time = o.optLong("time", 0);
            r.durationS = o.optInt("durationS", 0);
            r.cancelled = o.optBoolean("cancelled", false);
            r.unlimited = o.optBoolean("unlimited", false);
            r.fp32 = o.optDouble("fp32", -1);
            r.half = o.optDouble("half", -1);
            r.matrix = o.optDouble("matrix", -1);
            r.integer = o.optDouble("integer", -1);
            r.bandwidth = o.optDouble("bandwidth", -1);
            r.score = o.optDouble("score", -1);
            r.peak = o.optDouble("peak", -1);
            r.average = o.optDouble("average", -1);
            r.retention = o.optDouble("retention", -1);
            r.maxGpuTemp = o.optDouble("maxGpuTemp", -1);
            r.maxCpuTemp = o.optDouble("maxCpuTemp", -1);
            r.maxDischarge = o.optDouble("maxDischarge", -1);
            r.maxCharge = o.optDouble("maxCharge", -1);
            r.gpuBurn = o.optBoolean("gpuBurn", true);
            r.cpuBurn = o.optBoolean("cpuBurn", false);
            r.cpuThreads = o.optInt("cpuThreads", 0);
            r.cpuAverage = o.optDouble("cpuAverage", -1);
            r.cpuPeak = o.optDouble("cpuPeak", -1);
            r.cpuRetention = o.optDouble("cpuRetention", -1);
            r.cpuMode = o.optString("cpuMode", "");
            r.mode = o.optString("mode", "");
            r.archiveId = o.optString("archiveId", "");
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
        perfRequestOptIn = prefs.getBoolean(PERF_OPT_IN, false);
        perfHeld = prefs.getBoolean(PERF_HELD, false);
        quickBestScore = prefs.getLong(BEST_SCORE, -1);
        stressDurationS = prefs.getInt("stress_duration_s", 60);
        if (stressDurationS != 0
                && (stressDurationS < MIN_STRESS_SECONDS || stressDurationS > MAX_STRESS_SECONDS)) {
            stressDurationS = 60;
        }
        stressDurationMs = stressDurationS * 1000L;
        stressMode = prefs.getInt("stress_mode", MODE_DUAL);
        if (stressMode < MODE_GPU || stressMode > MODE_DUAL) stressMode = MODE_DUAL;
        cpuOp = prefs.getString("cpu_op", "MADD");
        boolean knownCpuOp = false;
        for (String candidate : CpuBurner.OPS) if (candidate.equals(cpuOp)) knownCpuOp = true;
        if (!knownCpuOp) cpuOp = "MADD";
        cpuDouble = prefs.getBoolean("cpu_fp64", false);
        cpuThreadRequested = prefs.getInt("cpu_threads", 0);
        if (cpuThreadRequested != 0 && cpuThreadRequested != 1
                && cpuThreadRequested != 2 && cpuThreadRequested != 4) cpuThreadRequested = 0;
        loadHardwarePrefs();
        loadHistory();
        buildUi();
        resetStressDisplay();
        renderHistory();
        showIdleHero();
        applyTelemetry(latest);
        updatePerformanceUi();
        if (perfHeld) releasePerformanceRequestAsync();
        engine = new GpuEngine();
        engineExec.execute(() -> {
            try {
                engine.open();
                final GpuEngine.Info info = engine.info();
                ui.post(() -> {
                    if (destroyed) return;
                    ready = true;
                    deviceName.setText(info.renderer);
                    deviceDetail.setText(Build.SOC_MODEL + "  ·  "
                            + Runtime.getRuntime().availableProcessors() + " 核  ·  "
                            + info.shortVersion);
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
        super.onResume();refreshTide();
        if (busy && perfRequestOptIn) requestPerformanceForRun();
        else if (perfHeld && !busy) releasePerformanceRequestAsync();
        telemetryRunning = true;
        ui.removeCallbacks(telemetryTick);
        ui.post(telemetryTick);
    }

    @Override
    protected void onPause() {
        releasePerformanceRequestAsync();
        telemetryRunning = false;
        ui.removeCallbacks(telemetryTick);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        releasePerformanceRequestBlocking();
        destroyed = true;
        runToken++;
        cancel.set(true);
        telemetryRunning = false;
        ui.removeCallbacksAndMessages(null);
        engineExec.execute(() -> {
            if (engine != null) engine.close();
        });
        engineExec.shutdown();
        cpuExec.shutdownNow();
        telemetryExec.shutdownNow();
        freqExec.shutdownNow();
        perfExec.shutdownNow();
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

    /** Phones use a single readable stack in portrait; tablets keep the two-column lab. */
    private boolean phoneLayout() {
        return getResources().getConfiguration().screenWidthDp < 700;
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
        mainScroll = scroll;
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
        if (phoneLayout()) {
            LinearLayout stack = colBox();
            stack.setGravity(Gravity.TOP);
            addM(page, stack, LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 4, 0, 0);
            stack.addView(buildHero(), new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            addM(stack, buildStressCard(), LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 12, 0, 0);
            addM(stack, buildTelemetryCard(), LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 12, 0, 0);
            addM(stack, buildRenderCard(), LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 12, 0, 0);
            addM(stack, buildHistoryCard(), LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 12, 0, 0);
            addM(stack, buildAboutCard(), LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, 0);
            setContentView(scroll);
            Motion.install(this);
            return;
        }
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
        addM(left, buildStressCard(), LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 13, 0, 0);
        addM(left, buildRenderCard(), LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, 0);
        right.addView(buildTelemetryCard(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        addM(right, buildHistoryCard(), LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 13, 0, 0);
        addM(right, buildAboutCard(), LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0, 0, 0, 0);
        setContentView(scroll);
        Motion.install(this);
    }

    private void buildHeader(LinearLayout page) {
        if (phoneLayout()) {
            LinearLayout phoneHeader = colBox();
            phoneHeader.setGravity(Gravity.TOP);
            LinearLayout topRow = rowBox();
            TextView back = text("‹  帧迹", 14, DARK, true);
            back.setGravity(Gravity.CENTER);
            back.setBackground(roundedStroke(WHITE, 0xffdce5dc, 18));
            back.setPadding(dp(12), 0, dp(12), 0);
            back.setOnClickListener(v -> finish());
            add(topRow, back, dp(72), dp(38), 0);
            addM(topRow, new IgniteMark(this), dp(38), dp(38), 0, 8, 0, 0, 0);
            LinearLayout titleCol = colBox();
            titleCol.setGravity(Gravity.CENTER_VERTICAL);
            add(titleCol, text("算力测试", 24, INK, true), -2, -2, 0);
            add(titleCol, text("CPU / GPU 算力实验室", 11, 0xffa74425, true), -2, -2, 0);
            addM(topRow, titleCol, 0, -2, 1, 9, 0, 0, 0);
            add(phoneHeader, topRow, -1, -2, 0);
            LinearLayout deviceBox = colBox();
            deviceBox.setBackground(rounded(WHITE, 14));
            deviceBox.setPadding(dp(12), dp(7), dp(12), dp(7));
            deviceName = text("正在读取 GPU…", 13, INK, true);
            deviceDetail = text("OpenGL ES compute", 11, SOFT, false);
            add(deviceBox, deviceName, -1, -2, 0);
            addM(deviceBox, deviceDetail, -1, -2, 0, 0, 2, 0, 0);
            addM(phoneHeader, deviceBox, -1, -2, 0, 0, 8, 0, 0);
            addM(page, phoneHeader, -1, -2, 0, 0, 0, 0, 0);
            return;
        }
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
        TextView badge = text("CPU / GPU 算力实验室", 11, 0xffa74425, true);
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
        boolean phone = phoneLayout();
        clp.setMargins(dp(phone ? 20 : 24), dp(17), dp(phone ? 20 : 166), dp(17));
        hero.addView(content, clp);
        TextView kicker = text("IGNITE  /  CPU + GPU STRESS LAB", 10, GOLD, true);
        kicker.setLetterSpacing(0.13f);
        add(content, kicker, -1, -2, 0);
        LinearLayout valueRow = rowBox();
        heroNumber = text("—", 65, 0xfff9fff8, true);
        heroNumber.setIncludeFontPadding(false);
        add(valueRow, heroNumber, -2, -2, 0);
        heroUnit = text("GFLOPS", 17, GOLD, true);
        addM(valueRow, heroUnit, -2, -2, 0, 8, 23, 0, 0);
        addM(content, valueRow, -1, -2, 0, 0, 2, 0, 0);
        heroLabel = text("稳定烤机 · 选择内核与时长", 14, MINT, true);
        addM(content, heroLabel, -1, -2, 0, 0, 3, 0, 0);
        heroSub = text("CPU 浮点专项 · GPU 算力专项 · CPU + GPU 双烤", 11, 0xffa9c9bd, false);
        addM(content, heroSub, -1, -2, 0, 0, 5, 0, 0);
        mainButton = text("正在载入 GPU…", 15, 0xff153b33, true);
        mainButton.setGravity(Gravity.CENTER);
        mainButton.setBackground(rounded(ORANGE, 15));
        mainButton.setPadding(dp(16), 0, dp(16), 0);
        mainButton.setOnClickListener(v -> {
            if (busy) cancelCurrent();
            else startStress();
        });
        addM(content, mainButton, dp(232), dp(42), 0, 0, 10, 0, 0);
        dial = new IgniteDial(this);
        if (!phone) {
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(dp(148), dp(148),
                    Gravity.END | Gravity.CENTER_VERTICAL);
            dlp.rightMargin = dp(22);
            hero.addView(dial, dlp);
        }
        return hero;
    }

    private LinearLayout buildQuickCard() {
        LinearLayout card = panel();
        LinearLayout head = rowBox();
        add(head, text("一轮体检", 21, INK, true), 0, -2, 1);
        TextView intro = text("内容介绍", 11.5f, CORAL, true);
        intro.setPadding(dp(9), dp(5), dp(9), dp(5));
        intro.setOnClickListener(v -> showIntro());
        addM(head, intro, -2, -2, 0, 0, 0, 6, 0);
        quickStatus = text("待命", 11, SOFT, true);
        quickStatus.setGravity(Gravity.CENTER);
        quickStatus.setPadding(dp(12), dp(5), dp(12), dp(5));
        setPill(quickStatus, "待命", 0xffe6eee8, SOFT);
        add(head, quickStatus, -2, -2, 0);
        addM(card, head, -1, -2, 0, 0, 0, 0, 3);
        addM(card, text("向量、半精度、矩阵、整数与内存带宽，五项一次跑完并生成算力分。",
                12, SOFT, false), -1, -2, 0, 0, 0, 0, 7);
        LinearLayout scoreBox = rowBox();
        scoreBox.setBackground(rounded(0xfffff1da, 18));
        scoreBox.setPadding(dp(14), dp(10), dp(16), dp(10));
        scoreBox.setOnClickListener(v -> showScoreInfo());
        LinearLayout scoreCopy = colBox();
        scoreCopy.setGravity(Gravity.CENTER_VERTICAL);
        add(scoreCopy, text("帧迹算力分", 14, INK, true), -1, -2, 0);
        addM(scoreCopy, text("5 项等权相对分 · YLP-W00 基准 1000 · 点按看口径",
                10.5f, SOFT, false), -1, -2, 0, 0, 3, 0, 0);
        add(scoreBox, scoreCopy, 0, -2, 1);
        LinearLayout scores = rowBox();
        scores.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout latest = colBox();
        latest.setGravity(Gravity.END);
        add(latest, text("本次", 10.5f, SOFT, true), -1, -2, 0);
        quickScore = text(quickLatestScore > 0 ? fmt0(quickLatestScore) + " 分" : "—",
                27, 0xff8a4d17, true);
        quickScore.setGravity(Gravity.END);
        add(latest, quickScore, -1, -2, 0);
        add(scores, latest, -2, -2, 0);
        LinearLayout best = colBox();
        best.setGravity(Gravity.END);
        add(best, text("最高", 10.5f, SOFT, true), -1, -2, 0);
        quickBest = text(quickBestScore > 0 ? fmt0(quickBestScore) + " 分" : "—",
                22, 0xff6f6b4f, true);
        quickBest.setGravity(Gravity.END);
        add(best, quickBest, -1, -2, 0);
        addM(scores, best, -2, -2, 0, 16, 0, 0, 0);
        addM(scoreBox, scores, -2, -2, 0, 12, 0, 0, 0);
        addM(card, scoreBox, -1, -2, 0, 0, 10, 0, 2);
        quickRows[0] = quickRow("01", "FP32 单精度算力", "4 路 vec4 独立乘加 · 每轮 68.7 GFLOP",
                0xffdff2e8, TEAL, "GFLOPS", "等待测试");
        quickRows[1] = quickRow("02", "半精度 mediump", "同一内核负载 · 观察驱动半精度路径",
                0xffffeadf, CORAL, "GFLOPS", "等待测试");
        quickRows[2] = quickRow("03", "FP32 矩阵向量", "mat4 × vec4 迭代 · 靠近图形矩阵运算",
                0xffe9e8f7, 0xff665fbf, "GFLOPS", "等待测试");
        quickRows[3] = quickRow("04", "INT32 整数吞吐", "uvec4 独立乘加 · 每轮 68.7 GOP",
                0xffffefc9, 0xff956b12, "GOPS", "等待测试");
        quickRows[4] = quickRow("05", "内存带宽", "64 MiB 双缓冲拷贝 · 读写合计 128 MiB / 轮",
                0xffe5edf8, BLUE, "GB/s", "等待测试");
        for (int i = 0; i < quickRows.length; i++) {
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

    private TextView tideStatus;
    private final TextView[][] choices=new TextView[4][];
    private TextView runTide;
    private void refreshTide(){
        if(tideStatus==null)return;
        SharedPreferences p=getSharedPreferences(TideActivity.PREF,0);
        int[] selected=new int[4];
        for(int k=0;k<4;k++){
            selected[k]=p.getInt("choice"+k,TideActivity.defaults[k]);
            for(int j=0;j<choices[k].length;j++){
                TextView item=choices[k][j];boolean on=j==selected[k];
                Motion.tint(item,on?0xff185a53:0xffecf1ef,on?0xffffffff:0xff38534f);
            }
        }
        int best=p.getInt(TideActivity.scoreKey(selected[1],selected[2],selected[0]==1),0);
        tideStatus.setText(selected[3]!=0?"持续压测  ·  不计分，按设定时长结束":best>0?"同规格最佳   "+best+" 分":"固定 360 帧    /    独立计分");
        runTide.setText(selected[3]==0?"开始 3D 跑分    ›":"开始 "+TideActivity.seconds[selected[3]]+" 秒压测    ›");
    }
    private void openTide(boolean run){
        if(busy){Toast.makeText(this,"请先结束当前算力测试",Toast.LENGTH_SHORT).show();return;}
        startActivity(new Intent(this,TideActivity.class).putExtra("run",run));
    }
    private LinearLayout buildRenderCard() {
        LinearLayout card=panel(),launch=colBox();
        launch.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff102830,0xff205358,0xff965445}));
        ((GradientDrawable)launch.getBackground()).setCornerRadius(dp(20));
        launch.setPadding(dp(18),dp(14),dp(18),dp(14));
        add(launch,text("3D 渲染跑分     /     TIDAL ARRAY",12,0xffadeddc,true),-1,-2,0);
        addM(launch,text("潮汐环站  ·  v5",24,0xffffffff,true),-1,-2,0,0,5,0,3);
        tideStatus=text("",13,0xffffe7ce,false);add(launch,tideStatus,-1,-2,0);
        addM(card,launch,-1,-2,0,0,0,0,7);
        String[][] labels={{"OpenGL ES 3.0","Vulkan Ray Query"},TideActivity.presets,{"关闭","反射","反射＋阴影","三重重载"},{"跑分","30 秒","60 秒","3 分钟","5 分钟"}};
        String[] caption={"接口","画质","光追","模式"};
        for(int k=0;k<4;k++){
            LinearLayout line=rowBox();line.setGravity(Gravity.CENTER_VERTICAL);add(line,text(caption[k],12,SOFT,true),dp(44),-2,0);
            choices[k]=new TextView[labels[k].length];
            for(int j=0;j<labels[k].length;j++){
                int row=k,col=j;TextView b=text(labels[k][j],12,0xff38534f,true);b.setBackground(rounded(0xffecf1ef,12));choices[k][j]=b;b.setGravity(Gravity.CENTER);
                b.setOnClickListener(v->{getSharedPreferences(TideActivity.PREF,0).edit().putInt("choice"+row,col).apply();refreshTide();});
                addM(line,b,0,dp(37),1,2,2,2,2);
            }
            add(card,line,-1,-2,0);
        }
        LinearLayout bottom=rowBox();
        TextView preview=text("预览场景",14,INK,true);preview.setGravity(Gravity.CENTER);preview.setBackground(rounded(0xffdcece5,15));preview.setOnClickListener(v->openTide(false));
        addM(bottom,preview,0,dp(44),1,0,7,6,0);runTide=text("开始 3D 跑分",15,0xff11342d,true);runTide.setGravity(Gravity.CENTER);runTide.setBackground(rounded(0xff94eac6,15));runTide.setOnClickListener(v->openTide(true));addM(bottom,runTide,0,dp(44),2,0,7,0,0);add(card,bottom,-1,-2,0);
        addM(card,text("光追档位控制二次光线。OpenGL 用着色器求交，Vulkan 需 Ray Query。两种接口分开计分。",11,SOFT,false),-1,-2,0,0,6,0,0);
        refreshTide();return card;
    }
    private void showIntro() {
        new AlertDialog.Builder(this).setTitle("测试内容介绍")
                .setMessage(INTRO_TEXT)
                .setPositiveButton("知道了", null).show();
    }

    private void showScoreInfo() {
        new AlertDialog.Builder(this).setTitle("帧迹算力分怎么算")
                .setMessage(SCORE_TEXT)
                .setPositiveButton("知道了", null).show();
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
        boolean phone = phoneLayout();
        LinearLayout head = rowBox();
        add(head, text("稳定烤机", 21, INK, true), 0, -2, 1);
        stressStatus = text("未开始", 11, SOFT, true);
        stressStatus.setGravity(Gravity.CENTER);
        stressStatus.setPadding(dp(12), dp(5), dp(12), dp(5));
        setPill(stressStatus, "未开始", 0xffe6eee8, SOFT);
        add(head, stressStatus, -2, -2, 0);
        addM(card, head, -1, -2, 0, 0, 0, 0, 3);
        addM(card, text("CPU 与 GPU 各有可调内核，也可以双烤；看温度上来后还能留下多少算力。",
                12, SOFT, false), -1, -2, 0, 0, 0, 0, 7);
        LinearLayout modeRow = rowBox();
        if (!phone) add(modeRow, text("负载模式", 11.5f, MUTED, true), -2, -2, 0);
        gpuOnlyChip = kernelChip("GPU 专项", 90);
        gpuOnlyChip.setBackground(rounded(0xffe9efe8, 11));
        gpuOnlyChip.setOnClickListener(v -> selectStressMode(MODE_GPU));
        addM(modeRow, gpuOnlyChip, dp(phone ? 78 : 92), dp(32), 0, phone ? 3 : 5, 0, 0, 0);
        cpuOnlyChip = kernelChip("CPU 专项", 90);
        cpuOnlyChip.setBackground(rounded(0xffe9efe8, 11));
        cpuOnlyChip.setOnClickListener(v -> selectStressMode(MODE_CPU));
        addM(modeRow, cpuOnlyChip, dp(phone ? 78 : 92), dp(32), 0, phone ? 3 : 5, 0, 0, 0);
        dualBurnChip = kernelChip("CPU + GPU 双烤", 126);
        dualBurnChip.setBackground(rounded(0xffe9efe8, 11));
        dualBurnChip.setOnClickListener(v -> selectStressMode(MODE_DUAL));
        addM(modeRow, dualBurnChip, dp(phone ? 110 : 132), dp(32), 0, phone ? 3 : 5, 0, 0, 0);
        addM(card, modeRow, -1, -2, 0, 0, 2, 0, 0);
        stressModeNote = text("", 11.5f, SOFT, false);
        addM(card, stressModeNote, -1, -2, 0, 0, 5, 0, 0);
        LinearLayout perfBox = colBox();
        perfBox.setBackground(rounded(0xfff4f6ef, 14));
        perfBox.setPadding(dp(10), dp(7), dp(10), dp(7));
        perfChip = text("", 12, INK, true);
        perfChip.setGravity(Gravity.CENTER);
        perfChip.setPadding(dp(10), dp(6), dp(10), dp(6));
        perfChip.setBackground(rounded(0xffe9efe8, 11));
        perfChip.setOnClickListener(v -> togglePerformanceRequest());
        addM(perfBox, perfChip, -2, -2, 0, 0, 0, 4, 0);
        perfStatus = text("", 11, SOFT, false);
        perfStatus.setLineSpacing(0, 1.12f);
        addM(perfBox, perfStatus, -1, -2, 0, 0, 4, 0, 0);
        addM(card, perfBox, -1, -2, 0, 0, 7, 0, 0);
        addKernelChooser(card);
        addCpuKernelChooser(card);
        LinearLayout controls = phone ? colBox() : rowBox();
        LinearLayout durations = phone ? rowBox() : controls;
        add(durations, text(phone ? "时长" : "持续时长", 11.5f, MUTED, true), -2, -2, 0);
        for (int i = 0; i < DURATIONS.length; i++) {
            final int index = i;
            TextView chip = text(DURATIONS[i] + " 秒", 12, INK, true);
            chip.setBackground(rounded(0xffe9efe8, 12));
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(4), 0, dp(4), 0);
            chip.setOnClickListener(v -> selectDuration(index));
            addM(durations, chip, dp(phone ? (DURATIONS[i] == 180 ? 54 : 42) : 55), dp(32), 0, phone ? 4 : 6, 0, 0, 0);
            durationChips[i] = chip;
        }
        customDurationChip = text("自定义", 12, INK, true);
        customDurationChip.setBackground(rounded(0xffe9efe8, 12));
        customDurationChip.setGravity(Gravity.CENTER);
        customDurationChip.setPadding(dp(4), 0, dp(4), 0);
        customDurationChip.setOnClickListener(v -> showCustomDurationDialog());
        addM(durations, customDurationChip, dp(phone ? 48 : 68), dp(32), 0, phone ? 4 : 6, 0, 0, 0);
        unlimitedDurationChip = text("永续", 12, INK, true);
        unlimitedDurationChip.setBackground(rounded(0xffe9efe8, 12));
        unlimitedDurationChip.setGravity(Gravity.CENTER);
        unlimitedDurationChip.setPadding(dp(4), 0, dp(4), 0);
        unlimitedDurationChip.setOnClickListener(v -> {
            if (busy || !ready) return;
            setStressDuration(0);
        });
        addM(durations, unlimitedDurationChip, dp(phone ? 40 : 55), dp(32), 0, phone ? 4 : 6, 0, 0, 0);
        if (phone) addM(controls, durations, -1, -2, 0, 0, 0, 0, 0);
        else add(controls, new View(this), 0, 1, 1);
        stressStart = text("▶ 开始烤机", 13, WHITE, true);
        stressStart.setGravity(Gravity.CENTER);
        stressStart.setBackground(rounded(DARK, 14));
        stressStart.setPadding(dp(13), 0, dp(13), 0);
        stressStart.setOnClickListener(v -> {
            if (busy) cancelCurrent();
            else startStress();
        });
        addM(controls, stressStart, phone ? LinearLayout.LayoutParams.MATCH_PARENT : dp(158), dp(38), phone ? 0 : 0, phone ? 0 : 6, phone ? 7 : 0, 0, 0);
        addM(card, controls, -1, -2, 0, 0, 9, 0, 0);
        stressGpuStats = rowBox();
        stressGpuStats.setGravity(Gravity.TOP);
        stressCurrent = addStressStat(stressGpuStats, "当前 GPU GFLOPS", "—");
        stressAverage = addStressStat(stressGpuStats, "平均 GPU GFLOPS", "—");
        stressPeak = addStressStat(stressGpuStats, "峰值 GPU GFLOPS", "—");
        stressMaxTemp = addStressStat(stressGpuStats, "最高 GPU", "—");
        stressMaxTempLabel = (TextView) ((LinearLayout) stressMaxTemp.getParent()).getChildAt(0);
        addM(card, stressGpuStats, -1, -2, 0, 0, 10, 0, 0);
        stressChart = new IgniteTrend(this);
        stressChart.clear(stressDurationMs);
        addM(card, stressChart, -1, dp(146), 0, 0, 7, 0, 0);
        stressCpuStats = rowBox();
        stressCpuStats.setGravity(Gravity.TOP);
        stressCpuCurrent = addStressStat(stressCpuStats, "当前 CPU GFLOPS", "—");
        stressCpuAverage = addStressStat(stressCpuStats, "平均 CPU GFLOPS", "—");
        stressCpuPeak = addStressStat(stressCpuStats, "峰值 CPU GFLOPS", "—");
        stressCpuMaxTemp = addStressStat(stressCpuStats, "最高 CPU", "—");
        addM(card, stressCpuStats, -1, -2, 0, 0, 10, 0, 0);
        stressCpuChart = new IgniteTrend(this);
        stressCpuChart.clear(stressDurationMs);
        stressCpuChart.setColors(0x5500a88f, 0x0800a88f, 0xff008b78, 0x33008b78, 0xfff0fffa, 0xff008b78);
        addM(card, stressCpuChart, -1, dp(146), 0, 0, 7, 0, 0);
        stressProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        stressProgress.setMax(1000);
        stressProgress.setProgress(0);
        stressProgress.setProgressTintList(ColorStateList.valueOf(CORAL));
        stressProgress.setProgressBackgroundTintList(ColorStateList.valueOf(0xffe5e7de));
        addM(card, stressProgress, -1, dp(7), 0, 0, 5, 0, 0);
        stressStatusLine = text("等待点火。持续烤机会升温，建议保持通风并从 30 秒开始。", 11.5f, SOFT, false);
        addM(card, stressStatusLine, -1, -2, 0, 0, 4, 0, 0);
        updateDurationChips();
        updateStressModeChips();
        updateCpuKernelChips();
        return card;
    }

    private TextView kernelChip(String label, int widthDp) {
        TextView chip = text(label, 11.5f, INK, true);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(2), 0, dp(2), 0);
        return chip;
    }

    private void addKernelChooser(LinearLayout card) {
        LinearLayout box = colBox();
        gpuChooserBox = box;
        box.setGravity(Gravity.TOP);
        box.setBackground(rounded(0xfff4f6ef, 16));
        box.setPadding(dp(11), dp(8), dp(11), dp(9));
        add(box, text("GPU 内核  ·  算力专项", 12, INK, true), -1, -2, 0);
        LinearLayout first = rowBox();
        add(first, text("精度", 11.5f, MUTED, true), -2, -2, 0);
        precisionChips[0] = kernelChip("FP32", 50);
        precisionChips[1] = kernelChip("mediump", 78);
        for (TextView chip : precisionChips) chip.setBackground(rounded(0xffe8efe9, 10));
        for (int i = 0; i < precisionChips.length; i++) {
            final int index = i;
            precisionChips[i].setOnClickListener(v -> selectPrecision(index));
            addM(first, precisionChips[i], dp(i == 0 ? 50 : 78), dp(30), 0, 5, 0, 0, 0);
        }
        if (phoneLayout()) {
            addM(box, first, -1, -2, 0, 0, 4, 0, 0);
            first = rowBox();
        }
        addM(first, text("宽度", 11.5f, MUTED, true), -2, -2, 0, 9, 0, 0, 0);
        String[] widthLabels = {"vec4", "vec3", "vec2", "标量"};
        for (int i = 0; i < widthChips.length; i++) {
            final int index = i;
            widthChips[i] = kernelChip(widthLabels[i], 43);
            widthChips[i].setBackground(rounded(0xffe8efe9, 10));
            widthChips[i].setOnClickListener(v -> selectWidth(index));
            addM(first, widthChips[i], dp(43), dp(30), 0, 4, 0, 0, 0);
        }
        addM(box, first, -1, -2, 0, 0, phoneLayout() ? 5 : 0, 0, 0);
        LinearLayout second = rowBox();
        addM(second, text("运算", 11.5f, MUTED, true), -2, -2, 0, 0, 6, 0, 0);
        String[] opLabels = {"MADD", "MUL", "ADD", "MADD+ADD"};
        int[] weights = phoneLayout() ? new int[]{46, 38, 38, 78} : new int[]{61, 52, 52, 96};
        for (int i = 0; i < opChips.length; i++) {
            final int index = i;
            opChips[i] = kernelChip(opLabels[i], weights[i]);
            opChips[i].setBackground(rounded(0xffe8efe9, 10));
            opChips[i].setOnClickListener(v -> selectOp(index));
            addM(second, opChips[i], dp(weights[i]), dp(30), 0, 5, 0, 0, 0);
        }
        addM(box, second, -1, -2, 0, 0, phoneLayout() ? 5 : 0, 0, 0);
        kernelSummary = text("", 11, SOFT, false);
        addM(box, kernelSummary, -1, -2, 0, 0, 7, 0, 0);
        addM(card, box, -1, -2, 0, 0, 2, 0, 0);
        updateKernelChips();
    }

    private void addCpuKernelChooser(LinearLayout card) {
        LinearLayout box = colBox();
        cpuChooserBox = box;
        box.setGravity(Gravity.TOP);
        box.setBackground(rounded(0xfff4f6ef, 16));
        box.setPadding(dp(11), dp(8), dp(11), dp(9));
        add(box, text("CPU 内核  ·  浮点专项", 12, INK, true), -1, -2, 0);
        LinearLayout first = rowBox();
        addM(first, text("浮点", 11.5f, MUTED, true), -2, -2, 0, 0, 5, 0, 0);
        String[] precisions = {"FP32", "FP64"};
        for (int i = 0; i < cpuPrecisionChips.length; i++) {
            final int index = i;
            cpuPrecisionChips[i] = kernelChip(precisions[i], 58);
            cpuPrecisionChips[i].setBackground(rounded(0xffe8efe9, 10));
            cpuPrecisionChips[i].setOnClickListener(v -> selectCpuPrecision(index));
            addM(first, cpuPrecisionChips[i], dp(58), dp(30), 0, 5, 0, 0, 0);
        }
        if (phoneLayout()) {
            addM(box, first, -1, -2, 0, 0, 5, 0, 0);
            first = rowBox();
        }
        addM(first, text("线程", 11.5f, MUTED, true), -2, -2, 0, 10, 5, 0, 0);
        String[] threadLabels = {"1 线程", "2 线程", "4 线程", "全核"};
        int[] threadWidths = phoneLayout() ? new int[]{46, 46, 46, 42} : new int[]{58, 58, 58, 52};
        for (int i = 0; i < cpuThreadChips.length; i++) {
            final int index = i;
            cpuThreadChips[i] = kernelChip(threadLabels[i], threadWidths[i]);
            cpuThreadChips[i].setBackground(rounded(0xffe8efe9, 10));
            cpuThreadChips[i].setOnClickListener(v -> selectCpuThread(index));
            addM(first, cpuThreadChips[i], dp(threadWidths[i]), dp(30), 0, 5, 0, 0, 0);
        }
        addM(box, first, -1, -2, 0, 0, phoneLayout() ? 5 : 0, 0, 0);
        LinearLayout second = rowBox();
        addM(second, text("运算", 11.5f, MUTED, true), -2, -2, 0, 0, 5, 0, 0);
        String[] opLabels = {"MADD", "MUL", "ADD", "MADD+ADD"};
        int[] weights = phoneLayout() ? new int[]{46, 38, 38, 78} : new int[]{68, 58, 58, 104};
        for (int i = 0; i < cpuOpChips.length; i++) {
            final int index = i;
            cpuOpChips[i] = kernelChip(opLabels[i], weights[i]);
            cpuOpChips[i].setBackground(rounded(0xffe8efe9, 10));
            cpuOpChips[i].setOnClickListener(v -> selectCpuOp(index));
            addM(second, cpuOpChips[i], dp(weights[i]), dp(30), 0, 5, 0, 0, 0);
        }
        addM(box, second, -1, -2, 0, 0, phoneLayout() ? 5 : 0, 0, 0);
        cpuKernelSummary = text("", 11, SOFT, false);
        addM(box, cpuKernelSummary, -1, -2, 0, 0, 7, 0, 0);
        addM(card, box, -1, -2, 0, 0, 6, 0, 0);
    }

    private void selectCpuPrecision(int index) {
        if (busy || !ready) return;
        cpuDouble = index == 1;
        prefs.edit().putBoolean("cpu_fp64", cpuDouble).apply();
        updateCpuKernelChips();
        resetStressDisplay();
    }

    private void selectCpuThread(int index) {
        if (busy || !ready) return;
        int[] values = {1, 2, 4, 0};
        cpuThreadRequested = values[index];
        prefs.edit().putInt("cpu_threads", cpuThreadRequested).apply();
        updateCpuKernelChips();
        resetStressDisplay();
    }

    private void selectCpuOp(int index) {
        if (busy || !ready) return;
        cpuOp = CpuBurner.OPS[index];
        prefs.edit().putString("cpu_op", cpuOp).apply();
        updateCpuKernelChips();
        resetStressDisplay();
    }

    private CpuBurner.Mode cpuKernelMode() {
        return new CpuBurner.Mode(cpuOp, cpuDouble, cpuThreadRequested);
    }

    private void updateCpuKernelChips() {
        for (int i = 0; i < cpuPrecisionChips.length; i++) {
            if (cpuPrecisionChips[i] == null) continue;
            boolean on = (i == 1) == cpuDouble;
            Motion.tint(cpuPrecisionChips[i], on ? DARK : 0xffe8efe9, on ? WHITE : INK);
            cpuPrecisionChips[i].setAlpha(busy ? 0.55f : 1f);
        }
        int[] threadValues = {1, 2, 4, 0};
        for (int i = 0; i < cpuThreadChips.length; i++) {
            if (cpuThreadChips[i] == null) continue;
            boolean on = threadValues[i] == cpuThreadRequested;
            Motion.tint(cpuThreadChips[i], on ? DARK : 0xffe8efe9, on ? WHITE : INK);
            cpuThreadChips[i].setAlpha(busy ? 0.55f : 1f);
        }
        for (int i = 0; i < cpuOpChips.length; i++) {
            if (cpuOpChips[i] == null) continue;
            boolean on = CpuBurner.OPS[i].equals(cpuOp);
            Motion.tint(cpuOpChips[i], on ? 0xff0d6a5d : 0xffe8efe9, on ? WHITE : INK);
            cpuOpChips[i].setAlpha(busy ? 0.55f : 1f);
        }
        if (cpuKernelSummary != null) {
            CpuBurner.Mode mode = cpuKernelMode();
            cpuKernelSummary.setText("当前 CPU 内核  ·  " + mode.label()
                    + "  ·  4 路独立累加  ·  " + mode.opsPerBatch() + " FLOPs / 批");
        }
    }

    private void selectPrecision(int index) {
        if (busy) return;
        kernelHalf = index == 1;
        updateKernelChips();
        resetStressDisplay();
    }

    private void selectStressMode(int mode) {
        if (busy || !ready) return;
        stressMode = mode;
        prefs.edit().putInt("stress_mode", stressMode).apply();
        updateStressModeChips();
        resetStressDisplay();
        showIdleHero();
        updateControls();
    }

    private void updateStressModeChips() {
        if (gpuOnlyChip == null || cpuOnlyChip == null || dualBurnChip == null) return;
        Motion.tint(gpuOnlyChip, stressMode == MODE_GPU ? DARK : 0xffe9efe8, stressMode == MODE_GPU ? WHITE : INK);
        Motion.tint(cpuOnlyChip, stressMode == MODE_CPU ? DARK : 0xffe9efe8, stressMode == MODE_CPU ? WHITE : INK);
        Motion.tint(dualBurnChip, stressMode == MODE_DUAL ? DARK : 0xffe9efe8, stressMode == MODE_DUAL ? WHITE : INK);
        gpuOnlyChip.setAlpha(busy ? 0.55f : 1f);
        cpuOnlyChip.setAlpha(busy ? 0.55f : 1f);
        dualBurnChip.setAlpha(busy ? 0.55f : 1f);
        if (stressModeNote != null) {
            stressModeNote.setText(stressMode == MODE_GPU
                    ? "GPU 专项：只运行所选 GPU 算力内核，不主动加载 CPU。"
                    : stressMode == MODE_CPU
                    ? "CPU 专项：按所选线程数运行浮点内核，不启动 GPU 烤机。"
                    : "双烤：GPU 与 CPU 按各自配置同步满载；两路 GFLOPS 分开统计。");
        }
        boolean gpu = stressMode != MODE_CPU, cpu = stressMode != MODE_GPU;
        // Runtime keeps only controls, live numbers and charts: the tuning panels fold
        // away so GFLOPS stay on screen together with the hardware power curve.
        boolean editing = !busy;
        if (gpuChooserBox != null) gpuChooserBox.setVisibility(gpu && editing ? View.VISIBLE : View.GONE);
        if (cpuChooserBox != null) cpuChooserBox.setVisibility(cpu && editing ? View.VISIBLE : View.GONE);
        if (stressGpuStats != null) stressGpuStats.setVisibility(gpu ? View.VISIBLE : View.GONE);
        if (stressCpuStats != null) stressCpuStats.setVisibility(cpu ? View.VISIBLE : View.GONE);
        if (stressChart != null) stressChart.setVisibility(gpu ? View.VISIBLE : View.GONE);
        if (stressCpuChart != null) stressCpuChart.setVisibility(cpu ? View.VISIBLE : View.GONE);
    }

    private void selectWidth(int index) {
        if (busy) return;
        kernelWidth = WIDTHS[index];
        updateKernelChips();
        resetStressDisplay();
    }

    private void selectOp(int index) {
        if (busy) return;
        kernelOp = OPS[index];
        updateKernelChips();
        resetStressDisplay();
    }

    private GpuEngine.Mode kernelMode() {
        return new GpuEngine.Mode(kernelOp, kernelWidth, kernelHalf);
    }

    private void updateKernelChips() {
        for (int i = 0; i < precisionChips.length; i++) {
            boolean on = (i == 1) == kernelHalf;
            Motion.tint(precisionChips[i], on ? DARK : 0xffe8efe9, on ? WHITE : INK);
            precisionChips[i].setAlpha(busy ? 0.55f : 1f);
        }
        for (int i = 0; i < widthChips.length; i++) {
            boolean on = WIDTHS[i] == kernelWidth;
            Motion.tint(widthChips[i], on ? DARK : 0xffe8efe9, on ? WHITE : INK);
            widthChips[i].setAlpha(busy ? 0.55f : 1f);
        }
        for (int i = 0; i < opChips.length; i++) {
            boolean on = OPS[i].equals(kernelOp);
            Motion.tint(opChips[i], on ? 0xff0d6a5d : 0xffe8efe9, on ? WHITE : INK);
            opChips[i].setAlpha(busy ? 0.55f : 1f);
        }
        if (kernelSummary != null) {
            GpuEngine.Mode mode = kernelMode();
            kernelSummary.setText("当前 GPU 内核  ·  " + mode.label() + "  ·  "
                    + String.format(Locale.US, "%.1f", mode.opsPerRound() / 1e9) + " G 运算 / 轮");
        }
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
        add(head, text("硬件状态", 21, 0xfff7fff8, true), 0, -2, 1);
        TextView curvePick = text("自选曲线 ›", 11, 0xffffd0a6, true);
        curvePick.setGravity(Gravity.CENTER);
        curvePick.setPadding(dp(10), dp(5), dp(10), dp(5));
        curvePick.setBackground(rounded(0x22ffffff, 12));
        curvePick.setOnClickListener(v -> chooseCurves());
        addM(head, curvePick, -2, -2, 0, 0, 0, 5, 0);
        TextView customize = text("自选指标 ›", 11, 0xffffd0a6, true);
        customize.setGravity(Gravity.CENTER);
        customize.setPadding(dp(10), dp(5), dp(10), dp(5));
        customize.setBackground(rounded(0x22ffffff, 12));
        customize.setOnClickListener(v -> chooseHardwareFields());
        add(head, customize, -2, -2, 0);
        addM(card, head, -1, -2, 0, 0, 0, 0, 1);
        LinearLayout statusRow = rowBox();
        telemetrySource = text("数据等待中…", 11.5f, 0xff9ebdb3, false);
        add(statusRow, telemetrySource, 0, -2, 1);
        refreshButton = text("", 10.5f, 0xffffd0a6, true);
        refreshButton.setGravity(Gravity.CENTER);
        refreshButton.setPadding(dp(9), dp(4), dp(9), dp(4));
        refreshButton.setBackground(rounded(0x22ffffff, 12));
        refreshButton.setOnClickListener(v -> chooseRefreshRate());
        addM(statusRow, refreshButton, -2, -2, 0, 6, 0, 0, 0);
        addM(card, statusRow, -1, -2, 0, 0, 0, 0, 8);
        hwGrid = colBox();
        hwGrid.setGravity(Gravity.TOP);
        add(card, hwGrid, -1, -2, 0);
        battDetailVal = text("电池信息等待中…", 11.5f, 0xffa9c9bd, false);
        addM(card, battDetailVal, -1, -2, 0, 0, 10, 0, 0);
        powerHintVal = text("电池净功率按电流方向显示净充入或净放电（供电缺口）；它不是整机功耗。", 11, 0xff91b6aa, false);
        powerHintVal.setLineSpacing(dp(2), 1.12f);
        addM(card, powerHintVal, -1, -2, 0, 0, 4, 0, 0);
        curveContainer = colBox();
        curveContainer.setGravity(Gravity.TOP);
        for (int i = 0; i < CURVE_COUNT; i++) {
            LinearLayout block = colBox();
            block.setGravity(Gravity.TOP);
            LinearLayout chartHead = rowBox();
            curveTitles[i] = text(CURVE_TITLES[i], 12, 0xfff4fff9, true);
            add(chartHead, curveTitles[i], 0, -2, 1);
            if (i != 2) {
                curveLegendA[i] = text("", 10.5f, CURVE_COLOR_A[i], true);
                add(chartHead, curveLegendA[i], -2, -2, 0);
                curveLegendB[i] = text("", 10.5f, CURVE_COLOR_B[i], true);
                addM(chartHead, curveLegendB[i], -2, -2, 0, 8, 0, 0, 0);
            }
            add(block, chartHead, -1, -2, 0);
            if (i == 2) {
                LinearLayout legendGrid = colBox();
                addM(block, legendGrid, -1, -2, 0, 0, 3, 0, 0);
                for (int rowIndex = 0; rowIndex < 2; rowIndex++) {
                    LinearLayout legendRow = rowBox();
                    add(legendGrid, legendRow, -1, -2, 0);
                    for (int column = 0; column < 4; column++) {
                        int core = rowIndex * 4 + column;
                        TextView legend = text("", 10.5f, CORE_COLORS[core], true);
                        legend.setSingleLine(true);
                        add(legendRow, legend, 0, -2, 1f);
                        coreLegends[core] = legend;
                    }
                }
            }
            boolean pct = i == 3 || i == 6;
            boolean zero = i == 1 || pct;
            float minFull = i == 1 ? 1f : pct ? 100f : 0f;
            curveCharts[i] = i == 2
                    ? new IgniteHistoryChart(this, CORE_COLORS, CURVE_UNITS[i], CURVE_DECIMALS[i], zero, pct, minFull)
                    : new IgniteHistoryChart(this, CURVE_COLOR_A[i], CURVE_COLOR_B[i],
                            CURVE_UNITS[i], CURVE_DECIMALS[i], zero, pct, minFull);
            addM(block, curveCharts[i], -1, dp(102), 0, 0, 5, 0, 0);
            curveBlocks[i] = block;
        }
        add(card, curveContainer, -1, -2, 0);
        curvesEmpty = text("还没有曲线。点「自选曲线」添加温度、频率、负载或功率。",
                11.5f, 0xff9ebdb3, false);
        addM(card, curvesEmpty, -1, -2, 0, 0, 8, 0, 0);
        updateRefreshButton();
        rebuildHardwareSection();
        rebuildCurveSection();
        updateChartVisibility();
        return card;
    }

    private void loadHardwarePrefs() {
        long valid = (1L << HW_TITLES.length) - 1L;
        long stored = prefs.getLong("hw_fields", DEFAULT_HW_MASK);
        if (!prefs.getBoolean("gpu_freq_default_migrated", false)) {
            if (prefs.contains("hw_fields") && stored == 0xffL) stored |= 1L << 13;
            prefs.edit().putLong("hw_fields", stored)
                    .putBoolean("gpu_freq_default_migrated", true).apply();
        }
        hwMask = stored & valid;
        long curvesValid = (1L << CURVE_COUNT) - 1L;
        curveMask = prefs.getLong("hw_curves", DEFAULT_CURVE_MASK) & curvesValid;
        int ms = prefs.getInt("hw_refresh_ms", 1000);
        boolean allowed = false;
        for (int value : HW_REFRESH_MS) if (value == ms) allowed = true;
        hwRefreshMs = allowed ? ms : 1000;
    }

    private void chooseHardwareFields() {
        final long[] mask = {hwMask};
        final boolean[] checked = new boolean[HW_TITLES.length];
        for (int i = 0; i < checked.length; i++) checked[i] = (mask[0] & (1L << i)) != 0;
        new AlertDialog.Builder(this)
                .setTitle("自选硬件状态（可多选）")
                .setMultiChoiceItems(HW_TITLES, checked, (dialog, which, on) -> {
                    if (on) mask[0] |= 1L << which;
                    else mask[0] &= ~(1L << which);
                })
                .setPositiveButton("应用", (dialog, which) -> {
                    hwMask = mask[0];
                    prefs.edit().putLong("hw_fields", hwMask).apply();
                    rebuildHardwareSection();
                })
                .setNeutralButton("恢复默认", (dialog, which) -> {
                    hwMask = DEFAULT_HW_MASK;
                    prefs.edit().putLong("hw_fields", hwMask).apply();
                    rebuildHardwareSection();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void chooseCurves() {
        final long[] mask = {curveMask};
        final String[] items = new String[CURVE_COUNT];
        final boolean[] checked = new boolean[CURVE_COUNT];
        for (int i = 0; i < CURVE_COUNT; i++) {
            items[i] = CURVE_TITLES[i] + " · " + CURVE_UNITS[i] + " · "
                    + CURVE_SERIES_A[i]
                    + (CURVE_SERIES_B[i].isEmpty() ? "" : " / " + CURVE_SERIES_B[i]);
            checked[i] = (mask[0] & (1L << i)) != 0;
        }
        new AlertDialog.Builder(this)
                .setTitle("自选曲线图（可多选）")
                .setMultiChoiceItems(items, checked, (dialog, which, on) -> {
                    if (on) mask[0] |= 1L << which;
                    else mask[0] &= ~(1L << which);
                })
                .setPositiveButton("应用", (dialog, which) -> {
                    curveMask = mask[0];
                    prefs.edit().putLong("hw_curves", curveMask).apply();
                    rebuildCurveSection();
                })
                .setNeutralButton("恢复默认", (dialog, which) -> {
                    curveMask = DEFAULT_CURVE_MASK;
                    prefs.edit().putLong("hw_curves", curveMask).apply();
                    rebuildCurveSection();
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void chooseRefreshRate() {
        int current = 1;
        for (int i = 0; i < HW_REFRESH_MS.length; i++) {
            if (HW_REFRESH_MS[i] == hwRefreshMs) current = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("硬件状态刷新间隔")
                .setSingleChoiceItems(HW_REFRESH_LABELS, current, (dialog, which) -> {
                    dialog.dismiss();
                    setHardwareRefresh(HW_REFRESH_MS[which]);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void setHardwareRefresh(int ms) {
        hwRefreshMs = ms;
        prefs.edit().putInt("hw_refresh_ms", ms).commit();
        updateRefreshButton();
        updateChartVisibility();
        ui.removeCallbacks(telemetryTick);
        if (telemetryRunning) ui.post(telemetryTick);
    }

    private void sampleGpuFrequency() {
        if (busy) {
            Toast.makeText(this, "测试进行中，请等烤机结束后再采样 GPU 频率",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (gpuFreqSampling) return;
        final IBridge api = bridge;
        if (api == null) {
            Toast.makeText(this, "需要从帧迹连接 Shizuku 后进入算力测试",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        gpuFreqSampling = true;
        updateHardwareValues(latest);
        Toast.makeText(this, "正在运行约 3 秒 GPU 短负载并采样频率…",
                Toast.LENGTH_SHORT).show();
        final Future<?> pulse = engineExec.submit(() -> {
            try {
                engine.runStress(GpuEngine.DEFAULT_MODE, 3000L, null, new AtomicBoolean(false));
            } catch (Throwable ignored) {
            }
        });
        freqExec.execute(() -> {
            String response = null;
            try {
                response = api.call(11, "", 0);
            } catch (Throwable ignored) {
            }
            try {
                pulse.get(6, TimeUnit.SECONDS);
            } catch (Throwable ignored) {
            }
            final String value = response;
            ui.post(() -> {
                if (destroyed) return;
                gpuFreqSampling = false;
                boolean ok = false;
                double last = Double.NaN;
                double peak = Double.NaN;
                long events = 0;
                if (value != null) {
                    String[] parts = value.trim().split("\\s+");
                    try {
                        if (parts.length == 3) {
                            events = Long.parseLong(parts[0]);
                            last = Long.parseLong(parts[1]) / 1000.0;
                            peak = Long.parseLong(parts[2]) / 1000.0;
                            ok = events > 0 && Double.isFinite(last) && Double.isFinite(peak)
                                    && last > 0 && peak > 0;
                        }
                    } catch (Exception ignored) {
                    }
                }
                if (ok) {
                    gpuFreqLastMhz = last;
                    gpuFreqPeakMhz = peak;
                    gpuFreqEvents = (int) Math.min(Integer.MAX_VALUE, events);
                    updateHardwareValues(latest);
                    Toast.makeText(this, String.format(Locale.US,
                                    "GPU 最近 %.0f MHz · 峰值 %.0f MHz · %d 次变频事件",
                                    last, peak, events), Toast.LENGTH_LONG).show();
                } else {
                    updateHardwareValues(latest);
                    Toast.makeText(this,
                            "本次没有捕捉到 GPU 变频事件。可保持页面滚动重试，空闲时可能没有事件。",
                            Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    private void updateRefreshButton() {
        if (refreshButton == null) return;
        String label = hwRefreshMs == 500 ? "0.5 秒 · 高频"
                : hwRefreshMs == 1000 ? "1 秒 · 默认" : (hwRefreshMs / 1000) + " 秒";
        refreshButton.setText("刷新 " + label + " ▾");
    }

    private void updateChartVisibility() {
        if (curveTitles[0] == null) return;
        int windowSeconds = Math.round(hwRefreshMs * IgniteHistoryChart.CAPACITY / 1000f);
        for (int i = 0; i < CURVE_COUNT; i++) {
            curveTitles[i].setText(CURVE_TITLES[i] + " · 最近 " + windowSeconds + " 秒");
        }
    }

    private void rebuildCurveSection() {
        if (curveContainer == null) return;
        curveContainer.removeAllViews();
        for (int order = 0; order < CURVE_ORDER.length; order++) {
            int i = CURVE_ORDER[order];
            if ((curveMask & (1L << i)) == 0) continue;
            addM(curveContainer, curveBlocks[i], -1, -2, 0, 0,
                    curveContainer.getChildCount() == 0 ? 0 : 10, 0, 0);
        }
        curvesEmpty.setVisibility(curveMask == 0L ? View.VISIBLE : View.GONE);
        updateChartVisibility();
    }

    private static int hwBackground(int id) {
        if (id == 6) return 0x22ff9c63;
        if (id == 7) return 0x1c79d9f2;
        return 0x1dffffff;
    }

    private static int hwTextColor(int id) {
        if (id == 6) return 0xffffb47d;
        if (id == 7) return 0xff8be2f4;
        return 0xfff7fff8;
    }

    private void rebuildHardwareSection() {
        if (hwGrid == null) return;
        hwGrid.removeAllViews();
        for (int i = 0; i < hwValues.length; i++) hwValues[i] = null;
        int pending = -1;
        for (int id = 0; id < HW_METRIC_COUNT; id++) {
            if ((hwMask & (1L << id)) == 0) continue;
            TextView value = text("—", 21, hwTextColor(id), true);
            if (id == 13) value.setTextSize(13.5f);
            hwValues[id] = value;
            if (pending < 0) {
                pending = id;
            } else {
                addHwRow(pending, id);
                pending = -1;
            }
        }
        if (pending >= 0) addHwRow(pending, -1);
        updateChartVisibility();
        updateHardwareValues(latest);
    }

    private void addHwRow(int first, int second) {
        LinearLayout row = rowBox();
        row.setGravity(Gravity.TOP);
        LinearLayout firstTile = metricTile(HW_TITLES[first], hwValues[first], hwBackground(first));
        if (first == 13) firstTile.setOnClickListener(v -> sampleGpuFrequency());
        add(row, firstTile, 0, -2, 1);
        if (second >= 0) {
            LinearLayout secondTile = metricTile(HW_TITLES[second], hwValues[second],
                    hwBackground(second));
            if (second == 13) secondTile.setOnClickListener(v -> sampleGpuFrequency());
            addM(row, secondTile, 0, -2, 1, 8, 0, 0, 0);
        } else {
            addM(row, new View(this), 0, 1, 1, 8, 0, 0, 0);
        }
        addM(hwGrid, row, -1, -2, 0, 0, hwGrid.getChildCount() == 0 ? 0 : 8, 0, 0);
    }

    private void updateHardwareValues(Telemetry t) {
        for (int i = 0; i < HW_METRIC_COUNT; i++) {
            if (hwValues[i] == null) continue;
            String value;
            int color = hwTextColor(i);
            switch (i) {
                case 0:
                    value = temp(t.gpuTemp);
                    if (t.gpuTemp >= 85f) color = 0xffff9a7a;
                    break;
                case 1:
                    value = temp(t.cpuTemp);
                    if (t.cpuTemp >= 85f) color = 0xffff9a7a;
                    break;
                case 2:
                    value = percent(t.gpuLoad);
                    color = SignalColors.loadOnDark(t.gpuLoad);
                    break;
                case 3:
                    value = percent(t.cpuLoad);
                    color = SignalColors.loadOnDark(t.cpuLoad);
                    break;
                case 4:
                    value = t.cpuMaxMhz >= 0
                            ? String.format(Locale.US, "%.0f MHz", t.cpuMaxMhz) : "—";
                    break;
                case 5:
                    value = t.memAvailGiB >= 0
                            ? String.format(Locale.US, "%.2f GiB", t.memAvailGiB) : "—";
                    break;
                case 6:
                    value = Double.isFinite(t.dischargeW) ? power(t.dischargeW) : "—";
                    break;
                case 7:
                    value = Double.isFinite(t.chargeW) ? power(t.chargeW) : "—";
                    break;
                case 8:
                    value = t.batteryPct >= 0
                            ? String.format(Locale.US, "%.0f%%", t.batteryPct) : "—";
                    break;
                case 9:
                    value = temp(t.batteryTemp);
                    color = SignalColors.batteryTemperatureOnDark(t.batteryTemp);
                    break;
                case 10:
                    value = t.batteryVoltage > 0
                            ? String.format(Locale.US, "%.2f V", t.batteryVoltage) : "—";
                    break;
                case 11:
                    value = Double.isFinite(t.currentMa)
                            ? String.format(Locale.US, "%+.0f mA", t.currentMa) : "—";
                    break;
                case 12:
                    value = t.refreshHz > 0
                            ? String.format(Locale.US, "%.0f Hz", t.refreshHz) : "—";
                    break;
                case 13:
                    value = gpuFreqSampling ? "采样中…"
                            : Double.isFinite(gpuFreqLastMhz)
                            ? String.format(Locale.US, "%.0f / %.0f MHz",
                            gpuFreqLastMhz, gpuFreqPeakMhz) : "点按采样";
                    break;
                default:
                    value = "—";
            }
            hwValues[i].setText(value);
            hwValues[i].setTextColor(color);
        }
    }

    private LinearLayout buildHistoryCard() {
        LinearLayout card = panel();
        LinearLayout head = rowBox();
        add(head, text("测试档案", 21, INK, true), 0, -2, 1);
        clearHistory = text("清空", 11.5f, CORAL, true);
        clearHistory.setGravity(Gravity.CENTER);
        clearHistory.setPadding(dp(9), dp(5), dp(9), dp(5));
        clearHistory.setOnClickListener(v -> { historyExpanded = !historyExpanded; renderHistory(); });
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
        add(card, text("测试内容介绍", 18, INK, true), -1, -2, 0);
        TextView how = text("WHAT EACH TEST MEASURES", 9.5f, 0xffa95132, true);
        how.setLetterSpacing(0.11f);
        addM(card, how, -1, -2, 0, 0, 4, 0, 7);
        TextView body = text(INTRO_TEXT, 12, SOFT, false);
        body.setLineSpacing(dp(3), 1.18f);
        addM(card, body, -1, -2, 0, 0, 0, 0, 0);
        return card;
    }

    private void showIdleHero() {
        if (heroNumber == null) return;
        heroNumber.setText("待测");
        heroNumber.setTextSize(48);
        heroUnit.setText("GFLOPS");
        heroLabel.setText(stressMode == MODE_DUAL ? "CPU + GPU 双烤 · 等待设置"
                : stressMode == MODE_CPU ? "CPU 浮点专项 · 等待设置" : "GPU 算力专项 · 等待设置");
        heroSub.setText("CPU、GPU 各自可调内核与时长 · 潮汐环站 3D 压力独立保留");
        dial.setAccent(ORANGE);
        dial.setState(0, "待命", stressMode == MODE_DUAL ? "双烤" : stressMode == MODE_CPU ? "CPU 浮点" : "GPU 算力");
    }

    private void togglePerformanceRequest() {
        if (busy || perfReleasing) return;
        perfRequestOptIn = !perfRequestOptIn;
        prefs.edit().putBoolean(PERF_OPT_IN, perfRequestOptIn).apply();
        perfError = "";
        if (!perfRequestOptIn && perfHeld) releasePerformanceRequestAsync();
        updatePerformanceUi();
    }

    private void requestPerformanceForRun() {
        if (!perfRequestOptIn || perfHeld || perfReleasing) return;
        IBridge api = bridge;
        if (api == null) {
            perfError = "请求失败：Shizuku 未连接";
            updatePerformanceUi();
            return;
        }
        try {
            String reply = api.call(29, "true", 0);
            if (!"OK".equals(reply)) throw new IOException(reply == null ? "系统未确认" : reply);
            perfHeld = true;
            perfError = "";
            prefs.edit().putBoolean(PERF_HELD, true).commit();
        } catch (Throwable t) {
            perfError = "请求失败：" + perfMessage(t);
        }
        updatePerformanceUi();
    }

    private void releasePerformanceRequestAsync() {
        if (!perfHeld || perfReleasing) return;
        perfReleasing = true;
        perfError = "";
        updatePerformanceUi();
        final IBridge api = bridge;
        perfExec.execute(() -> {
            boolean ok = false;
            String error = null;
            try {
                if (api == null) throw new IOException("Shizuku 未连接");
                String reply = api.call(29, "false", 0);
                if (!"OK".equals(reply)) throw new IOException(reply == null ? "系统未确认" : reply);
                ok = true;
            } catch (Throwable t) {
                error = perfMessage(t);
            }
            final boolean success = ok;
            final String failure = error;
            ui.post(() -> {
                if (destroyed) return;
                perfReleasing = false;
                if (success) {
                    perfHeld = false;
                    prefs.edit().remove(PERF_HELD).apply();
                    perfError = "";
                } else {
                    perfError = "恢复失败：" + failure + "（稍后重试）";
                }
                updatePerformanceUi();
                if (success && busy && perfRequestOptIn && telemetryRunning) requestPerformanceForRun();
            });
        });
    }

    /** Best-effort synchronous restore for Activity teardown; marker stays for next launch on failure. */
    private void releasePerformanceRequestBlocking() {
        if ((!perfHeld && !prefs.getBoolean(PERF_HELD, false))) return;
        IBridge api = bridge;
        if (api == null) return;
        try {
            String reply = api.call(29, "false", 0);
            if (!"OK".equals(reply)) return;
            perfHeld = false;
            perfReleasing = false;
            prefs.edit().remove(PERF_HELD).commit();
        } catch (Throwable ignored) {}
    }

    private static String perfMessage(Throwable t) {
        String message = t.getMessage();
        if (message == null || message.isEmpty()) message = t.toString();
        return message.length() > 80 ? message.substring(0, 80) : message;
    }

    private static String thermalLabel(int status) {
        switch (status) {
            case 0: return "正常";
            case 1: return "轻度热节流";
            case 2: return "中度热节流";
            case 3: return "重度热节流";
            case 4: return "严重热节流";
            case 5: return "紧急热限制";
            case 6: return "关机热保护";
            default: return "未读取";
        }
    }

    private static String clusterFrequencies(float[] values) {
        if (values == null) return "—";
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < values.length) {
            if (!(values[i] > 0)) { i++; continue; }
            int start = i, end = i;
            while (end + 1 < values.length && values[end + 1] > 0
                    && Math.abs(values[end + 1] - values[i]) < 0.005f) end++;
            if (out.length() > 0) out.append(" · ");
            out.append(start == end ? "核心" + start + " " : "核心" + start + "–" + end + " ");
            out.append(String.format(Locale.US, "%.2f GHz", values[i] / 1000f));
            i = end + 1;
        }
        return out.length() == 0 ? "—" : out.toString();
    }

    private void updatePerformanceUi() {
        if (perfChip == null) return;
        perfChip.setText(perfRequestOptIn ? "系统性能请求：开（实验）" : "系统性能请求：关");
        Motion.tint(perfChip, perfRequestOptIn ? 0xffb65a2f : 0xffe9efe8,
                perfRequestOptIn ? 0xfffffff5 : INK);
        perfChip.setAlpha(busy || perfReleasing ? 0.55f : 1f);
        String head;
        if (perfReleasing) head = "正在恢复系统性能设置…";
        else if (!perfError.isEmpty()) head = perfError;
        else if (perfHeld) head = "已请求固定性能模式（实验），测试结束自动恢复。";
        else if (perfRequestOptIn) head = "开启：开始测试时请求，结束或离开页面自动恢复。";
        else head = "关闭：系统按默认调度运行。";
        String freq = latest == null ? "—" : clusterFrequencies(latest.cpuFreqMhz);
        String thermal = latest == null ? "未读取" : thermalLabel(latest.thermalStatus);
        perfStatus.setText(head + "\n当前核心频率：" + freq + " · 温控：" + thermal
                + "\n固定性能模式锁定的是可持续工作点，不等于最高频率。");
    }

    private void updateControls() {
        if (mainButton == null) return;
        boolean stress = busy && stressRunning;
        if (!ready) {
            mainButton.setText("正在载入 GPU…");
            mainButton.setAlpha(0.6f);
            mainButton.setEnabled(false);
            stressStart.setText("正在载入…");
            stressStart.setAlpha(0.55f);
            stressStart.setEnabled(false);
        } else if (stress) {
            String stop = runMode == MODE_DUAL ? "停止双烤"
                    : runMode == MODE_CPU ? "停止 CPU 烤机" : "停止 GPU 烤机";
            mainButton.setText("■  " + stop);
            Motion.tint(mainButton,0xfff2b58e,0xff123c34);
            mainButton.setAlpha(1f);
            mainButton.setEnabled(true);
            stressStart.setText("■ " + stop);
            Motion.tint(stressStart,CORAL,0xfffffff5);
            stressStart.setAlpha(1f);
            stressStart.setEnabled(true);
        } else {
            String start = stressMode == MODE_DUAL ? "开始双烤"
                    : stressMode == MODE_CPU ? "开始 CPU 专项" : "开始 GPU 专项";
            mainButton.setText("▶  " + start);
            Motion.tint(mainButton,ORANGE,0xff153b33);
            mainButton.setAlpha(1f);
            mainButton.setEnabled(true);
            stressStart.setText("▶ " + start);
            Motion.tint(stressStart,DARK,WHITE);
            stressStart.setAlpha(1f);
            stressStart.setEnabled(true);
        }
        for (TextView chip : durationChips) chip.setAlpha(busy ? 0.55f : 1f);
        if (customDurationChip != null) customDurationChip.setAlpha(busy ? 0.55f : 1f);
        if (unlimitedDurationChip != null) unlimitedDurationChip.setAlpha(busy ? 0.55f : 1f);
        updateKernelChips();
        updateCpuKernelChips();
        updateStressModeChips();
        updatePerformanceUi();
    }

    private void updateDurationChips() {
        boolean preset = false;
        for (int i = 0; i < DURATIONS.length; i++) {
            boolean selected = DURATIONS[i] == stressDurationS;
            preset |= selected;
            Motion.tint(durationChips[i], selected ? DARK : 0xffe9efe8, selected ? WHITE : INK);
        }
        if (customDurationChip != null) {
            boolean selected = stressDurationS > 0 && !preset;
            customDurationChip.setText(selected ? stressDurationS + " 秒" : "自定义");
            Motion.tint(customDurationChip, selected ? DARK : 0xffe9efe8, selected ? WHITE : INK);
        }
        if (unlimitedDurationChip != null) {
            boolean selected = stressDurationS == 0;
            Motion.tint(unlimitedDurationChip, selected ? DARK : 0xffe9efe8, selected ? WHITE : INK);
        }
    }

    private void selectDuration(int index) {
        if (busy || !ready) return;
        setStressDuration(DURATIONS[index]);
    }

    private void setStressDuration(int seconds) {
        stressDurationS = seconds;
        stressDurationMs = stressDurationS <= 0 ? 0L : stressDurationS * 1000L;
        prefs.edit().putInt("stress_duration_s", stressDurationS).apply();
        updateDurationChips();
        resetStressDisplay();
    }

    private void showCustomDurationDialog() {
        if (busy || !ready) return;
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setSingleLine(true);
        input.setHint("5–3600 秒");
        input.setText(String.valueOf(stressDurationS));
        input.setSelectAllOnFocus(true);
        input.setPadding(dp(16), dp(8), dp(16), dp(8));
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("自定义烤机时长")
                .setMessage("输入 5–3600 秒的整数。时间越长，温度和耗电越高；请保持通风，可随时停止。")
                .setView(input)
                .setNegativeButton("取消", null)
                .setPositiveButton("确定", null)
                .create();
        dialog.setOnShowListener(z -> dialog.getWindow().setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE));
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String raw = input.getText().toString().trim();
            long seconds;
            try {
                seconds = Long.parseLong(raw);
            } catch (Exception e) {
                input.setError("请输入整数秒数");
                return;
            }
            if (seconds < MIN_STRESS_SECONDS || seconds > MAX_STRESS_SECONDS) {
                input.setError("请输入 5–3600 秒之间的整数");
                return;
            }
            dialog.dismiss();
            setStressDuration((int) seconds);
        });
    }

    private void resetStressDisplay() {
        liveStress.clear();
        liveCpuStress.clear();
        if (stressChart != null) stressChart.clear(stressDurationMs);
        if (stressCpuChart != null) stressCpuChart.clear(stressDurationMs);
        if (stressCurrent != null) {
            stressCurrent.setText("—");
            stressAverage.setText("—");
            stressPeak.setText("—");
            stressMaxTemp.setText("—");
            stressCpuCurrent.setText("—");
            stressCpuAverage.setText("—");
            stressCpuPeak.setText("—");
            stressCpuMaxTemp.setText("—");
            stressProgress.setProgress(0);
            String kind = stressMode == MODE_DUAL ? "CPU + GPU 双烤"
                    : stressMode == MODE_CPU ? "CPU 浮点专项" : "GPU 算力专项";
            stressStatusLine.setText((stressDurationS == 0
                    ? "已选永续模式。持续运行直到手动停止；会持续升温，请保持通风。"
                    : "已选 " + stressDurationS + " 秒。等待点火；持续烤机会升温，建议保持通风。")
                    + " 当前为 " + kind + "。");
            setPill(stressStatus, "未开始", 0xffe6eee8, SOFT);
        }
    }

    private void updateStressTempDisplay() {
        if (stressMaxTemp == null) return;
        stressMaxTemp.setText(liveStress.isEmpty() ? "—" : temp(runMaxGpu));
        stressCpuMaxTemp.setText(liveCpuStress.isEmpty() ? "—" : temp(runMaxCpu));
    }

    private void resetRunExtremes() {
        runMaxGpu = -1;
        runMaxCpu = -1;
        runMaxLoad = -1;
        runMaxDischarge = -1;
        runMaxCharge = -1;
        runMinBattery = 101;
        if (latest != null) observeTelemetry(latest);
    }

    private void observeTelemetry(Telemetry t) {
        if (t.gpuTemp >= 0) runMaxGpu = Math.max(runMaxGpu, t.gpuTemp);
        if (t.cpuTemp >= 0) runMaxCpu = Math.max(runMaxCpu, t.cpuTemp);
        if (t.gpuLoad >= 0) runMaxLoad = Math.max(runMaxLoad, t.gpuLoad);
        if (Double.isFinite(t.dischargeW)) runMaxDischarge = Math.max(runMaxDischarge, t.dischargeW);
        if (Double.isFinite(t.chargeW)) runMaxCharge = Math.max(runMaxCharge, t.chargeW);
        if (t.batteryPct >= 0) runMinBattery = Math.min(runMinBattery, Math.round(t.batteryPct));
        if (runArchive != null && busy && stressRunning) {
            BenchmarkArchive.HardwarePoint p = new BenchmarkArchive.HardwarePoint();
            p.elapsedMs = Math.max(0L, SystemClock.elapsedRealtime() - stressStartedAt);
            p.gpuTemp = t.gpuTemp;
            p.cpuTemp = t.cpuTemp;
            p.batteryTemp = t.batteryTemp;
            p.batteryW = Double.isFinite(t.netW) ? (float) t.netW : Float.NaN;
            p.batteryPct = t.batteryPct;
            p.batteryVoltage = t.batteryVoltage;
            p.currentMa = Double.isFinite(t.currentMa) ? (float) t.currentMa : Float.NaN;
            p.cpuMaxMhz = t.cpuMaxMhz;
            for (int core = 0; core < p.cpuCoreMhz.length; core++) {
                p.cpuCoreMhz[core] = t.cpuFreqMhz[core];
            }
            p.gpuLoad = t.gpuLoad;
            p.cpuLoad = t.cpuLoad;
            p.memAvailableGiB = t.memAvailGiB;
            p.thermalStatus = t.thermalStatus;
            runArchive.hardware.add(p);
        }
    }

    private void startQuick() {
        if (busy || !ready) return;
        if (gpuFreqSampling) {
            Toast.makeText(this, "正在采样 GPU 频率，请稍候再开始", Toast.LENGTH_SHORT).show();
            return;
        }
        if (perfReleasing) {
            Toast.makeText(this, "正在恢复上次性能设置，请稍候再开始", Toast.LENGTH_SHORT).show();
            return;
        }
        requestPerformanceForRun();
        runArchive = null;
        busy = true;
        stressRunning = false;
        cancel.set(false);
        final int token = ++runToken;
        resetRunExtremes();
        stressStartedAt = SystemClock.elapsedRealtime();
        setPill(quickStatus, "测量中", 0xffffe8d8, 0xffa64827);
        if (quickScore != null) quickScore.setText("…");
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
        dial.setState(3, "点火", "0 / 5");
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
        livePassCount = 0;
        if (stage < 0 || stage >= QUICK_CAPTIONS.length) return;
        int base = 4 + stage * 20;
        dial.setState(base, String.format(Locale.US, "%02d/05", stage + 1), QUICK_CAPTIONS[stage]);
        heroLabel.setText(stage == 0 ? "FP32 单精度 · 正在测量" : "FP32 单精度实测峰值");
    }

    private void onQuickLive(int token, int stage, double value) {
        if (destroyed || token != runToken || !busy) return;
        QuickRow row = quickRows[stage];
        livePassCount++;
        int base = 4 + stage * 20;
        int progress = Math.min(98, base + livePassCount * 4);
        dial.setState(progress, String.format(Locale.US, "%02d/05", stage + 1),
                QUICK_CAPTIONS[stage]);
        String note = "第 " + Math.min(3, livePassCount) + " 轮 · 即时值";
        if (stage == 0) {
            row.value.setText(fmt0(value));
            row.note.setText(note);
            heroNumber.setText(fmt0(value));
        } else if (stage < 4) {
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
        runArchive = null;
        releasePerformanceRequestAsync();
        currentQuick = result;
        double score = scoreOf(result);
        if (score > 0) {
            quickLatestScore = score;
            if (score > quickBestScore) {
                quickBestScore = Math.round(score);
                prefs.edit().putLong(BEST_SCORE, quickBestScore).commit();
            }
        }
        renderQuickScores();
        quickRows[0].value.setText(fmt0(result.fp32.gflops));
        quickRows[0].note.setText("波动 " + fmt2(result.fp32.variabilityPct) + "% · 校验通过");
        quickRows[1].value.setText(fmt0(result.half.gflops));
        double ratio = result.fp32.gflops > 0 ? result.half.gflops / result.fp32.gflops * 100.0 : 0;
        quickRows[1].note.setText("为 FP32 的 " + fmt1(ratio) + "% · 波动 " + fmt2(result.half.variabilityPct) + "%");
        quickRows[2].value.setText(fmt0(result.matrix.gflops));
        quickRows[2].note.setText("波动 " + fmt2(result.matrix.variabilityPct) + "% · 校验通过");
        quickRows[3].value.setText(fmt0(result.integer.gflops));
        quickRows[3].note.setText("波动 " + fmt2(result.integer.variabilityPct) + "% · 校验通过");
        quickRows[4].value.setText(fmt1(result.bandwidth.gbPerSec));
        quickRows[4].note.setText("波动 " + fmt2(result.bandwidth.variabilityPct) + "% · 校验通过");
        heroNumber.setText(fmt0(result.fp32.gflops));
        heroNumber.setTextSize(65);
        heroUnit.setText("GFLOPS");
        heroLabel.setText("FP32 单精度实测峰值 · 已完成");
        heroSub.setText("半精度为 FP32 的 " + fmt1(ratio) + "% · 矩阵 " + fmt0(result.matrix.gflops)
                + " · 整数 " + fmt0(result.integer.gflops) + " GOPS · 算力分 " + fmt0(score));
        dial.setAccent(GOLD);
        dial.setState(100, "完成", "一轮体检");
        setPill(quickStatus, "已完成", 0xffd9f1e5, 0xff0a665b);
        Record rec = new Record();
        rec.type = "quick";
        rec.time = System.currentTimeMillis();
        rec.fp32 = result.fp32.gflops;
        rec.half = result.half.gflops;
        rec.matrix = result.matrix.gflops;
        rec.integer = result.integer.gflops;
        rec.bandwidth = result.bandwidth.gbPerSec;
        rec.score = score;
        rec.maxGpuTemp = runMaxGpu;
        rec.maxCpuTemp = runMaxCpu;
        rec.maxDischarge = runMaxDischarge;
        rec.maxCharge = runMaxCharge;
        addRecord(rec);
        updateControls();
    }

    private void onQuickCancelled(int token) {
        if (destroyed || token != runToken) return;
        busy = false;
        stressRunning = false;
        releasePerformanceRequestAsync();
        cancel.set(false);
        setPill(quickStatus, "已停止", 0xfff4ead8, 0xff856226);
        renderQuickScores();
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
        boolean quick = !stressRunning;
        cancel.set(true);
        busy = false;
        stressRunning = false;
        runArchive = null;
        releasePerformanceRequestAsync();
        ui.removeCallbacks(stressUpdater);
        if (quick) renderQuickScores();
        fail("测试未完成", t);
    }

    private void renderQuickScores() {
        if (quickScore != null) {
            quickScore.setText(quickLatestScore > 0 ? fmt0(quickLatestScore) + " 分" : "—");
        }
        if (quickBest != null) {
            quickBest.setText(quickBestScore > 0 ? fmt0(quickBestScore) + " 分" : "—");
        }
    }

    private void startStress() {
        if (busy || !ready) return;
        final int wantedMode = stressMode;
        final boolean gpuWanted = wantedMode != MODE_CPU, cpuWanted = wantedMode != MODE_GPU;
        if (gpuWanted && gpuFreqSampling) {
            Toast.makeText(this, "正在采样 GPU 频率，请稍候再开始", Toast.LENGTH_SHORT).show();
            return;
        }
        if (perfReleasing) {
            Toast.makeText(this, "正在恢复上次性能设置，请稍候再开始", Toast.LENGTH_SHORT).show();
            return;
        }
        requestPerformanceForRun();
        final GpuEngine.Mode gpuMode = kernelMode();
        final CpuBurner.Mode cpuMode = cpuKernelMode();
        runArchive = new BenchmarkArchive.Data();
        busy = true;
        stressRunning = true;
        runMode = wantedMode;
        runCpuThreads = cpuWanted ? cpuMode.effectiveThreads() : 0;
        cancel.set(false);
        final int token = ++runToken;
        liveStress.clear();
        liveCpuStress.clear();
        runGpuResult = null;
        runCpuResult = null;
        gpuResultReady = !gpuWanted;
        cpuResultReady = !cpuWanted;
        stressDurationMs = stressDurationS * 1000L;
        stressStartedAt = SystemClock.elapsedRealtime();
        resetRunExtremes();
        resetStressDisplay();
        setPill(stressStatus, runMode == MODE_DUAL ? "双烤中"
                : runMode == MODE_CPU ? "CPU 烤机中" : "GPU 烤机中", 0xffffe2d2, 0xffa33f1c);
        stressStatusLine.setText(runMode == MODE_DUAL
                ? "双烤预热中：GPU 内核与 CPU " + runCpuThreads + " 线程浮点同步加载…"
                : runMode == MODE_CPU ? "CPU " + runCpuThreads + " 线程 " + cpuMode.precisionLabel() + " 浮点预热中…"
                : "预热中，马上开始记录第一组 GPU 样本…");
        heroNumber.setText("…");
        heroNumber.setTextSize(65);
        heroUnit.setText("GFLOPS");
        heroLabel.setText(runMode == MODE_DUAL ? "CPU + GPU 双烤 · GPU 实时算力"
                : runMode == MODE_CPU ? "CPU 浮点专项 · 实时算力" : "GPU 算力专项 · 实时算力");
        String timing = stressDurationS == 0 ? "永续 · 随时可停" : stressDurationS + " 秒 · 随时可停";
        heroSub.setText(runMode == MODE_DUAL ? "GPU " + gpuMode.label() + " · CPU " + cpuMode.label()
                : runMode == MODE_CPU ? cpuMode.label() + " · " + timing
                : gpuMode.label() + " · " + timing);
        dial.setAccent(CORAL);
        dial.setState(0, "预热", runMode == MODE_DUAL ? "双烤" : runMode == MODE_CPU ? "CPU 浮点" : "GPU 算力");
        if (gpuWanted) stressCurrent.setText("…");
        if (cpuWanted) stressCpuCurrent.setText("…");
        stressMaxTemp.setText("—");
        stressCpuMaxTemp.setText("—");
        stressChart.clear(stressDurationMs);
        stressCpuChart.clear(stressDurationMs);
        stressProgress.setProgress(0);
        updateControls();
        ui.removeCallbacks(stressUpdater);
        ui.post(stressUpdater);
        if (gpuWanted) {
            engineExec.execute(() -> {
                try {
                    GpuEngine.StressResult result = engine.runStress(gpuMode, stressDurationMs,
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
                    ui.post(() -> onStressGpuDone(token, result));
                } catch (Throwable t) {
                    Log.e(TAG, "GPU stress failed", t);
                    ui.post(() -> onEngineRunFailed(token, t));
                }
            });
        }
        if (cpuWanted) {
            cpuExec.execute(() -> {
                try {
                    GpuEngine.StressResult result = CpuBurner.run(cpuMode, stressDurationMs,
                            (elapsedMs, gflops) -> ui.post(() -> onCpuStressLive(token, elapsedMs, gflops)),
                            cancel);
                    ui.post(() -> onStressCpuDone(token, result));
                } catch (Throwable t) {
                    Log.e(TAG, "CPU stress failed", t);
                    ui.post(() -> onEngineRunFailed(token, t));
                }
            });
        }
    }

    private static boolean gpuActive(int mode) { return mode != MODE_CPU; }
    private static boolean cpuActive(int mode) { return mode != MODE_GPU; }

    private String stressLiveStatus() {
        if (liveStress.isEmpty() && liveCpuStress.isEmpty()) {
            return runMode == MODE_DUAL
                    ? "双烤预热中：GPU 内核与 CPU " + runCpuThreads + " 线程浮点同步加载…"
                    : runMode == MODE_CPU ? "CPU " + runCpuThreads + " 线程浮点预热中…"
                    : "预热中，马上开始记录第一组 GPU 样本…";
        }
        StringBuilder s = new StringBuilder(runMode == MODE_DUAL ? "双烤中 · " : "");
        if (gpuActive(runMode)) {
            if (liveStress.isEmpty()) s.append("GPU 预热中");
            else {
                s.append("GPU ").append(fmt0(liveStress.get(liveStress.size() - 1).gflops))
                        .append(" GFLOPS（").append(liveStress.size()).append(" 点）");
            }
        }
        if (cpuActive(runMode)) {
            if (s.length() > 0 && !s.toString().endsWith("· ")) s.append(" · ");
            if (liveCpuStress.isEmpty()) s.append("CPU 预热中");
            else {
                s.append("CPU ").append(fmt0(liveCpuStress.get(liveCpuStress.size() - 1).gflops))
                        .append(" GFLOPS（").append(liveCpuStress.size()).append(" 点）");
            }
        }
        return s.toString();
    }

    private final Runnable stressUpdater = new Runnable() {
        @Override
        public void run() {
            if (destroyed || !busy || !stressRunning) return;
            long elapsed = SystemClock.elapsedRealtime() - stressStartedAt;
            float pct = stressDurationMs > 0 ? Math.min(100f, elapsed * 100f / stressDurationMs) : 0f;
            stressProgress.setProgress((int) Math.min(1000, pct * 10));
            dial.setState(pct, mmss(elapsed), stressDurationMs > 0
                    ? "剩 " + mmss(Math.max(0, stressDurationMs - elapsed))
                    : "永续 · 随时可停");
            stressStatusLine.setText(stressLiveStatus());
            ui.postDelayed(this, 250);
        }
    };

    private void onStressLive(int token, long elapsedMs, double gflops) {
        if (destroyed || token != runToken || !busy || !stressRunning || !gpuActive(runMode)) return;
        liveStress.add(new GpuEngine.StressSample(elapsedMs, gflops));
        stressChart.setSamples(liveStress,
                stressDurationMs > 0 ? stressDurationMs : Math.max(1000L, elapsedMs), elapsedMs);
        stressCurrent.setText(fmt0(gflops));
        heroNumber.setText(fmt0(gflops));
        heroLabel.setText(runMode == MODE_DUAL ? "CPU + GPU 双烤 · GPU 实时算力" : "GPU 算力专项 · 实时算力");
        double sum = 0, peak = 0;
        for (GpuEngine.StressSample sample : liveStress) {
            sum += sample.gflops;
            peak = Math.max(peak, sample.gflops);
        }
        stressAverage.setText(fmt0(sum / liveStress.size()));
        stressPeak.setText(fmt0(peak));
        updateStressTempDisplay();
        stressStatusLine.setText(stressLiveStatus());
    }

    private void onCpuStressLive(int token, long elapsedMs, double gflops) {
        if (destroyed || token != runToken || !busy || !stressRunning || !cpuActive(runMode)) return;
        liveCpuStress.add(new GpuEngine.StressSample(elapsedMs, gflops));
        stressCpuChart.setSamples(liveCpuStress,
                stressDurationMs > 0 ? stressDurationMs : Math.max(1000L, elapsedMs), elapsedMs);
        stressCpuCurrent.setText(fmt0(gflops));
        if (runMode == MODE_CPU) {
            heroNumber.setText(fmt0(gflops));
            heroLabel.setText("CPU 浮点专项 · 实时算力");
        }
        double sum = 0, peak = 0;
        for (GpuEngine.StressSample sample : liveCpuStress) {
            sum += sample.gflops;
            peak = Math.max(peak, sample.gflops);
        }
        stressCpuAverage.setText(fmt0(sum / liveCpuStress.size()));
        stressCpuPeak.setText(fmt0(peak));
        updateStressTempDisplay();
        stressStatusLine.setText(stressLiveStatus());
    }

    private void onStressGpuDone(int token, GpuEngine.StressResult result) {
        if (destroyed || token != runToken || !busy || !stressRunning) return;
        runGpuResult = result;
        gpuResultReady = true;
        finishStressIfReady();
    }

    private void onStressCpuDone(int token, GpuEngine.StressResult result) {
        if (destroyed || token != runToken || !busy || !stressRunning) return;
        runCpuResult = result;
        cpuResultReady = true;
        finishStressIfReady();
    }

    private void finishStressIfReady() {
        if (destroyed || !busy || !stressRunning) return;
        if ((gpuActive(runMode) && !gpuResultReady) || (cpuActive(runMode) && !cpuResultReady)) return;
        busy = false;
        stressRunning = false;
        releasePerformanceRequestAsync();
        cancel.set(false);
        ui.removeCallbacks(stressUpdater);
        GpuEngine.StressResult gpu = gpuActive(runMode) ? runGpuResult : null;
        GpuEngine.StressResult cpu = cpuActive(runMode) ? runCpuResult : null;
        boolean gpuData = gpu != null && !gpu.samples.isEmpty();
        boolean cpuData = cpu != null && !cpu.samples.isEmpty();
        if (!gpuData && !cpuData) {
            runArchive = null;
            setPill(stressStatus, "已停止", 0xfff4ead8, 0xff856226);
            stressStatusLine.setText("没有采集到有效样本，本次不留下成绩。");
            dial.setAccent(ORANGE);
            dial.setState(0, "待命", runMode == MODE_DUAL ? "双烤" : runMode == MODE_CPU ? "CPU 浮点" : "GPU 算力");
            showIdleHero();
            updateControls();
            return;
        }
        liveStress.clear();
        if (gpu != null) liveStress.addAll(gpu.samples);
        liveCpuStress.clear();
        if (cpu != null) liveCpuStress.addAll(cpu.samples);
        long durationMs = Math.max(gpu == null ? 0 : gpu.durationMs, cpu == null ? 0 : cpu.durationMs);
        boolean cancelled = (gpu != null && gpu.cancelled) || (cpu != null && cpu.cancelled);
        boolean endless = stressDurationMs == 0;
        if (gpu != null) stressChart.setSamples(liveStress,
                stressDurationMs > 0 ? stressDurationMs : Math.max(1000L, gpu.durationMs), gpu.durationMs);
        if (cpu != null) stressCpuChart.setSamples(liveCpuStress,
                stressDurationMs > 0 ? stressDurationMs : Math.max(1000L, cpu.durationMs), cpu.durationMs);
        if (stressDurationMs > 0) stressProgress.setProgress(cancelled
                ? Math.min(1000, (int) (durationMs * 1000.0 / stressDurationMs)) : 1000);
        else stressProgress.setProgress(0);
        if (gpuData) {
            stressCurrent.setText(fmt0(gpu.samples.get(gpu.samples.size() - 1).gflops));
            stressAverage.setText(fmt0(gpu.averageGflops));
            stressPeak.setText(fmt0(gpu.peakGflops));
        }
        if (cpuData) {
            stressCpuCurrent.setText(fmt0(cpu.samples.get(cpu.samples.size() - 1).gflops));
            stressCpuAverage.setText(fmt0(cpu.averageGflops));
            stressCpuPeak.setText(fmt0(cpu.peakGflops));
        }
        updateStressTempDisplay();
        GpuEngine.StressResult primary = runMode == MODE_CPU || !gpuData ? cpu : gpu;
        String primaryName = runMode == MODE_CPU || !gpuData ? "CPU" : "GPU";
        heroNumber.setText(fmt0(primary.averageGflops));
        heroNumber.setTextSize(65);
        heroUnit.setText("GFLOPS");
        String kind = runMode == MODE_DUAL ? "CPU + GPU 双烤"
                : runMode == MODE_CPU ? "CPU 浮点专项" : "GPU 算力专项";
        heroLabel.setText(kind + (primaryName.equals("CPU") && runMode == MODE_DUAL ? " · CPU" : "")
                + (cancelled ? (endless ? " · 已停止，平均算力" : " · 已中止，平均算力")
                : " · 平均算力，已完成"));
        if (runMode == MODE_DUAL && gpuData && cpuData) {
            heroSub.setText("GPU 尾段 " + fmt1(gpu.retentionPct) + "% · CPU 尾段 " + fmt1(cpu.retentionPct)
                    + "% · GPU " + shortTemp(runMaxGpu) + " · CPU " + shortTemp(runMaxCpu));
        } else if (runMode == MODE_CPU) {
            heroSub.setText("峰值 " + fmt0(cpu.peakGflops) + " · 尾段保持 " + fmt1(cpu.retentionPct)
                    + "% · 最高 CPU " + temp(runMaxCpu) + " · " + runCpuThreads + " 线程");
        } else {
            heroSub.setText("峰值 " + fmt0(gpu.peakGflops) + " · 尾段保持 " + fmt1(gpu.retentionPct)
                    + "% · 最高 GPU " + temp(runMaxGpu));
        }
        String stoppedLabel = endless && cancelled ? "已手动停止" : "已中止";
        StringBuilder detail = new StringBuilder(cancelled ? stoppedLabel : "已完成");
        if (runMode == MODE_DUAL) {
            detail.append(" · 双烤 · GPU ");
            if (gpuData) detail.append(gpu.modeLabel).append(" 平均 ").append(fmt0(gpu.averageGflops))
                    .append(" / 尾段 ").append(fmt1(gpu.retentionPct)).append("%");
            else detail.append("无有效样本");
            detail.append(" · CPU ").append(runCpuThreads).append(" 线程 ");
            if (cpuData) detail.append(cpu.modeLabel).append(" 平均 ").append(fmt0(cpu.averageGflops))
                    .append(" / 尾段 ").append(fmt1(cpu.retentionPct)).append("%");
            else detail.append("无有效样本");
        } else if (runMode == MODE_CPU) {
            detail.append(" · CPU ").append(runCpuThreads).append(" 线程 · ").append(cpu.modeLabel)
                    .append(" · ").append(cpu.samples.size()).append(" 个采样点 · 平均 ")
                    .append(fmt0(cpu.averageGflops)).append(" GFLOPS");
        } else {
            detail.append(" · ").append(gpu.modeLabel).append(" · ").append(gpu.samples.size())
                    .append(" 个采样点 · 平均 ").append(fmt0(gpu.averageGflops)).append(" GFLOPS");
        }
        stressStatusLine.setText(detail.toString());
        setPill(stressStatus, cancelled ? stoppedLabel : "已完成",
                cancelled ? 0xfff4ead8 : 0xffd9f1e5, cancelled ? 0xff856226 : 0xff0a665b);
        dial.setAccent(cancelled ? ORANGE : GOLD);
        dial.setState(cancelled ? (endless ? 0f : stressProgress.getProgress() / 10f) : 100f,
                cancelled ? "已停" : "完成", runMode == MODE_DUAL ? "双烤" : runMode == MODE_CPU ? "CPU 浮点" : "GPU 算力");
        Record rec = new Record();
        rec.type = "stress";
        rec.time = System.currentTimeMillis();
        rec.durationS = (int) Math.round(durationMs / 1000.0);
        rec.cancelled = cancelled;
        rec.unlimited = endless;
        if (gpuData) {
            rec.average = gpu.averageGflops;
            rec.peak = gpu.peakGflops;
            rec.retention = gpu.retentionPct;
            rec.mode = gpu.modeLabel;
        }
        rec.maxGpuTemp = runMaxGpu;
        rec.maxCpuTemp = runMaxCpu;
        rec.maxDischarge = runMaxDischarge;
        rec.maxCharge = runMaxCharge;
        rec.gpuBurn = gpuActive(runMode);
        rec.cpuBurn = cpuActive(runMode);
        rec.cpuThreads = runCpuThreads;
        if (cpuData) {
            rec.cpuAverage = cpu.averageGflops;
            rec.cpuPeak = cpu.peakGflops;
            rec.cpuRetention = cpu.retentionPct;
            rec.cpuMode = cpu.modeLabel;
        }
        BenchmarkArchive.Data archive = runArchive;
        runArchive = null;
        if (archive != null) {
            if (gpuData) for (GpuEngine.StressSample s : gpu.samples) {
                BenchmarkArchive.GflopsPoint p = new BenchmarkArchive.GflopsPoint();
                p.elapsedMs = s.elapsedMs;
                p.gflops = s.gflops;
                archive.gpu.add(p);
            }
            if (cpuData) for (GpuEngine.StressSample s : cpu.samples) {
                BenchmarkArchive.GflopsPoint p = new BenchmarkArchive.GflopsPoint();
                p.elapsedMs = s.elapsedMs;
                p.gflops = s.gflops;
                archive.cpu.add(p);
            }
            String id = String.valueOf(rec.time);
            try {
                BenchmarkArchive.save(this, id, archive);
                rec.archiveId = id;
            } catch (Throwable t) {
                Log.w(TAG, "Could not save point archive", t);
            }
        }
        addRecord(rec);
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
            ui.postDelayed(this, Math.max(250, hwRefreshMs));
        }
    };

    private Telemetry readTelemetry() {
        Telemetry out = new Telemetry();
        BatteryGauge.Reading battery = BatteryGauge.read(this);
        out.atMs = battery.atMs;
        out.batteryTemp = battery.temperatureC;
        out.batteryPct = battery.percent;
        out.batteryVoltage = battery.voltageV;
        out.plugged = battery.plugged;
        out.batteryStatus = battery.status;
        out.currentMa = battery.currentMa;
        out.netW = battery.netW;
        out.dischargeW = battery.dischargeW;
        out.chargeW = battery.chargeW;
        out.unitCalibrated = battery.unitCalibrated;
        try {
            DisplayManager dm = getSystemService(DisplayManager.class);
            Display display = dm == null ? null : dm.getDisplay(Display.DEFAULT_DISPLAY);
            if (display != null) out.refreshHz = display.getRefreshRate();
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
                    float cpuMaxMhz = -1;
                    java.util.Arrays.fill(out.cpuFreqMhz, -1);
                    float memAvail = -1;
                    float memTotal = -1;
                    long cpuTotal = 0;
                    long cpuIdle = 0;
                    for (String row : raw.split("\n")) {
                        String[] q = row.trim().split("\\s+");
                        if (q.length == 0) continue;
                        try {
                            if (q[0].equals("thermal_status") && q.length >= 2) {
                                out.thermalStatus = Integer.parseInt(q[1]);
                            } else if (q[0].equals("thermal") && q.length >= 3) {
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
                                else if (busy == 0f) gpuLoad = 0f;
                            } else if (q[0].equals("freq") && q.length >= 3) {
                                float mhz = Float.parseFloat(q[2]) / 1000f;
                                if (mhz > cpuMaxMhz) cpuMaxMhz = mhz;
                                int core = Integer.parseInt(q[1]);
                                if (core >= 0 && core < out.cpuFreqMhz.length) out.cpuFreqMhz[core] = mhz;
                            } else if (q[0].equals("cpu") && q.length >= 9) {
                                long total = 0;
                                for (int j = 1; j <= 8; j++) total += Long.parseLong(q[j]);
                                long idle = Long.parseLong(q[4]) + Long.parseLong(q[5]);
                                cpuTotal = total;
                                cpuIdle = idle;
                            } else if (q[0].equals("MemTotal:") && q.length >= 2) {
                                memTotal = Float.parseFloat(q[1]) / 1048576f;
                            } else if (q[0].equals("MemAvailable:") && q.length >= 2) {
                                memAvail = Float.parseFloat(q[1]) / 1048576f;
                            }
                        } catch (Exception ignored) {
                        }
                    }
                    out.gpuTemp = gpuTemp;
                    out.cpuTemp = cpuTemp;
                    out.gpuLoad = gpuLoad;
                    out.cpuMaxMhz = cpuMaxMhz;
                    out.memAvailGiB = memAvail;
                    out.memTotalGiB = memTotal;
                    if (cpuTotal > 0) {
                        if (prevCpuTotal > 0 && cpuTotal > prevCpuTotal) {
                            double load = 100.0 * (1.0 - (cpuIdle - prevCpuIdle)
                                    / (double) (cpuTotal - prevCpuTotal));
                            out.cpuLoad = (float) Math.max(0, Math.min(100, load));
                        }
                        prevCpuTotal = cpuTotal;
                        prevCpuIdle = cpuIdle;
                    }
                    out.hasBridge = sawThermal;
                }
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    private void applyTelemetry(Telemetry t) {
        if (telemetrySource == null) return;
        if (t.atMs > 0) {
            curveCharts[0].add(t.gpuTemp >= 0 ? t.gpuTemp : Float.NaN,
                    t.cpuTemp >= 0 ? t.cpuTemp : Float.NaN);
            curveCharts[1].add(Double.isFinite(t.dischargeW) ? (float) t.dischargeW : Float.NaN,
                    Double.isFinite(t.chargeW) ? (float) t.chargeW : Float.NaN);
            float[] coreSample = new float[8];
            for (int core = 0; core < coreSample.length; core++) {
                coreSample[core] = t.cpuFreqMhz[core] > 0 ? t.cpuFreqMhz[core] : Float.NaN;
            }
            curveCharts[2].add(coreSample);
            curveCharts[3].add(t.gpuLoad >= 0 ? t.gpuLoad : Float.NaN,
                    t.cpuLoad >= 0 ? t.cpuLoad : Float.NaN);
            curveCharts[4].add(t.memAvailGiB >= 0 ? t.memAvailGiB : Float.NaN, Float.NaN);
            curveCharts[5].add(t.batteryTemp >= 0 ? t.batteryTemp : Float.NaN, Float.NaN);
            curveCharts[6].add(t.batteryPct >= 0 ? t.batteryPct : Float.NaN, Float.NaN);
            curveCharts[7].add(Double.isFinite(t.currentMa) ? (float) t.currentMa : Float.NaN,
                    Float.NaN);
        }
        updateHardwareValues(t);
        updateCurveLegends(t);
        if (t.atMs > 0 && t.batteryPct >= 0) {
            String plug = BatteryGauge.plugLabel(t.plugged);
            String state;
            if (t.plugged == 0) state = "电池供电";
            else if (Double.isFinite(t.chargeW) && t.chargeW > BatteryGauge.POWER_EPSILON_W) {
                state = plug + " · 净充电";
            } else if (Double.isFinite(t.dischargeW)
                    && t.dischargeW > BatteryGauge.POWER_EPSILON_W) {
                state = plug + " · 电池净放电";
            } else state = plug + " · 电池近零流";
            String detail=String.format(Locale.US,
                    "电池 %.0f%%  ·  %.2f V  ·  %.1f°C  ·  %s",
                    t.batteryPct, t.batteryVoltage, t.batteryTemp, state);
            android.text.SpannableStringBuilder styled=new android.text.SpannableStringBuilder(detail);
            if(t.batteryTemp>=0f){
                String marker=String.format(Locale.US,"%.1f°C",t.batteryTemp);
                int start=detail.indexOf(marker);
                if(start>=0)styled.setSpan(new android.text.style.ForegroundColorSpan(
                        SignalColors.batteryTemperatureOnDark(t.batteryTemp)),start,start+marker.length(),
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            battDetailVal.setText(styled);
        } else {
            battDetailVal.setText("电池信息等待中…");
        }
        String hint;
        if (!Double.isFinite(t.netW)) {
            hint = "功率暂不可用。";
        } else if (t.plugged != 0) {
            if (Double.isFinite(t.dischargeW) && t.dischargeW > BatteryGauge.POWER_EPSILON_W) {
                hint = "外接电源已接入，但电池仍在净放电；「电池净放电」是充电供给不足时电池承担的缺口，不是整机总功耗。";
            } else if (Double.isFinite(t.chargeW) && t.chargeW > BatteryGauge.POWER_EPSILON_W) {
                hint = "外接电源正在给电池净充电；「电池净充入」是供完整机后进入电池的部分，不是充电器输出或整机功耗。";
            } else {
                hint = "外接供电，电池净电流接近 0：电池侧的净流动不能代表整机功耗。";
            }
        } else {
            hint = "未接外接电源：整机由电池供电，「电池净放电」≈整机即时功耗，此时净充入为 —。";
        }
        hint += " 插电时只能读电池侧净功率；要测整机负载功耗，请拔掉外接电源。";
        hint = "本机 CPU / GPU 等能耗通道均返回 0，无法精确拆分到各部件。" + hint;
        if (t.unitCalibrated) hint = "已校准 MagicOS 的 mA 上报。" + hint;
        powerHintVal.setText(hint);
        telemetrySource.setText(t.atMs == 0 ? "数据等待中…"
                : !t.hasBridge ? "仅电池 · Shizuku 未连接"
                : t.unitCalibrated ? "Shizuku · 已校准" : "Shizuku 遥测");
        telemetrySource.setTextColor(t.hasBridge ? 0xffa9e9d5 : 0xffffc09a);
        updatePerformanceUi();
    }

    private void updateCurveLegends(Telemetry t) {
        curveLegendA[0].setText("GPU " + temp(t.gpuTemp));
        curveLegendB[0].setText("CPU " + temp(t.cpuTemp));
        curveLegendA[1].setText("净放电 "
                + (Double.isFinite(t.dischargeW) ? power(t.dischargeW) : "—"));
        curveLegendB[1].setText("净充入 "
                + (Double.isFinite(t.chargeW) ? power(t.chargeW) : "—"));
        for (int core = 0; core < coreLegends.length; core++) {
            boolean valid = t.cpuFreqMhz[core] > 0;
            coreLegends[core].setText("核" + core + " "
                    + (valid ? String.format(Locale.US, "%.0f", t.cpuFreqMhz[core]) : "—"));
            coreLegends[core].setTextColor(valid ? CORE_COLORS[core] : MUTED);
        }
        curveLegendA[3].setText("GPU " + percent(t.gpuLoad));
        curveLegendB[3].setText("CPU " + percent(t.cpuLoad));
        curveLegendA[4].setText("可用 "
                + (t.memAvailGiB >= 0
                ? String.format(Locale.US, "%.2f GiB", t.memAvailGiB) : "—"));
        curveLegendA[5].setText("电池 " + temp(t.batteryTemp));
        curveLegendA[6].setText("电量 "
                + (t.batteryPct >= 0 ? String.format(Locale.US, "%.0f%%", t.batteryPct) : "—"));
        curveLegendA[7].setText("电流 "
                + (Double.isFinite(t.currentMa)
                ? String.format(Locale.US, "%+.0f mA", t.currentMa) : "—"));
    }

    private void loadHistory() {
        records.clear();
        quickLatestScore = -1;
        String raw = prefs.getString(HISTORY, "[]");
        boolean migrated = false;
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length() && i < 20; i++) {
                JSONObject object = array.optJSONObject(i);
                if (object != null) {
                    Record record = Record.fromJson(object);
                    if ("quick".equals(record.type) && record.score <= 0) {
                        double score = scoreOf(record.fp32, record.half, record.matrix,
                                record.integer, record.bandwidth);
                        if (score > 0) {
                            record.score = score;
                            migrated = true;
                        }
                    }
                    records.add(record);
                    if ("quick".equals(record.type) && record.score > 0) {
                        if (quickLatestScore < 0) quickLatestScore = record.score;
                        if (record.score > quickBestScore) quickBestScore = Math.round(record.score);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        long storedBest = prefs.getLong(BEST_SCORE, -1);
        if (migrated) saveHistory();
        if (quickBestScore > storedBest) prefs.edit().putLong(BEST_SCORE, quickBestScore).commit();
    }

    private void saveHistory() {
        JSONArray array = new JSONArray();
        for (Record record : records) {
            try {
                array.put(record.toJson());
            } catch (Exception ignored) {
            }
        }
        // 成绩刚产生就可能被进程回收：提交到磁盘完成后再离开结果回调。
        prefs.edit().putString(HISTORY, array.toString()).commit();
    }

    private void addRecord(Record record) {
        records.add(0, record);
        while (records.size() > 20) {
            Record dropped = records.remove(records.size() - 1);
            BenchmarkArchive.delete(this, dropped.archiveId);
        }
        saveHistory();
        renderHistory();
    }

    private void renderHistory() {
        if (historyList == null) return;
        historyList.removeAllViews();
        ArrayList<Record> stress = new ArrayList<>();
        for (Record candidate : records) if ("stress".equals(candidate.type)) stress.add(candidate);
        if (stress.isEmpty()) {
            TextView empty = text("还没有烤机档案。完成一次 CPU、GPU 专项或双烤，结果会留在这里。", 12, MUTED, false);
            empty.setLineSpacing(dp(2), 1.15f);
            addM(historyList, empty, -1, -2, 0, 0, 3, 0, 2);
            clearHistory.setVisibility(View.GONE);
            return;
        }
        clearHistory.setVisibility(View.VISIBLE);
        clearHistory.setText("共 " + stress.size() + " 条 · " + (historyExpanded ? "收起 ▴" : "展开 ▾"));
        if (!historyExpanded) return;
        for (int i = 0; i < stress.size(); i++) {
            Record r = stress.get(i);
            LinearLayout item = rowBox();
            item.setBackground(rounded(0xfff4f6ef, 12));
            item.setPadding(dp(12), dp(5), dp(9), dp(5));
            addM(historyList, item, -1, -2, 0, 0, i == 0 ? 4 : 2, 0, 2);
            String when = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                    .format(new Date(r.time));
            String kind = r.cpuBurn && r.gpuBurn ? "双烤" : r.cpuBurn ? "CPU 烤机" : "GPU 烤机";
            TextView title = text(when + " · " + kind + " " + r.durationS + "秒"
                    + (r.cancelled ? " · 已停止" : ""), 13, INK, true);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            add(item, title, 0, -2, 1);
            StringBuilder brief = new StringBuilder();
            if (r.gpuBurn && r.average >= 0) brief.append("GPU均 ").append(fmt0(r.average));
            if (r.cpuBurn && r.cpuAverage >= 0) {
                if (brief.length() > 0) brief.append(" · ");
                brief.append("CPU均 ").append(fmt0(r.cpuAverage));
            }
            if (brief.length() > 0) {
                TextView avg = text(brief.toString(), 11.5f, SOFT, false);
                avg.setSingleLine(true);
                addM(item, avg, -2, -2, 0, 0, 0, 6, 0);
            }
            TextView del = text("×", 19, 0xff9a3f2e, true);
            del.setGravity(Gravity.CENTER);
            del.setBackground(rounded(0xffffe9e0, 12));
            del.setPadding(dp(9), dp(3), dp(9), dp(3));
            del.setContentDescription("删除这条测试档案");
            del.setOnClickListener(v -> {
                int keep = mainScroll == null ? 0 : mainScroll.getScrollY();
                v.postDelayed(() -> confirmDeleteRecord(r, keep), 120);
            });
            addM(item, del, -2, -2, 0, 0, 0, 2, 0);
            item.setOnClickListener(v -> openArchive(r));
        }
        TextView clearAll = text("清空全部测试档案", 12, CORAL, true);
        clearAll.setGravity(Gravity.CENTER);
        clearAll.setPadding(dp(8), dp(6), dp(8), dp(6));
        clearAll.setOnClickListener(v -> confirmClearHistory());
        addM(historyList, clearAll, -2, -2, 0, 0, 5, 0, 0);
    }

    private void openArchive(Record r) {
        try {
            Intent i = new Intent(this, BenchmarkArchiveActivity.class);
            i.putExtra("record", r.toJson().toString());
            i.putExtra("archiveId", r.archiveId == null ? "" : r.archiveId);
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, "无法打开测试档案", Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmDeleteRecord(Record r, int returnScroll) {
        new AlertDialog.Builder(this).setTitle("删除这份测试档案？")
                .setMessage("删除后这份逐点曲线和汇总都会消失，不影响其他档案。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (d, w) -> {
                    int index = records.indexOf(r);
                    if (index >= 0) {
                        records.remove(index);
                        BenchmarkArchive.delete(this, r.archiveId);
                        saveHistory();
                        renderHistory();
                        restoreHistoryScroll(returnScroll);
                    }
                }).show();
    }

    private void restoreHistoryScroll(final int y) {
        if (mainScroll == null) return;
        mainScroll.getViewTreeObserver().addOnGlobalLayoutListener(
                new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                    @Override public void onGlobalLayout() {
                        mainScroll.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                        mainScroll.post(() -> mainScroll.scrollTo(0, Math.max(0, y)));
                    }
                });
    }

    private void confirmClearHistory() {
        if (records.isEmpty()) return;
        new AlertDialog.Builder(this).setTitle("清空测试档案？")
                .setMessage("只会清除算力测试的档案，不影响帧迹原有的监测记录。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清空", (d, w) -> {
                    records.clear();
                    BenchmarkArchive.deleteAll(this);
                    quickLatestScore = -1;
                    quickBestScore = -1;
                    currentQuick = null;
                    prefs.edit().remove(HISTORY).remove(BEST_SCORE).commit();
                    renderQuickScores();
                    renderHistory();
                }).show();
    }

    private static double scoreOf(GpuEngine.QuickResult result) {
        return scoreOf(result.fp32.gflops, result.half.gflops, result.matrix.gflops,
                result.integer.gflops, result.bandwidth.gbPerSec);
    }

    private static double scoreOf(double fp32, double half, double matrix,
                                  double integer, double bandwidth) {
        if (!(Double.isFinite(fp32) && Double.isFinite(half) && Double.isFinite(matrix)
                && Double.isFinite(integer) && Double.isFinite(bandwidth)
                && fp32 > 0 && half > 0 && matrix > 0 && integer > 0 && bandwidth > 0)) {
            return -1;
        }
        double score = 1000.0 * (fp32 / SCORE_FP32 + half / SCORE_HALF
                + matrix / SCORE_MATRIX + integer / SCORE_INTEGER
                + bandwidth / SCORE_BANDWIDTH) / 5.0;
        return Double.isFinite(score) ? Math.round(score) : -1;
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

    private static String shortTemp(double value) {
        return value >= 0 && Double.isFinite(value)
                ? String.format(Locale.US, "%.1f°", value) : "—";
    }

    private static String percent(float value) {
        return value >= 0 && Float.isFinite(value)
                ? String.format(Locale.US, "%.0f%%", value) : "—";
    }

    private static String power(double watts) {
        if (!Double.isFinite(watts) || watts < 0) return "—";
        if (watts < BatteryGauge.POWER_EPSILON_W) return "<0.01 W";
        return String.format(Locale.US, "%.2f W", watts);
    }

    private static String powerSummary(Record record) {
        StringBuilder text = new StringBuilder();
        if (record.maxDischarge >= 0) {
            text.append("电池净放电峰值 ").append(power(record.maxDischarge));
        }
        if (record.maxCharge >= 0.005) {
            if (text.length() > 0) text.append("  ·  ");
            text.append("电池净充入峰值 ").append(power(record.maxCharge));
        }
        return text.toString();
    }

    private static String mmss(long ms) {
        long s = Math.max(0, ms / 1000L);
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }
}
