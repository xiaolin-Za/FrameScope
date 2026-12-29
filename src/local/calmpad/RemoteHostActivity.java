package local.calmpad;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.RouteInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import local.calmpad.remote.RemoteWire;

/**
 * Android-host prototype. It connects to another Android device running FrameScope's
 * installed target agent over USB tethering (or a manually entered reachable address).
 */
public final class RemoteHostActivity extends RefreshActivity {
    private static final int REQ_CSV = 0x2901;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<RemoteWire.Sample> samples = new ArrayList<>();
    private final Object samplesLock = new Object();
    private EditText addressField, pinField;
    private TextView statusText, fpsValue, fpsApp, frameSummary, contextSummary, connectBtn, disconnectBtn, exportBtn, detectBtn;
    private final TextView[] metricValues = new TextView[14];
    private RemoteTrendChartView fpsChart, frameChart, loadChart, tempChart, powerChart;
    private volatile int generation = 0;
    private volatile boolean connected = false;
    private volatile Socket socket;
    private int sampleCount = 0;
    private AdaptiveMetrics metrics;

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private TextView text(String value, float size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(value); v.setTextSize(size); v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setLineSpacing(0, 1.12f);
        return v;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }

    private TextView action(String label, int color, int foreground, View.OnClickListener click) {
        TextView v = text(label, 14, foreground, true);
        v.setGravity(Gravity.CENTER);
        v.setBackground(round(color, 14));
        v.setPadding(dp(14), dp(11), dp(14), dp(11));
        v.setOnClickListener(click);
        return v;
    }

    private void add(LinearLayout parent, View child, int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(topDp);
        parent.addView(child, p);
    }

    private LinearLayout card(int color) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(color, 22));
        c.setPadding(dp(20), dp(16), dp(20), dp(18));
        c.setElevation(dp(1));
        return c;
    }

    private EditText input(String hint, String value, int inputType) {
        EditText e = new EditText(this);
        e.setHint(hint); e.setText(value);
        e.setTextSize(15); e.setTextColor(Main.INK); e.setHintTextColor(AppTheme.tone(0xff83958d,0xffacbfb9));
        e.setInputType(inputType); e.setSingleLine(true);
        e.setPadding(dp(12), dp(9), dp(12), dp(9));
        e.setBackground(round(AppTheme.tone(0xffedf3ef,0xff243834), 12));
        return e;
    }

    @Override protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        metrics=AdaptiveMetrics.of(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Main.BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(root);
        root.setOnApplyWindowInsetsListener((v, in) -> {
            WindowInsets i = in;
            android.graphics.Insets safe = AdaptiveMetrics.insetsOf(i,false);
            v.setPadding(dp(18) + safe.left, dp(12) + safe.top,
                    dp(18) + safe.right, dp(24) + safe.bottom);
            return i;
        });

        TextView back = action("‹ 返回", AppTheme.tone(0xffe1eee7,0xff243834), Main.DARK, v -> finish());
        back.setPadding(dp(14), dp(8), dp(14), dp(8));
        root.addView(back, new LinearLayout.LayoutParams(dp(92), -2));
        add(root, text("远测主机 · Android", 29, Main.INK, true), 10);
        add(root, text("连接另一台手机的帧迹受测端代理  ·  USB 网络共享 / 手动地址", 12, Main.SOFT, false), 4);

        LinearLayout conn = card(Main.WHITE);
        add(conn, text("连接受测端代理", 19, Main.INK, true), 0);
        statusText = text("未连接。先在受测端手机启动帧迹代理，再填入显示的目标地址和配对码。", 13, Main.SOFT, false);
        add(conn, statusText, 8);
        add(conn, text("目标地址:端口", 11, AppTheme.tone(0xff72867e,0xffacbfb9), true), 14);
        addressField = input("例如 192.168.42.129:29876", detectedAddress(), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        add(conn, addressField, 4);
        detectBtn = action("自动检测 USB 网关地址", AppTheme.tone(0xffe2efe9,0xff204e43), Main.DARK, v -> {
            addressField.setText(detectAddress(true));
            Toast.makeText(this, "已重新检测网络网关地址", Toast.LENGTH_SHORT).show();
        });
        add(conn, detectBtn, 7);
        add(conn, text("受测端本次配对码（6 位数字）", 11, AppTheme.tone(0xff72867e,0xffacbfb9), true), 13);
        pinField = input("输入受测端显示的配对码", "", InputType.TYPE_CLASS_NUMBER);
        pinField.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        add(conn, pinField, 4);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        connectBtn = action("连接", Main.DARK, 0xffffffff, v -> connect());
        disconnectBtn = action("断开", AppTheme.tone(0xffe5eee9,0xff243834), Main.DARK, v -> disconnect("已断开 · 保留已收到的样本"));
        exportBtn = action("导出 CSV", AppTheme.tone(0xffdbe9f8,0xff263d50), Main.INK, v -> exportCsv());
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, -2, 1); a1.rightMargin = dp(5);
        actions.addView(connectBtn, a1);
        actions.addView(disconnectBtn, new LinearLayout.LayoutParams(0, -2, 1));
        add(conn, actions, 15);
        add(conn, exportBtn, 8);
        add(root, conn, 16);

        LinearLayout help = card(AppTheme.tone(0xfff7f9f4,0xff101918));
        add(help, text("连接步骤", 15, Main.INK, true), 0);
        add(help, text("1. 受测手机安装带 USB 远测的帧迹测试版，启动 Shizuku 并打开 功能 → 跨设备远测 → USB 远测 → 启动代理。\n"
                + "2. 用支持 OTG 的 USB 线连接本机（主机）和受测手机；在受测手机打开「USB 网络共享」（部分机型叫 USB 网络共享/以太网共享）。\n"
                + "3. 本机出现 USB 以太网后，点「自动检测」获取网关地址；默认端口 29876。\n"
                + "4. 输入受测端页面显示的六位配对码，点「连接」。", 12.5f, Main.SOFT, false), 7);

        LinearLayout hero = card(0xff0b302a);
        add(hero, text("实时 FPS · 来自受测端帧迹代理", 11, 0xffa6cfc1, false), 0);
        fpsValue = text("—", 60, Main.MINT, true);
        fpsValue.setIncludeFontPadding(false);
        add(hero, fpsValue, 5);
        fpsApp = text("等待连接", 12, 0xffb6d7cc, false);
        add(hero, fpsApp, 6);
        frameSummary = text("平均帧时 —   ·   P95 —   ·   P99 —   ·   — 帧", 13, AppTheme.tone(0xffe0f3eb,0xff204e43), false);
        add(hero, frameSummary, 10);
        contextSummary = text("当前状态 · 等待受测端样本", 12, 0xffb6d7cc, false);
        contextSummary.setTextIsSelectable(true);
        add(hero, contextSummary, 8);
        add(root, hero, 14);

        fpsChart = new RemoteTrendChartView(this, "FPS / 1% Low · 最近 120 秒", 120, 0, Float.NaN);
        fpsChart.addSeries("FPS", 0xff6fe3bd);
        fpsChart.addSeries("1% Low", 0xfff3d879);
        frameChart = new RemoteTrendChartView(this, "帧时间 ms", 120, 0, Float.NaN);
        frameChart.addSeries("平均", 0xff72b9ff);
        frameChart.addSeries("P95", 0xfff3d879);
        frameChart.addSeries("P99", 0xffff8089);
        loadChart = new RemoteTrendChartView(this, "CPU / GPU 负载 %", 120, 0, 100);
        loadChart.addSeries("CPU", 0xff6fe3bd);
        loadChart.addSeries("GPU", 0xff72b9ff);
        tempChart = new RemoteTrendChartView(this, "温度 ℃", 120, 20, 105);
        tempChart.addSeries("CPU", 0xffffb45f);
        tempChart.addSeries("GPU", 0xffff8089);
        tempChart.addSeries("电池", 0xfff3d879);
        powerChart = new RemoteTrendChartView(this, "电池端净功率 W", 120, Float.NaN, Float.NaN);
        powerChart.addSeries("功率", 0xffffb45f);

        LinearLayout toggles = card(AppTheme.tone(0xfff7f9f4,0xff101918));
        add(toggles, text("图表显示 · 自定义", 15, Main.INK, true), 0);
        SharedPreferences prefs = getSharedPreferences("remote_host", MODE_PRIVATE);
        String[] toggleKeys = {"chart_fps", "chart_frame", "chart_load", "chart_temp", "chart_power"};
        String[] toggleNames = {"FPS / 1% Low", "帧时间（平均 / P95 / P99）", "CPU / GPU 负载", "温度（CPU / GPU / 电池）", "电池端净功率"};
        RemoteTrendChartView[] charts = {fpsChart, frameChart, loadChart, tempChart, powerChart};
        for (int i = 0; i < charts.length; i++) {
            final RemoteTrendChartView view = charts[i];
            CheckBox cb = new CheckBox(this);
            cb.setText(toggleNames[i]);
            cb.setTextSize(13.5f);
            cb.setTextColor(Main.INK);
            cb.setPadding(dp(2), dp(4), dp(2), dp(4));
            boolean on = prefs.getBoolean(toggleKeys[i], true);
            cb.setChecked(on);
            view.setVisibility(on ? View.VISIBLE : View.GONE);
            final String key = toggleKeys[i];
            cb.setOnCheckedChangeListener((button, checked) -> {
                prefs.edit().putBoolean(key, checked).apply();
                view.setVisibility(checked ? View.VISIBLE : View.GONE);
            });
            toggles.addView(cb);
        }
        String[] titles = {"1% Low FPS", "帧抖动 ms", "CPU 负载", "GPU 负载", "电池净功率",
                "可用内存", "CPU 温度", "GPU 温度", "电池温度", "电量", "最高核心频率", "帧数",
                "前台应用内存", "后台应用进程"};
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        int screen = metrics.widthDp;
        int cols = screen >= 720 ? 5 : screen >= 420 ? 3 : 2;
        for (int i = 0; i < titles.length; i += cols) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = 0; j < cols; j++) {
                int index = i + j;
                LinearLayout tile = card(Main.WHITE);
                tile.setPadding(dp(11), dp(11), dp(8), dp(11));
                if (index < titles.length) {
                    tile.addView(text(titles[index], 10.5f, AppTheme.tone(0xff72867e,0xffacbfb9), true));
                    TextView val = text("—", 21, Main.INK, true);
                    val.setIncludeFontPadding(false);
                    tile.addView(val);
                    metricValues[index] = val;
                } else tile.setAlpha(0f);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
                if (j > 0) p.leftMargin = dp(7);
                if (i > 0) p.topMargin = dp(7);
                row.addView(tile, p);
            }
            grid.addView(row);
        }
        add(root, grid, 10);
        add(root, toggles, 11);
        addChart(root, fpsChart);
        addChart(root, frameChart);
        addChart(root, loadChart);
        addChart(root, tempChart);
        addChart(root, powerChart);
        add(root, text("1% Low = 1000 / P99 帧时，是当前采样窗口的近似；帧抖动为窗口内帧间隔标准差 σ。"
                + "功耗为整机电池端净功率 W（带符号，非 CPU/GPU 分项）。不可用值显示 —，CSV 中为空。"
                + "安卓主机只连接已安装帧迹代理的受测端；无安装 ADB 直采目前仅在 Windows 主机可用。", 11.5f, Main.SOFT, false), 10);
        add(root, help, 12);
        setContentView(scroll);
        refreshButtons();
    }

    private void addChart(LinearLayout root, RemoteTrendChartView view) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(195));
        p.topMargin = dp(11);
        root.addView(view, p);
    }

    private String detectedAddress() { return detectAddress(false); }

    /** USB tethering makes the target the IPv4 gateway on its USB/Ethernet network. */
    private String detectAddress(boolean verbose) {
        String fallback = "192.168.42.129:" + RemoteWire.PORT;
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm != null) {
                for (Network n : cm.getAllNetworks()) {
                    LinkProperties lp = cm.getLinkProperties(n);
                    if (lp == null) continue;
                    String iface = lp.getInterfaceName() == null ? "" : lp.getInterfaceName().toLowerCase(Locale.ROOT);
                    if (iface.startsWith("wlan") || iface.startsWith("rmnet") || iface.startsWith("ccmni") || iface.startsWith("dummy")) continue;
                    for (RouteInfo r : lp.getRoutes()) {
                        if (!r.isDefaultRoute()) continue;
                        InetAddress gw = r.getGateway();
                        if (gw instanceof Inet4Address && !gw.isLoopbackAddress() && !gw.isAnyLocalAddress())
                            return gw.getHostAddress() + ":" + RemoteWire.PORT;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return fallback;
    }

    private void connect() {
        String addr = addressField.getText().toString().trim();
        String pin = pinField.getText().toString().trim();
        if (!pin.matches("\\d{6}")) {
            Toast.makeText(this, "请输入受测端显示的 6 位数字配对码", Toast.LENGTH_SHORT).show();
            return;
        }
        int colon = addr.lastIndexOf(':');
        String host = colon > 0 ? addr.substring(0, colon).trim() : addr;
        int port;
        try { port = colon > 0 ? Integer.parseInt(addr.substring(colon + 1).trim()) : RemoteWire.PORT; }
        catch (Exception e) { port = -1; }
        if (host.isEmpty() || port < 1 || port > 65535) {
            Toast.makeText(this, "地址应为 主机IP:端口，例如 192.168.42.129:29876", Toast.LENGTH_LONG).show();
            return;
        }
        disconnectSilently();
        synchronized (samplesLock) { samples.clear(); }
        sampleCount = 0;
        resetMetrics();
        final int gen = ++generation;
        connected = false;
        refreshButtons();
        statusText.setText("正在连接 " + host + ":" + port + " …");
        statusText.setTextColor(Main.SOFT);
        final String hostFinal = host;
        final int portFinal = port;
        final String pinFinal = pin;
        new Thread(() -> runConnection(gen, hostFinal, portFinal, pinFinal), "framescope-android-host-client").start();
    }

    private void runConnection(int gen, String host, int port, String pin) {
        Socket s = null;
        try {
            s = new Socket();
            socket = s;
            s.connect(new InetSocketAddress(host, port), 5500);
            s.setSoTimeout(6500);
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            BufferedWriter out = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.UTF_8));
            out.write(RemoteWire.hello(pin)); out.flush();
            String reply = in.readLine();
            if (!("OK " + RemoteWire.VERSION).equals(reply))
                throw new java.io.IOException("配对码不正确，或受测端代理拒绝了连接");
            s.setSoTimeout(0);
            if (gen != generation) return;
            ui.post(() -> { if (gen == generation) { connected = true; refreshButtons(); statusText.setTextColor(AppTheme.tone(0xff0b7467,0xff8debcc)); statusText.setText("● 已连接，等待受测端样本…"); } });
            String line;
            while (gen == generation && (line = in.readLine()) != null) {
                if (!RemoteWire.isSample(line)) continue;
                RemoteWire.Sample sample = RemoteWire.decodeSample(line);
                synchronized (samplesLock) { samples.add(sample); }
                ui.post(() -> { if (gen == generation) accept(sample); });
            }
            if (gen == generation) ui.post(() -> lost("受测端已断开 · 保留已收到的样本"));
        } catch (Throwable e) {
            if (gen == generation) {
                String msg = e.getMessage(); if (msg == null || msg.isEmpty()) msg = e.getClass().getSimpleName();
                final String fmsg = msg;
                ui.post(() -> lost("连接失败：" + fmsg));
            }
        } finally {
            try { if (s != null) s.close(); } catch (Throwable ignored) {}
            if (socket == s) socket = null;
        }
    }

    private void accept(RemoteWire.Sample s) {
        sampleCount++;
        fpsValue.setText(Double.isFinite(s.fps) ? String.format(Locale.US, "%.1f", s.fps) : "—");
        fpsValue.setTextColor(Double.isFinite(s.fps) && s.fps < 30 ? 0xffa95838 : Main.MINT);
        fpsApp.setText(s.app.isEmpty() ? "前台：—" : "前台：" + s.app);
        frameSummary.setText("平均帧时 " + num(s.frameMs, 2) + " ms   ·   P95 " + num(s.p95Ms, 2)
                + " ms   ·   P99 " + num(s.p99Ms, 2) + " ms   ·   " + s.frames + " 帧");
        metricValues[0].setText(num(s.low1Fps, 1));
        metricValues[1].setText(num(s.jitterMs, 2));
        metricValues[2].setText(num(s.cpuPct, 1) + "%");
        metricValues[3].setText(num(s.gpuPct, 1) + "%");
        metricValues[4].setText(num(s.powerW, 2) + " W");
        metricValues[5].setText(num(s.availableGiB, 2) + " GB");
        metricValues[6].setText(num(s.cpuTempC, 1) + " °C");
        metricValues[7].setText(num(s.gpuTempC, 1) + " °C");
        metricValues[8].setText(num(s.batteryTempC, 1) + " °C");
        metricValues[9].setText(num(s.batteryPct, 0) + "%");
        metricValues[10].setText(num(s.maxCpuMHz, 0) + " MHz");
        metricValues[11].setText(String.valueOf(s.frames));
        metricValues[12].setText(num(s.appRssMiB, 1) + " MB");
        metricValues[13].setText(String.valueOf(s.backgroundProcesses));
        String powerState = s.powerState == null || s.powerState.isEmpty() ? "电源状态未知" : s.powerState;
        String top = s.backgroundTop == null || s.backgroundTop.isEmpty() ? "—" : s.backgroundTop;
        contextSummary.setText("当前状态 · " + powerState + "   ·   前台 " + (s.app.isEmpty() ? "—" : s.app)
                + "   RSS " + num(s.appRssMiB, 1) + " MB   ·   后台 " + s.backgroundProcesses
                + " 个应用进程\n后台占用前列：" + top);
        fpsChart.addValues((float) s.fps, (float) s.low1Fps);
        frameChart.addValues((float) s.frameMs, (float) s.p95Ms, (float) s.p99Ms);
        loadChart.addValues((float) s.cpuPct, (float) s.gpuPct);
        tempChart.addValues((float) s.cpuTempC, (float) s.gpuTempC, (float) s.batteryTempC);
        powerChart.addValues((float) s.powerW);
        if (!exportBtn.isEnabled()) exportBtn.setEnabled(true);
        exportBtn.setAlpha(1f);
        long sec = s.elapsedMs / 1000;
        statusText.setText(String.format(Locale.US, "● 已连接  %02d:%02d  ·  %d 个样本", sec / 60, sec % 60, sampleCount));
        statusText.setTextColor(AppTheme.tone(0xff0b7467,0xff8debcc));
    }

    private static String num(double value, int digits) {
        return Double.isFinite(value) ? String.format(Locale.US, "%." + digits + "f", value) : "—";
    }

    private void resetMetrics() {
        fpsValue.setText("—"); fpsValue.setTextColor(Main.MINT); fpsApp.setText("等待连接");
        frameSummary.setText("平均帧时 —   ·   P95 —   ·   P99 —   ·   — 帧");
        for (TextView v : metricValues) if (v != null) v.setText("—");
        contextSummary.setText("当前状态 · 等待受测端样本");
        fpsChart.clear(); frameChart.clear(); loadChart.clear(); tempChart.clear(); powerChart.clear();
    }

    private void lost(String message) {
        connected = false;
        refreshButtons();
        statusText.setText(message); statusText.setTextColor(0xffa95838);
    }

    private void disconnect(String message) {
        disconnectSilently();
        connected = false;
        refreshButtons();
        statusText.setText(message); statusText.setTextColor(0xffa95838);
    }

    private void disconnectSilently() {
        generation++;
        connected = false;
        Socket s = socket; socket = null;
        try { if (s != null) s.close(); } catch (Throwable ignored) {}
    }

    private void refreshButtons() {
        boolean run = connected || socket != null;
        connectBtn.setEnabled(!run); connectBtn.setAlpha(run ? 0.45f : 1f);
        disconnectBtn.setEnabled(run); disconnectBtn.setAlpha(run ? 1f : 0.45f);
        addressField.setEnabled(!run); pinField.setEnabled(!run); detectBtn.setEnabled(!run);
        boolean hasSamples;
        synchronized (samplesLock) { hasSamples = !samples.isEmpty(); }
        exportBtn.setEnabled(hasSamples); exportBtn.setAlpha(hasSamples ? 1f : 0.45f);
    }

    private void exportCsv() {
        synchronized (samplesLock) {
            if (samples.isEmpty()) { Toast.makeText(this, "还没有可导出的样本", Toast.LENGTH_SHORT).show(); return; }
        }
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/csv");
        i.putExtra(Intent.EXTRA_TITLE, "framescope-remote-"
                + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date()) + ".csv");
        startActivityForResult(i, REQ_CSV);
    }

    private String csv() {
        synchronized (samplesLock) {
            StringBuilder b = new StringBuilder();
            b.append("elapsed_ms,epoch_ms,app,layer,fps,frame_avg_ms,frame_p95_ms,frame_p99_ms,low1_fps,frame_jitter_ms,frames,cpu_pct,gpu_pct,available_GB,cpu_C,gpu_C,battery_C,battery_pct,max_cpu_MHz,power_W,app_rss_MB,background_processes,background_top,power_state\r\n");
            for (RemoteWire.Sample s : samples) {
                b.append(s.elapsedMs).append(',').append(s.epochMs).append(',').append(csvText(s.app)).append(',')
                        .append(csvText(s.layer)).append(',').append(csvNum(s.fps)).append(',').append(csvNum(s.frameMs))
                        .append(',').append(csvNum(s.p95Ms)).append(',').append(csvNum(s.p99Ms)).append(',')
                        .append(csvNum(s.low1Fps)).append(',').append(csvNum(s.jitterMs)).append(',').append(s.frames)
                        .append(',').append(csvNum(s.cpuPct)).append(',').append(csvNum(s.gpuPct)).append(',')
                        .append(csvNum(s.availableGiB)).append(',').append(csvNum(s.cpuTempC)).append(',')
                        .append(csvNum(s.gpuTempC)).append(',').append(csvNum(s.batteryTempC)).append(',')
                        .append(csvNum(s.batteryPct)).append(',').append(csvNum(s.maxCpuMHz)).append(',')
                        .append(csvNum(s.powerW)).append(',').append(csvNum(s.appRssMiB)).append(',')
                        .append(s.backgroundProcesses).append(',').append(csvText(s.backgroundTop)).append(',')
                        .append(csvText(s.powerState)).append("\r\n");
            }
            return b.toString();
        }
    }

    private static String csvText(String s) {
        if (s == null) return "";
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r"))
            return "\"" + s.replace("\"", "\"\"") + "\"";
        return s;
    }

    private static String csvNum(double value) {
        return Double.isFinite(value) ? String.format(Locale.US, "%.3f", value) : "";
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_CSV || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
            if (out == null) throw new java.io.IOException("无法打开输出文件");
            out.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
            out.write(csv().getBytes(StandardCharsets.UTF_8));
            out.flush();
            Toast.makeText(this, "CSV 已导出（含前台应用名，请按需脱敏）", Toast.LENGTH_LONG).show();
        } catch (Throwable e) {
            Toast.makeText(this, "导出失败：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override public void onBackPressed() {
        generation++;
        Socket s = socket; socket = null;
        try { if (s != null) s.close(); } catch (Throwable ignored) {}
        super.onBackPressed();
    }
}
