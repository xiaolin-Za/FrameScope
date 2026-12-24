package local.calmpad.remote.host;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.prefs.Preferences;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * FrameScope Remote Host, phase 1: Windows desktop + USB ADB, target needs no app.
 * Only read-only shell/dumpsys queries are issued.
 */
public final class HostApp extends JFrame {
    static final Color BG = new Color(0x09130f);
    static final Color PANEL = new Color(0x11231d);
    static final Color PANEL2 = new Color(0x193129);
    static final Color BORDER = new Color(0x29483e);
    static final Color GRID = new Color(0x213c33);
    static final Color TEXT = new Color(0xeff8f4);
    static final Color MUTED = new Color(0x9bb5aa);
    static final Color DIM = new Color(0x6f8e82);
    static final Color MINT = new Color(0x6fe3bd);
    static final Color ORANGE = new Color(0xffb45f);
    static final Color BLUE = new Color(0x72b9ff);
    static final Color RED = new Color(0xff8089);
    static final Color YELLOW = new Color(0xf3d879);

    private AdbClient adb;
    private TelemetrySession session;
    private final JComboBox<AdbClient.Device> deviceCombo = new JComboBox<>();
    private final FsButton refreshButton = new FsButton("刷新设备", PANEL2, TEXT);
    private final FsButton startButton = new FsButton("开始监测", MINT, BG);
    private final FsButton stopButton = new FsButton("停止", ORANGE, BG);
    private final FsButton saveButton = new FsButton("导出 CSV", BLUE, BG);
    private final FsButton agentButton = new FsButton("连接受测端代理", BLUE, BG);
    private final JLabel statusLabel = label("", 12, MUTED, Font.PLAIN);
    private final JLabel footerInfo = label("", 12, MUTED, Font.PLAIN);
    private final JLabel targetAppLabel = label("—", 12, MUTED, Font.PLAIN);
    private final MetricCard fpsCard = new MetricCard("FPS · 呈现帧率", MINT);
    private final MetricCard frameCard = new MetricCard("平均帧时", BLUE);
    private final MetricCard p95Card = new MetricCard("P95 帧时", BLUE);
    private final MetricCard p99Card = new MetricCard("P99 帧时", BLUE);
    private final MetricCard low1Card = new MetricCard("1% Low FPS · 窗口", YELLOW);
    private final MetricCard jitterCard = new MetricCard("帧抖动 σ", BLUE);
    private final MetricCard cpuCard = new MetricCard("CPU 负载", MINT);
    private final MetricCard gpuCard = new MetricCard("GPU 负载", MINT);
    private final MetricCard memCard = new MetricCard("可用内存", YELLOW);
    private final MetricCard powerCard = new MetricCard("电池端净功率 W", ORANGE);
    private final MetricCard cpuTempCard = new MetricCard("CPU 温度", ORANGE);
    private final MetricCard gpuTempCard = new MetricCard("GPU 温度", ORANGE);
    private final MetricCard batteryTempCard = new MetricCard("电池温度", YELLOW);
    private final MetricCard appMemCard = new MetricCard("前台应用内存 RSS", BLUE);
    private final MetricCard bgCard = new MetricCard("后台应用进程", YELLOW);
    private final Sparkline fpsChart = new Sparkline("FPS / 1% Low", 240, 0, 0);
    private final Sparkline frameChart = new Sparkline("帧时间 ms", 240, 0, 0);
    private final Sparkline loadChart = new Sparkline("CPU / GPU 负载 %", 240, 0, 100);
    private final Sparkline tempChart = new Sparkline("温度 ℃", 240, 20, 105);
    private final Sparkline powerChart = new Sparkline("电池端净功率 W", 240, Double.NaN, Double.NaN);
    private final JLabel contextLabel = label("当前状态 · 等待采样", 12, TEXT, Font.PLAIN);
    private final FsButton chartButton = new FsButton("图表显示", PANEL2, TEXT);
    private JPanel chartsPanel;
    private boolean showFpsChart = true, showFrameChart = true, showLoadChart = true,
            showTempChart = true, showPowerChart = true;
    private int sampleCount;
    private long lastErrorShownAt = 0;

    public HostApp() {
        super("帧迹 · USB 远测主机");
        loadChartPreferences();
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(1180, 700));
        setSize(1400, 1000);
        setLocationRelativeTo(null);
        setContentPane(buildUi());
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                if (session != null) session.stop();
                dispose();
                System.exit(0);
            }
        });
        setButtons(false);
        SwingUtilities.invokeLater(this::refreshDevices);
    }

    private JPanel buildUi() {
        JPanel root = new JPanel(new BorderLayout(0, 14));
        root.setBackground(BG);
        root.setBorder(BorderFactory.createEmptyBorder(18, 22, 16, 22));

        JPanel header = new JPanel(new BorderLayout(18, 0));
        header.setOpaque(false);
        JPanel heading = new JPanel();
        heading.setOpaque(false);
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
        JLabel title = label("帧迹 远测", 29, TEXT, Font.BOLD);
        JLabel subtitle = label("USB ADB 无安装  ·  或安装帧迹代理  ·  只读性能采集", 12, MUTED, Font.PLAIN);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        heading.add(title);
        heading.add(Box.createVerticalStrut(3));
        heading.add(subtitle);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        controls.setOpaque(false);
        deviceCombo.setPreferredSize(new Dimension(225, 38));
        deviceCombo.setFont(font(13, Font.PLAIN));
        deviceCombo.setBackground(PANEL2);
        deviceCombo.setForeground(TEXT);
        deviceCombo.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), BorderFactory.createEmptyBorder(3, 8, 3, 4)));
        deviceCombo.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                                  boolean selected, boolean focus) {
                JLabel c = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focus);
                c.setFont(font(13, Font.PLAIN));
                c.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
                if (selected) { c.setBackground(PANEL2); c.setForeground(TEXT); }
                else { c.setBackground(PANEL); c.setForeground(TEXT); }
                return c;
            }
        });
        refreshButton.setPreferredSize(new Dimension(98, 40));
        startButton.setPreferredSize(new Dimension(108, 40));
        stopButton.setPreferredSize(new Dimension(78, 40));
        saveButton.setPreferredSize(new Dimension(100, 40));
        agentButton.setPreferredSize(new Dimension(152, 40));
        refreshButton.addActionListener(e -> refreshDevices());
        startButton.addActionListener(e -> startMonitoring());
        stopButton.addActionListener(e -> stopMonitoring(true));
        saveButton.addActionListener(e -> saveCsv());
        agentButton.addActionListener(e -> connectAgent());
        chartButton.setPreferredSize(new Dimension(90, 32));
        chartButton.addActionListener(e -> chartSettings());
        controls.add(deviceCombo);
        controls.add(refreshButton);
        controls.add(startButton);
        controls.add(stopButton);
        controls.add(saveButton);
        controls.add(agentButton);
        header.add(heading, BorderLayout.WEST);
        header.add(controls, BorderLayout.EAST);

        JPanel metrics = new JPanel(new GridLayout(3, 5, 10, 8));
        metrics.setOpaque(false);
        metrics.add(fpsCard);
        metrics.add(low1Card);
        metrics.add(frameCard);
        metrics.add(p95Card);
        metrics.add(p99Card);
        metrics.add(jitterCard);
        metrics.add(cpuCard);
        metrics.add(gpuCard);
        metrics.add(memCard);
        metrics.add(powerCard);
        metrics.add(cpuTempCard);
        metrics.add(gpuTempCard);
        metrics.add(batteryTempCard);
        metrics.add(appMemCard);
        metrics.add(bgCard);

        fpsChart.addSeries("FPS", MINT);
        fpsChart.addSeries("1% Low", ORANGE);
        frameChart.addSeries("平均", BLUE);
        frameChart.addSeries("P95", YELLOW);
        frameChart.addSeries("P99", RED);
        loadChart.addSeries("CPU", MINT);
        loadChart.addSeries("GPU", BLUE);
        tempChart.addSeries("CPU", ORANGE);
        tempChart.addSeries("GPU", RED);
        tempChart.addSeries("BAT", YELLOW);
        powerChart.addSeries("电池净功率", ORANGE);
        chartsPanel = new JPanel();
        chartsPanel.setOpaque(false);

        CardPanel context = new CardPanel(new BorderLayout(12, 0));
        context.setBorder(BorderFactory.createEmptyBorder(7, 14, 7, 10));
        context.add(contextLabel, BorderLayout.CENTER);
        context.add(chartButton, BorderLayout.EAST);
        context.setAlignmentX(Component.LEFT_ALIGNMENT);
        context.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        metrics.setAlignmentX(Component.LEFT_ALIGNMENT);
        metrics.setMaximumSize(new Dimension(Integer.MAX_VALUE, 276));
        chartsPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel content = new JPanel();
        content.setBackground(BG);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.add(context);
        content.add(Box.createVerticalStrut(8));
        content.add(metrics);
        content.add(Box.createVerticalStrut(12));
        content.add(chartsPanel);
        content.add(Box.createVerticalStrut(12));
        layoutCharts();
        JScrollPane scroll = new JScrollPane(content, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(BG);
        scroll.getVerticalScrollBar().setUnitIncrement(22);

        CardPanel footer = new CardPanel(new BorderLayout(12, 0));
        footer.setBorder(BorderFactory.createEmptyBorder(9, 14, 9, 14));
        footer.add(statusLabel, BorderLayout.CENTER);
        footer.add(footerInfo, BorderLayout.EAST);
        root.add(header, BorderLayout.NORTH);
        root.add(scroll, BorderLayout.CENTER);
        root.add(footer, BorderLayout.SOUTH);
        return root;
    }

    private void loadChartPreferences() {
        Preferences p = Preferences.userNodeForPackage(HostApp.class);
        showFpsChart = p.getBoolean("chart.fps", true);
        showFrameChart = p.getBoolean("chart.frame", true);
        showLoadChart = p.getBoolean("chart.load", true);
        showTempChart = p.getBoolean("chart.temp", true);
        showPowerChart = p.getBoolean("chart.power", true);
    }

    private void layoutCharts() {
        chartsPanel.removeAll();
        chartsPanel.setLayout(new BoxLayout(chartsPanel, BoxLayout.Y_AXIS));
        int count = 0;
        count += addChartRow("FPS / 1% Low", fpsChart, showFpsChart);
        count += addChartRow("帧时间 ms", frameChart, showFrameChart);
        count += addChartRow("CPU / GPU 负载 %", loadChart, showLoadChart);
        count += addChartRow("温度 ℃", tempChart, showTempChart);
        count += addChartRow("电池端净功率 W", powerChart, showPowerChart);
        if (count == 0) {
            JLabel empty = label("所有趋势图已关闭。点右上角「图表显示」重新打开。", 13, MUTED, Font.PLAIN);
            empty.setAlignmentX(Component.LEFT_ALIGNMENT);
            empty.setBorder(BorderFactory.createEmptyBorder(12, 4, 18, 4));
            chartsPanel.add(empty);
        }
        chartsPanel.revalidate();
        chartsPanel.repaint();
    }

    private int addChartRow(String name, Sparkline chart, boolean visible) {
        if (!visible) return 0;
        chart.setAlignmentX(Component.LEFT_ALIGNMENT);
        chart.setPreferredSize(new Dimension(900, 196));
        chart.setMaximumSize(new Dimension(Integer.MAX_VALUE, 196));
        chartsPanel.add(chart);
        chartsPanel.add(Box.createVerticalStrut(10));
        return 1;
    }

    private void chartSettings() {
        JCheckBox fps = checkbox("FPS / 1% Low", showFpsChart);
        JCheckBox frame = checkbox("帧时间 · 平均 / P95 / P99", showFrameChart);
        JCheckBox load = checkbox("CPU / GPU 负载", showLoadChart);
        JCheckBox temp = checkbox("温度 · CPU / GPU / 电池", showTempChart);
        JCheckBox power = checkbox("电池端净功率 W", showPowerChart);
        javax.swing.JPanel panel = new javax.swing.JPanel(new GridLayout(0, 1, 0, 4));
        panel.add(label("勾选要显示的趋势图；每张图占整行，依次向下滚动查看。", 12, MUTED, Font.PLAIN));
        panel.add(fps); panel.add(frame); panel.add(load); panel.add(temp); panel.add(power);
        int result = JOptionPane.showConfirmDialog(this, panel, "图表显示",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) return;
        showFpsChart = fps.isSelected(); showFrameChart = frame.isSelected();
        showLoadChart = load.isSelected(); showTempChart = temp.isSelected();
        showPowerChart = power.isSelected();
        Preferences p = Preferences.userNodeForPackage(HostApp.class);
        p.putBoolean("chart.fps", showFpsChart); p.putBoolean("chart.frame", showFrameChart);
        p.putBoolean("chart.load", showLoadChart); p.putBoolean("chart.temp", showTempChart);
        p.putBoolean("chart.power", showPowerChart);
        layoutCharts();
    }

    private JCheckBox checkbox(String text, boolean selected) {
        JCheckBox c = new JCheckBox(text, selected);
        c.setFont(font(12, Font.PLAIN));
        return c;
    }

    private void refreshDevices() {
        if (session != null && session.isRunning()) return;
        refreshButton.setEnabled(false);
        setStatus("正在查找通过 USB 连接且已授权的 Android 设备…", MUTED);
        final AdbClient previous = adb;
        new Thread(() -> {
            List<AdbClient.Device> found;
            AdbClient discovered;
            String error = null;
            try {
                discovered = previous != null ? previous : AdbClient.discover();
                found = discovered.devices();
            } catch (Throwable t) {
                discovered = null; found = List.of(); error = t.getMessage();
            }
            final AdbClient readyAdb = discovered;
            final List<AdbClient.Device> result = found;
            final String failure = error;
            SwingUtilities.invokeLater(() -> {
                refreshButton.setEnabled(true);
                if (failure != null) {
                    setStatus("无法访问 ADB：" + failure, RED);
                    return;
                }
                adb = readyAdb;
                AdbClient.Device selected = (AdbClient.Device) deviceCombo.getSelectedItem();
                String wanted = selected == null ? null : selected.serial;
                deviceCombo.removeAllItems();
                int ready = 0;
                for (AdbClient.Device d : result) {
                    deviceCombo.addItem(d);
                    if (d.ready()) ready++;
                    if (wanted != null && wanted.equals(d.serial)) deviceCombo.setSelectedItem(d);
                }
                if (result.isEmpty()) {
                    setStatus("未发现 USB 设备。请在受测手机上开启「USB 调试」并用数据线连接。", ORANGE);
                } else if (ready == 0) {
                    setStatus("已发现设备但尚不可用。请解锁手机并在弹窗中允许 USB 调试，然后点「刷新设备」。", ORANGE);
                } else {
                    setStatus("已发现 " + ready + " 台已授权设备。选择目标后点「开始监测」。", MINT);
                }
            });
        }, "framescope-adb-discovery").start();
    }

    private void startMonitoring() {
        AdbClient.Device device = (AdbClient.Device) deviceCombo.getSelectedItem();
        if (adb == null) {
            JOptionPane.showMessageDialog(this, "还没有可用的 ADB。请先点「刷新设备」。", "无法开始", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (device == null) {
            JOptionPane.showMessageDialog(this, "请选择一台通过 USB 连接的 Android 设备。", "未选择设备", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (!device.ready()) {
            JOptionPane.showMessageDialog(this,
                    "受测手机当前状态：" + device.stateLabel() + "\n\n"
                            + "请在手机上解锁屏幕，打开「开发者选项 → USB 调试」，并在电脑指纹弹窗中点允许。\n"
                            + "不需要在受测手机安装帧迹、Scene 或 Shizuku。授权完成后点「刷新设备」。",
                    "等待 USB 调试授权", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if (session != null) session.stop();
        session = new RemoteSession(adb, device);
        final TelemetrySession current = session;
        sampleCount = 0;
        lastErrorShownAt = 0;
        resetReadings();
        setButtons(true);
        setStatus("正在连接并采样… 首个 FPS 需要连续两次确认真实出帧。", MUTED);
        current.start(1000,
                t -> SwingUtilities.invokeLater(() -> {
                    if (session == current && current.isRunning()) acceptSample(t);
                }),
                error -> SwingUtilities.invokeLater(() -> {
                    if (session != current) return;
                    long now = System.currentTimeMillis();
                    if (now - lastErrorShownAt > 4000) {
                        lastErrorShownAt = now;
                        if (!current.isRunning()) setButtons(false);
                        setStatus("采样失败：" + error, RED);
                    }
                }));
    }

    private void acceptSample(Telemetry t) {
        sampleCount++;
        fpsCard.update(fmt(t.fps, 1), t.frameCount > 0 ? "窗口内 " + t.frameCount + " 帧" : "当前无有效呈现帧");
        frameCard.update(fmt(t.frameMs, 2), "平均帧间隔");
        p95Card.update(fmt(t.p95Ms, 2), "当前窗口 P95");
        p99Card.update(fmt(t.p99Ms, 2), "当前窗口 P99");
        low1Card.update(fmt(t.low1Fps, 1), "1000 / P99，当前窗口近似");
        jitterCard.update(fmt(t.jitterMs, 2), "帧间隔标准差 σ");
        cpuCard.update(fmt(t.cpuPct, 1), "整机 /proc/stat 增量");
        gpuCard.update(fmt(t.gpuPct, 1), "GPU 忙周期占比");
        memCard.update(fmt(t.availableGiB, 2), "MemAvailable");
        powerCard.update(fmt(t.powerW, 2), "整机电池侧净功率（非分项）");
        cpuTempCard.update(fmt(t.cpuTempC, 1), "HAL 的 CPU 测点最高值");
        gpuTempCard.update(fmt(t.gpuTempC, 1), "HAL 的 GPU 测点最高值");
        batteryTempCard.update(fmt(t.batteryTempC, 1), "电池传感器");
        appMemCard.update(fmt(t.appRssMiB, 1), "当前前台应用 RSS（含共享页）");
        bgCard.update(String.valueOf(t.backgroundProcesses), "UID≥10000 的非前台应用进程");
        String state = t.powerState.isEmpty() ? "电源状态未知" : t.powerState;
        String top = t.backgroundTop.isEmpty() ? "后台占用前列 —" : "后台占用前列：" + t.backgroundTop;
        contextLabel.setText("当前状态 · " + state + "   ·   前台 " + (t.app.isEmpty() ? "—" : t.app)
                + "   RSS " + fmt(t.appRssMiB, 1) + " MiB   ·   后台 " + t.backgroundProcesses
                + " 个进程   ·   " + top);
        String hoverInfo = sampleInfo(t);
        for (Sparkline c : new Sparkline[]{fpsChart, frameChart, loadChart, tempChart, powerChart}) c.addInfo(hoverInfo);
        fpsChart.addValues(t.fps, t.low1Fps);
        frameChart.addValues(t.frameMs, t.p95Ms, t.p99Ms);
        loadChart.addValues(t.cpuPct, t.gpuPct);
        tempChart.addValues(t.cpuTempC, t.gpuTempC, t.batteryTempC);
        powerChart.addValues(t.powerW);
        fpsChart.repaint();
        frameChart.repaint();
        loadChart.repaint();
        tempChart.repaint();
        powerChart.repaint();
        String app = t.app.isEmpty() ? "未识别前台应用" : t.app;
        targetAppLabel.setText(app);
        String seconds = String.format(Locale.US, "%02d:%02d", t.elapsedMs / 60000, (t.elapsedMs / 1000) % 60);
        setStatus("● " + session.transportLabel() + "   " + seconds + "   ·   "
                + sampleCount + " 个样本   ·   前台：" + app, MINT);
        StringBuilder info = new StringBuilder();
        if (Double.isFinite(t.batteryPct)) info.append("电量 ").append(fmt(t.batteryPct, 0)).append("%");
        if (Double.isFinite(t.maxCpuMHz)) {
            if (info.length() > 0) info.append("   ·   ");
            info.append("最高核心 ").append(String.format(Locale.US, "%.2f", t.maxCpuMHz / 1000d)).append(" GHz");
        }
        footerInfo.setText(info.toString());
    }

    private String sampleInfo(Telemetry t) {
        String time = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(t.epochMs));
        String app = t.app.isEmpty() ? "—" : t.app;
        String state = t.powerState.isEmpty() ? "电源状态未知" : t.powerState;
        String analysis;
        if (Double.isFinite(t.fps) && Double.isFinite(t.low1Fps) && t.low1Fps < t.fps * .5) {
            analysis = "卡顿尖峰明显：1% Low 低于平均 FPS 的 50%";
        } else if (Double.isFinite(t.p99Ms) && Double.isFinite(t.frameMs) && t.p99Ms > t.frameMs * 2.5 && t.p99Ms > 20) {
            analysis = "帧时尾部拉长：P99 明显高于平均帧时，有偶发卡顿";
        } else if (!Double.isFinite(t.fps)) {
            analysis = "当前窗口无有效呈现帧（画面可能静止或图层不匹配）";
        } else {
            analysis = "当前窗口帧输出未触发卡顿阈值";
        }
        if (Double.isFinite(t.cpuTempC) && t.cpuTempC >= 85) analysis += "；CPU 温度偏高";
        if (Double.isFinite(t.batteryTempC) && t.batteryTempC >= 45) analysis += "；电池温度偏高";
        if (t.powerState.contains("插电净放电") && Double.isFinite(t.powerW))
            analysis += "；插电但电池端仍净放电";
        return time + "  ·  前台 " + app + "  ·  " + state + "\n"
                + "FPS " + fmt(t.fps, 1) + "   ·   1% Low " + fmt(t.low1Fps, 1) + "   ·   抖动 σ "
                + fmt(t.jitterMs, 2) + " ms   ·   窗口 " + t.frameCount + " 帧\n"
                + "帧时 平均 " + fmt(t.frameMs, 2) + " / P95 " + fmt(t.p95Ms, 2)
                + " / P99 " + fmt(t.p99Ms, 2) + " ms\n"
                + "CPU " + fmt(t.cpuPct, 1) + "%   ·   GPU " + fmt(t.gpuPct, 1)
                + "%   ·   电池净功率 " + fmt(t.powerW, 2) + " W\n"
                + "CPU " + fmt(t.cpuTempC, 1) + "°C   ·   GPU " + fmt(t.gpuTempC, 1)
                + "°C   ·   电池 " + fmt(t.batteryTempC, 1) + "°C\n"
                + "应用 RSS " + fmt(t.appRssMiB, 1) + " MiB   ·   后台 " + t.backgroundProcesses
                + " 进程   ·   分析：" + analysis;
    }

    private void resetReadings() {
        for (MetricCard c : new MetricCard[]{fpsCard, low1Card, jitterCard, frameCard, p95Card, p99Card,
                cpuCard, gpuCard, memCard, powerCard, cpuTempCard, gpuTempCard, batteryTempCard,
                appMemCard, bgCard}) c.reset();
        fpsChart.clear();
        frameChart.clear();
        loadChart.clear();
        tempChart.clear();
        powerChart.clear();
        footerInfo.setText("");
        contextLabel.setText("当前状态 · 等待采样");
        targetAppLabel.setText("—");
    }

    private void stopMonitoring(boolean showSummary) {
        TelemetrySession current = session;
        if (current == null) return;
        current.stop();
        setButtons(false);
        List<Telemetry> samples = current.snapshot();
        if (samples.isEmpty()) {
            setStatus("已停止，没有采到样本。请确认设备仍在线且 USB 调试已授权。", ORANGE);
            return;
        }
        setStatus("■ 已停止   ·   共 " + samples.size() + " 个样本   ·   可导出 CSV 或再次开始", MUTED);
        if (showSummary) showSummary(samples);
    }

    private void showSummary(List<Telemetry> samples) {
        SessionSummary s = SessionSummary.of(samples);
        String message = "采集样本：" + s.samples + " 次（有效 FPS 窗口 " + s.fpsSamples + " 个）\n"
                + "平均 FPS：" + fmt(s.averageFps, 1) + "    最低窗口 FPS：" + fmt(s.minimumFps, 1) + "\n"
                + "平均 CPU 负载：" + fmt(s.averageCpuPct, 1) + "%    平均 GPU 负载：" + fmt(s.averageGpuPct, 1) + "%\n"
                + "最高 CPU 温度：" + fmt(s.maxCpuTempC, 1) + " °C    最高 GPU 温度：" + fmt(s.maxGpuTempC, 1) + " °C\n"
                + "最高电池温度：" + fmt(s.maxBatteryTempC, 1) + " °C\n\n"
                + "说明：P95/P99 是每秒窗口内从呈现时间戳估算的值；完整逐样本数据可导出 CSV。";
        JOptionPane.showMessageDialog(this, message, "本次 USB 远测摘要", JOptionPane.INFORMATION_MESSAGE);
    }

    private void saveCsv() {
        TelemetrySession current = session;
        if (current == null) return;
        List<Telemetry> samples = current.snapshot();
        if (samples.isEmpty()) {
            JOptionPane.showMessageDialog(this, "还没有可导出的样本。", "无数据", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("导出 USB 远测 CSV");
        chooser.setFileFilter(new FileNameExtensionFilter("CSV 表格 (*.csv)", "csv"));
        chooser.setSelectedFile(new File("framescope-usb-"
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        Path path = chooser.getSelectedFile().toPath();
        if (!path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            path = path.resolveSibling(path.getFileName() + ".csv");
        }
        try {
            TelemetryCsv.write(path, samples);
            setStatus("已导出 " + samples.size() + " 个样本：" + path.getFileName(), MINT);
        } catch (Throwable t) {
            JOptionPane.showMessageDialog(this, "导出失败：" + t.getMessage(), "导出失败", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void setButtons(boolean running) {
        startButton.setEnabled(!running);
        stopButton.setEnabled(running);
        agentButton.setEnabled(!running);
        refreshButton.setEnabled(!running);
        deviceCombo.setEnabled(!running);
        saveButton.setEnabled(!running && session != null && !session.snapshot().isEmpty());
    }

    private void setStatus(String text, Color color) {
        statusLabel.setText(text);
        statusLabel.setForeground(color);
    }

    private static String fmt(double value, int digits) {
        return Double.isFinite(value) ? String.format(Locale.US, "%." + digits + "f", value) : "—";
    }

    private void connectAgent() {
        if (adb == null) {
            JOptionPane.showMessageDialog(this, "还没有可用的 ADB。请先点「刷新设备」。", "无法连接", JOptionPane.WARNING_MESSAGE);
            return;
        }
        AdbClient.Device device = (AdbClient.Device) deviceCombo.getSelectedItem();
        if (device == null || !device.ready()) {
            for (int i = 0; i < deviceCombo.getItemCount(); i++) {
                AdbClient.Device d = deviceCombo.getItemAt(i);
                if (d.ready()) { device = d; break; }
            }
        }
        if (device == null || !device.ready()) {
            JOptionPane.showMessageDialog(this,
                    "需要一台已授权的 USB 设备来建立 adb forward。\n\n"
                            + "先在受测手机打开帧迹 → 功能 → USB 远测 → 启动代理，并保持 USB 连接。\n"
                            + "再回到主机点「刷新设备」，然后重新点「连接受测端代理」。",
                    "没有已授权的 USB 设备", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String pin = (String) JOptionPane.showInputDialog(this,
                "在受测手机的「USB 远测」页面启动受测端代理。\n"
                        + "输入页面显示的 6 位本次配对码：\n\n"
                        + "主机将通过 USB 的 adb forward 连接 127.0.0.1:" + local.calmpad.remote.RemoteWire.PORT
                        + "。\n不需要同一局域网或 Wi-Fi。",
                "连接受测端代理", JOptionPane.QUESTION_MESSAGE, null, null, "");
        if (pin == null) return;
        pin = pin.trim();
        if (!pin.matches("\\d{6}")) {
            JOptionPane.showMessageDialog(this, "配对码应为受测端显示的 6 位数字。", "配对码格式不对",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (session != null) session.stop();
        final TelemetrySession current = new AgentSession(adb, device, pin);
        session = current;
        sampleCount = 0;
        lastErrorShownAt = 0;
        resetReadings();
        setButtons(true);
        setStatus("正在建立 USB adb forward 并验证配对码…", MUTED);
        current.start(1000,
                t -> SwingUtilities.invokeLater(() -> {
                    if (session == current && current.isRunning()) acceptSample(t);
                }),
                error -> SwingUtilities.invokeLater(() -> {
                    if (session != current) return;
                    setButtons(false);
                    setStatus("受测端代理连接失败：" + error + "。请确认代理正在运行且配对码仍有效。", RED);
                }));
    }

    static Font font(int size, int style) {
        return new Font("Microsoft YaHei UI", style, size);
    }

    static JLabel label(String text, int size, Color color, int style) {
        JLabel label = new JLabel(text);
        label.setFont(font(size, style));
        label.setForeground(color);
        return label;
    }

    static class CardPanel extends JPanel {
        CardPanel(java.awt.LayoutManager layout) {
            super(layout);
            setOpaque(false);
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(PANEL);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 18, 18);
                g.setColor(BORDER);
                g.setStroke(new BasicStroke(1f));
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 18, 18);
            } finally { g.dispose(); }
        }
    }

    static final class MetricCard extends CardPanel {
        private final JLabel value = label("—", 26, TEXT, Font.BOLD);
        private final JLabel note = label("等待采样", 10, DIM, Font.PLAIN);
        private final Color accent;
        MetricCard(String title, Color accent) {
            super(new BorderLayout(0, 2));
            this.accent = accent;
            setBorder(BorderFactory.createEmptyBorder(11, 14, 10, 12));
            JLabel heading = label(title, 11, MUTED, Font.PLAIN);
            value.setForeground(accent);
            note.setForeground(DIM);
            add(heading, BorderLayout.NORTH);
            add(value, BorderLayout.CENTER);
            add(note, BorderLayout.SOUTH);
        }
        void update(String text, String footnote) {
            value.setText(text);
            note.setText(footnote);
        }
        void reset() { value.setText("—"); note.setText("等待采样"); }
    }

    static final class FsButton extends JButton {
        private final Color fill;
        FsButton(String text, Color fill, Color foreground) {
            super(text);
            this.fill = fill;
            setForeground(foreground);
            setFont(font(13, Font.BOLD));
            setContentAreaFilled(false);
            setOpaque(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 16));
            setRolloverEnabled(true);
        }
        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                Color color = fill;
                if (!isEnabled()) color = new Color(0x263932);
                else if (getModel().isPressed()) color = fill.darker();
                else if (getModel().isRollover()) color = fill.brighter();
                g.setColor(color);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 14, 14);
                g.setFont(getFont());
                g.setColor(isEnabled() ? getForeground() : DIM);
                FontMetrics fm = g.getFontMetrics();
                String text = getText();
                g.drawString(text, (getWidth() - fm.stringWidth(text)) / 2,
                        (getHeight() - fm.getHeight()) / 2 + fm.getAscent());
            } finally { g.dispose(); }
        }
    }

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            UIManager.put("OptionPane.messageFont", font(13, Font.PLAIN));
            UIManager.put("OptionPane.buttonFont", font(13, Font.PLAIN));
            UIManager.put("FileChooser.font", font(13, Font.PLAIN));
        } catch (Exception ignored) {}
        SwingUtilities.invokeLater(() -> new HostApp().setVisible(true));
    }
}
