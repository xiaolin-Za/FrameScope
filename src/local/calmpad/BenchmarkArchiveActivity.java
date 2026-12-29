package local.calmpad;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Saved stress-run archive with full point-by-point curves and a scrubbable cursor. */
public final class BenchmarkArchiveActivity extends RefreshActivity {
    static int BG,INK,SOFT;
    static int MUTED,WHITE,MINT;
 static int ORANGE,TEAL,GOLD,BLUE;
    private static final int[] CORE_INK = {
            0xff1e88b3, AppTheme.tone(0xff148f78,0xff8debcc), 0xff658500, 0xffb0800c,
            0xffc85b24, 0xffbf3d6b, 0xff7654b5, 0xff3f67b5
    };
    private float density;

    private int dp(float v) { return Math.round(v * density); }
    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.TOP);
        return l;
    }
    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    private TextView text(String value, float size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER_VERTICAL);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
    private void add(LinearLayout parent, View child, int width, int height, float weight, int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, height, weight);
        lp.topMargin = dp(top);
        parent.addView(child, lp);
    }
    private LinearLayout card() {
        LinearLayout c = column();
        c.setBackgroundColor(WHITE);
        c.setPadding(dp(19), dp(16), dp(19), dp(17));
        return c;
    }
    private LinearLayout.LayoutParams cardParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        return lp;
    }
    private String num(JSONObject o, String key) {
        double v = o.optDouble(key, -1);
        return Double.isFinite(v) && v >= 0 ? String.format(Locale.US, v >= 100 ? "%.0f" : "%.1f", v) : "—";
    }
    private void metric(LinearLayout parent, String label, String value) {
        LinearLayout c = column();
        c.setBackgroundColor(MINT);
        c.setPadding(dp(10), dp(8), dp(10), dp(8));
        add(c, text(label, 11, SOFT, false), -1, -2, 0, 0);
        add(c, text(value, 17, INK, true), -1, -2, 0, 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.rightMargin = dp(6);
        lp.topMargin = dp(5);
        parent.addView(c, lp);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        density = getResources().getDisplayMetrics().density;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        JSONObject summary;
        try { summary = new JSONObject(getIntent().getStringExtra("record")); }
        catch (Exception e) { finish(); return; }
        String archiveId = getIntent().getStringExtra("archiveId");
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(true);
        LinearLayout page = column();
        int pad = dp(22);
        scroll.setPadding(pad, dp(14), pad, dp(24));
        scroll.addView(page);
        setContentView(scroll);

        LinearLayout top = card();
        LinearLayout actions = row();
        TextView back = text("‹ 返回测试档案", 13, INK, true);
        back.setGravity(Gravity.CENTER);
        back.setBackgroundColor(MINT);
        back.setPadding(dp(15), dp(10), dp(15), dp(10));
        back.setOnClickListener(v -> finish());
        add(actions, back, -2, -2, 0, 0);
        add(top, actions, -1, -2, 0, 0);
        long time = summary.optLong("time", 0L);
        boolean gpuBurn = summary.optBoolean("gpuBurn", true);
        boolean cpuBurn = summary.optBoolean("cpuBurn", false);
        int durationS = summary.optInt("durationS", 0);
        boolean cancelled = summary.optBoolean("cancelled", false);
        boolean unlimited = summary.optBoolean("unlimited", false);
        String kind = gpuBurn && cpuBurn ? "CPU + GPU 双烤" : cpuBurn ? "CPU 浮点专项" : "GPU 算力专项";
        add(top, text("测试档案 · " + kind, 23, INK, true), -1, -2, 0, 12);
        String when = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date(time));
        String state = cancelled ? (unlimited ? "已手动停止" : "已中止") : "已完成";
        add(top, text(when + "  ·  " + durationS + " 秒  ·  " + state + (unlimited ? "  ·  永续" : ""), 13, SOFT, false), -1, -2, 0, 5);
        String modeGpu = summary.optString("mode", "");
        String modeCpu = summary.optString("cpuMode", "");
        String[] labels = {"GPU 平均 GFLOPS", "GPU 峰值 GFLOPS", "GPU 尾段保持", "CPU 平均 GFLOPS",
                "CPU 峰值 GFLOPS", "CPU 尾段保持", "最高 GPU 温度", "最高 CPU 温度", "最高电池净放电", "最高电池净充入"};
        String[] values = {num(summary, "average"), num(summary, "peak"), num(summary, "retention") + "%",
                num(summary, "cpuAverage"), num(summary, "cpuPeak"), num(summary, "cpuRetention") + "%",
                num(summary, "maxGpuTemp") + " °C", num(summary, "maxCpuTemp") + " °C",
                num(summary, "maxDischarge") + " W", num(summary, "maxCharge") + " W"};
        for (int base = 0; base < labels.length; base += 5) {
            LinearLayout metrics = row();
            for (int i = base; i < base + 5; i++) metric(metrics, labels[i], values[i]);
            add(top, metrics, -1, -2, 0, 3);
        }
        String modes = "";
        if (!modeGpu.isEmpty()) modes += "GPU 配置  " + modeGpu + "\n";
        if (!modeCpu.isEmpty()) modes += "CPU 配置  " + modeCpu + "  ·  " + summary.optInt("cpuThreads", 0) + " 线程";
        if (!modes.trim().isEmpty()) add(top, text(modes, 12, SOFT, false), -1, -2, 0, 7);
        page.addView(top, cardParams());

        BenchmarkArchive.Data data = BenchmarkArchive.load(this, archiveId);
        if (data.gpu.isEmpty() && data.cpu.isEmpty() && data.hardware.isEmpty()) {
            LinearLayout old = card();
            add(old, text("这份旧档案只保存了汇总数据", 18, INK, true), -1, -2, 0, 0);
            add(old, text("旧版本没有保存逐点曲线；新的烤机会同时保存每个 GFLOPS 采样和温度、功率、频率、负载等遥测点。", 13, SOFT, false), -1, -2, 0, 6);
            page.addView(old, cardParams());
            return;
        }
        if (!data.gpu.isEmpty()) {
            LinearLayout c = card();
            add(c, text("GPU 算力  /  GFLOPS", 18, INK, true), -1, -2, 0, 0);
            ArchiveChartView chart = new ArchiveChartView(this, "GFLOPS");
            chart.addSeries("GPU", ORANGE, gflopsTimes(data.gpu), gflopsValues(data.gpu));
            add(c, chart, -1, dp(225), 0, 8);
            page.addView(c, cardParams());
        }
        if (!data.cpu.isEmpty()) {
            LinearLayout c = card();
            add(c, text("CPU 算力  /  GFLOPS", 18, INK, true), -1, -2, 0, 0);
            ArchiveChartView chart = new ArchiveChartView(this, "GFLOPS");
            chart.addSeries("CPU", TEAL, gflopsTimes(data.cpu), gflopsValues(data.cpu));
            add(c, chart, -1, dp(225), 0, 8);
            page.addView(c, cardParams());
        }
        if (!data.hardware.isEmpty()) {
            LinearLayout h = card();
            add(h, text("逐点遥测", 20, INK, true), -1, -2, 0, 0);
            add(h, text("以下曲线按实际遥测采样保存；点按或拖动任一曲线，光标和读数会显示该时刻的原始点。", 13, SOFT, false), -1, -2, 0, 5);
            page.addView(h, cardParams());
            addHardwareChart(page, data.hardware, "温度  /  °C", "°C",
                    new int[]{1, 2, 3}, new String[]{"GPU", "CPU", "电池"}, new int[]{ORANGE, BLUE, GOLD});
            addHardwareChart(page, data.hardware, "电池净功率（+净充入 / −净放电） / W", "W",
                    new int[]{4}, new String[]{"电池净功率"}, new int[]{ORANGE});
            addHardwareChart(page, data.hardware, "负载  /  %", "%",
                    new int[]{9, 10}, new String[]{"GPU", "CPU"}, new int[]{ORANGE, TEAL});
            if (hasPerCoreFrequencies(data.hardware)) {
                int[] coreFields = new int[8];
                String[] coreNames = new String[8];
                for (int core = 0; core < 8; core++) {
                    coreFields[core] = 13 + core;
                    coreNames[core] = "核心" + core;
                }
                addHardwareChart(page, data.hardware, "CPU 各核频率（核心 0–7） / MHz", "MHz",
                        coreFields, coreNames, CORE_INK);
            } else {
                // Version 1/2 point files only have the old all-core maximum.
                addHardwareChart(page, data.hardware, "CPU 最高频率（旧档案） / MHz", "MHz",
                        new int[]{8}, new String[]{"最高"}, new int[]{BLUE});
            }
            addHardwareChart(page, data.hardware, "电池电量  /  %", "%",
                    new int[]{5}, new String[]{"电量"}, new int[]{TEAL});
            addHardwareChart(page, data.hardware, "电池电压  /  V", "V",
                    new int[]{6}, new String[]{"电压"}, new int[]{GOLD});
            addHardwareChart(page, data.hardware, "充放电电流  /  mA", "mA",
                    new int[]{7}, new String[]{"电流"}, new int[]{BLUE});
            addHardwareChart(page, data.hardware, "可用内存  /  GB", "GB",
                    new int[]{11}, new String[]{"可用内存"}, new int[]{TEAL});
        }
    }

    private long[] gflopsTimes(List<BenchmarkArchive.GflopsPoint> points) {
        long[] out = new long[points.size()];
        for (int i = 0; i < out.length; i++) out[i] = points.get(i).elapsedMs;
        return out;
    }
    private float[] gflopsValues(List<BenchmarkArchive.GflopsPoint> points) {
        float[] out = new float[points.size()];
        for (int i = 0; i < out.length; i++) out[i] = (float) points.get(i).gflops;
        return out;
    }
    private float hardwareValue(BenchmarkArchive.HardwarePoint p, int field) {
        if (field >= 13 && field <= 20) return p.cpuCoreMhz[field - 13];
        switch (field) {
            case 1: return p.gpuTemp;
            case 2: return p.cpuTemp;
            case 3: return p.batteryTemp;
            case 4: return p.batteryW;
            case 5: return p.batteryPct;
            case 6: return p.batteryVoltage;
            case 7: return p.currentMa;
            case 8: return p.cpuMaxMhz;
            case 9: return p.gpuLoad;
            case 10: return p.cpuLoad;
            case 11: return p.memAvailableGiB;
            default: return Float.NaN;
        }
    }

    private boolean hasPerCoreFrequencies(List<BenchmarkArchive.HardwarePoint> points) {
        for (BenchmarkArchive.HardwarePoint p : points) {
            for (float mhz : p.cpuCoreMhz) if (Float.isFinite(mhz)) return true;
        }
        return false;
    }
    private void addHardwareChart(LinearLayout page, List<BenchmarkArchive.HardwarePoint> points,
                                  String title, String unit, int[] fields, String[] names, int[] colors) {
        LinearLayout c = card();
        add(c, text(title, 18, INK, true), -1, -2, 0, 0);
        ArchiveChartView chart = new ArchiveChartView(this, unit);
        for (int s = 0; s < fields.length; s++) {
            int count = 0;
            for (BenchmarkArchive.HardwarePoint p : points) if (Float.isFinite(hardwareValue(p, fields[s]))) count++;
            long[] times = new long[count];
            float[] values = new float[count];
            int i = 0;
            for (BenchmarkArchive.HardwarePoint p : points) {
                float v = hardwareValue(p, fields[s]);
                if (!Float.isFinite(v)) continue;
                times[i] = p.elapsedMs;
                values[i] = v;
                i++;
            }
            chart.addSeries(names[s], colors[s], times, values);
        }
        add(c, chart, -1, dp(218), 0, 7);
        page.addView(c, cardParams());
    }

 static void refreshPalette(){
  ORANGE = 0xffef7547;
  TEAL = AppTheme.tone(0xff008b78,0xff8debcc);
  GOLD = 0xffb98514;
  BLUE = 0xff3975ac;
  BG = AppTheme.tone(0xfff3f0e7,0xff101918);
  INK = AppTheme.tone(0xff173f37,0xffe9f6f2);
  SOFT = AppTheme.tone(0xff526c63,0xffacbfb9);
  MUTED = AppTheme.tone(0xff7c9187,0xffacbfb9);
  WHITE = AppTheme.tone(0xfffefdf8,0xff1b2827);
  MINT = AppTheme.tone(0xffd1eee1,0xff204e43);
 }
}
