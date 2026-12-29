package local.calmpad;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 全部功能的入口页。启动页仍然是概览（Main.page == 0）；这里只通过顶部「功能」进入。
 */
final class FeatureHub extends ScrollView {
    private static final int ORANGE = 0xffffaa63;
    private final Main a;
    private final boolean compact;
    private final int compactColumns;

    FeatureHub(Main host) {
        super(host);
        a = host;
        AdaptiveMetrics metrics = a.metrics;
        int w = metrics.widthDp;
        compact = metrics.shortestDp < AdaptiveMetrics.WIDTH_COMPACT_MAX;
        compactColumns = w < 480 ? 4 : w < 720 ? 5 : 6;
        setFillViewport(true);
        setVerticalScrollBarEnabled(false);
        setClipToPadding(false);
        setBackgroundColor(Main.BG);
        build();
    }

    private void build() {
        Section[] sections = {
                new Section("性能与算力", 0xffdb784c,
            new Item("算力测试", "CPU / GPU 专项烤机、双烤与潮汐环站渲染压力", "算", ORANGE,
                                true, this::openGpuLab),
                        new Item("流萤光栅", "屏幕刷新率实测与原创高对比拖影观察", "影", 0xff2b8978,
                                () -> a.startActivity(new Intent(a, MotionTestActivity.class))),
                        new Item("概览", "处理器、内存、电池与实时看板", "览", AppTheme.tone(0xff0b7467,0xff8debcc),
                                () -> a.go(0)),
                        new Item("监测工作台", "悬浮窗、采样与外观集中设置", "台", 0xff71639e,
                                () -> a.go(5))),
                new Section("监测与悬浮", AppTheme.tone(0xff0b7467,0xff8debcc),
                        new Item("悬浮窗开关", "开启或关闭实时悬浮监测", "浮", 0xff2b8064,
                                () -> a.startFloat()),
                        new Item("监测录制", "开始或结束录制前台性能", "录", 0xffd06140,
                                this::toggleRecord),
                        new Item("自选指标", "挑选要显示的指标与主曲线", "选", 0xff9a7130,
                                () -> a.lab.fields()),
                        new Item("我的监视器", "保存并载入常用悬浮窗组合", "组", 0xff456e95,
                                () -> a.lab.layouts())),
                new Section("应用与系统", 0xff4879a3,
                        new Item("应用管理", "搜索、清理、限制与后台保活", "应", 0xff467aa6,
                                () -> a.go(1)),
                        new Item("保活", "为指定应用申请系统后台保活", "保", 0xff24758d,
                                () -> a.go(7)),
                        new Item("进程管理", "筛选、排序与进程树快照", "进", 0xff735f9e,
                                () -> a.go(2)),
                        new Item("常用方案", "保存与载入常用的应用名单", "案", 0xff2b7f69,
                                () -> a.go(3)),
                        new Item("活动", "查看当前活动栈快照", "活", 0xffa86a33,
                                () -> a.lab.inspect(17)),
                        new Item("服务", "查看正在运行的服务快照", "服", 0xff3e7c89,
                                () -> a.lab.inspect(18)),
                        new Item("强制编译", "多选/全选应用做 ART speed 编译", "编", 0xff916344,
                                () -> a.lab.compile()),
                        new Item("打开 Scene", "启动已安装的原版 Scene", "S", 0xff5b628f,
                                () -> a.launchScene()),
                        new Item("Shizuku 连接", "连接、授权或刷新服务状态", "连", 0xff447b70,
                                () -> a.connect(true))),
                new Section("电池与温控", 0xffad7b2e,
                        new Item("电池统计", "当前电池、充电与放电累计和最近走势", "电", 0xff2c8966,
                                () -> { a.go(5); a.lab.battery(); }),
                        new Item("传感器", "查看当前温度与设备传感器", "感", 0xff387a98,
                                () -> a.lab.inspect(19)),
                        new Item("温度告警", "分项阈值、实时读数与告警记录", "警", 0xffb65a48,
                                () -> { a.go(5); a.lab.warnings(); })),
                new Section("跨设备远测", 0xff397d86,
                        new Item("USB 远测", "受测端代理 · 通过 USB 网络只读回传性能", "远", 0xff2e7b83,
                                () -> a.startActivity(new Intent(a, RemoteConsoleActivity.class))),
                        new Item("远测主机", "Android 主机连接另一台手机的帧迹代理", "机", 0xff4c7b9c,
                                () -> a.startActivity(new Intent(a, RemoteHostActivity.class)))),
                new Section("记录与设置", 0xff6b6594,
                        new Item("监测记录", "回放、筛选、备注并导出 CSV", "记", 0xff387a70,
                                () -> { a.go(5); a.lab.records(); }),
                        new Item("操作记录", "查看应用批量操作历史", "志", 0xff6a648a,
                                () -> a.report("操作记录", a.pref.getString("log", "暂无记录"))),
                        new Item("设置", "连接、悬浮窗、Scene 与说明", "设", 0xff526c7c,
                                () -> a.settings()),
                        new Item("使用说明", "了解权限、操作与数据边界", "?", 0xff88713d,
                                () -> a.help()))
        };

        int total = 0;
        for (Section section : sections) total += section.items.length;

        LinearLayout root = a.box(true);
        root.setGravity(Gravity.TOP);
        int side = compact ? 14 : 20;
        root.setPadding(a.d(side), a.d(compact ? 4 : 6), a.d(side), a.d(24));
        addView(root);

        addHero(root, total);
        for (Section section : sections) addSection(root, section);
        TextView footer = a.txt(compact ? "点按方块打开工具" : "点按卡片打开工具，更多选项保留在各自页面内。", compact ? 11 : 13, AppTheme.tone(0xff71847d,0xffacbfb9), false);
        footer.setGravity(Gravity.CENTER_HORIZONTAL);
        add(root, footer, -1, -2, 0, 4, 16, 4, 2);
    }

    private void addHero(LinearLayout root, int total) {
        LinearLayout hero = new LinearLayout(a);
        hero.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable background = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff073d36, 0xff0d6858});
        background.setCornerRadius(a.d(25));
        hero.setBackground(background);
        hero.setPadding(a.d(compact ? 17 : 24), a.d(compact ? 13 : 20), a.d(compact ? 17 : 24), a.d(compact ? 13 : 20));
        hero.setElevation(a.d(2));

        LinearLayout row = a.box(false);
        LinearLayout copy = a.box(true);
        copy.setGravity(Gravity.TOP);
        TextView kicker = a.txt("FRAME SCOPE   ·   TOOLBOX", compact ? 9 : 10, 0xfff7cb87, true);
        kicker.setLetterSpacing(0.12f);
        add(copy, kicker, -1, -2, 0, 0, 0, 0, 0);
        add(copy, a.txt("全部功能", compact ? 24 : 30, 0xffffffff, true), -1, -2, 0, 0, compact ? 2 : 5, 0, 0);
        add(copy, a.txt(compact ? "按用途分组 · 点按直达" : "所有工具按用途归档，一处直达。", compact ? 11 : 13, 0xffbfe6da, false),
                -1, -2, 0, 0, 5, 0, 0);
        add(row, copy, 0, -2, 1, 0, 0, 0, 0);

        LinearLayout stat = new LinearLayout(a);
        stat.setOrientation(LinearLayout.VERTICAL);
        stat.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView number = a.txt(String.valueOf(total), compact ? 28 : 34, 0xffffd18d, true);
        number.setGravity(Gravity.CENTER);
        add(stat, number, -2, -2, 0, 0, 0, 0, 0);
        TextView unit = a.txt("项工具", compact ? 10 : 11, 0xffbfe6da, true);
        unit.setGravity(Gravity.CENTER);
        add(stat, unit, -2, -2, 0, 0, 0, 0, 0);
        add(row, stat, -2, -2, 0, 18, 0, 0, 0);

        add(hero, row, -1, -2, 0, 0, 0, 0, 0);
        add(root, hero, -1, -2, 0, 0, 6, 0, 8);
    }

    private void addSection(LinearLayout root, Section section) {
        LinearLayout heading = a.box(false);
        View bar = new View(a);
        bar.setBackground(a.shape(section.accent, 3));
        add(heading, bar, 4, 20, 0, 0, 1, 9, 0);
        add(heading, a.txt(section.title, compact ? 16 : 20, Main.INK, true), 0, -2, 1, 0, 0, 0, 0);
        TextView count = a.txt(section.items.length + " 项", compact ? 11 : 12, AppTheme.tone(0xff758b81,0xffacbfb9), false);
        count.setGravity(Gravity.CENTER);
        add(heading, count, -2, -2, 0, 0, 0, 0, 0);
        add(root, heading, -1, -2, 0, 2, compact ? 14 : 20, 2, compact ? 6 : 10);

        int columns = compact ? compactColumns : a.metrics.widthDp < 520 ? 1 : 2;
        for (int i = 0; i < section.items.length; i += columns) {
            LinearLayout row = a.box(false);
            row.setGravity(Gravity.TOP);
            add(root, row, -1, -2, 0, 0, 0, 0, compact ? 6 : 5);
            for (int j = 0; j < columns; j++) {
                int index = i + j;
                if (index < section.items.length) {
                    add(row, compact ? compactTile(section.items[index]) : tile(section.items[index]), 0, compact ? 86 : -2, 1, j == 0 ? 0 : 6, 0, 0, 0);
                } else {
                    add(row, new View(a), 0, 1, 1, 0, 0, 0, 0);
                }
            }
        }
    }

    private LinearLayout tile(Item item) {
        boolean featured = item.featured;
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(a.d(16), a.d(15), a.d(16), a.d(14));
        card.setBackground(a.shape(featured ? Main.DARK : Main.WHITE, 22));
        card.setElevation(a.d(featured ? 2 : 1));
        card.setMinimumHeight(a.d(126));
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription(item.title + "：" + item.desc);
        card.setOnClickListener(v -> item.action.run());

        LinearLayout top = a.box(false);
        TextView badge = a.txt(item.glyph, 20, featured ? Main.DARK : item.color, true);
        badge.setGravity(Gravity.CENTER);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setBackground(a.shape(featured ? ORANGE : pastel(item.color), 14));
        add(top, badge, 44, 44, 0, 0, 0, 0, 0);
        add(top, new View(a), 0, 1, 1, 0, 0, 0, 0);
        TextView arrow = a.txt("›", 24, featured ? 0xffffd18d : 0xff9bb0a6, false);
        arrow.setGravity(Gravity.CENTER);
        add(top, arrow, 22, 44, 0, 0, 0, 0, 0);
        add(card, top, -1, 44, 0, 0, 0, 0, 0);

        add(card, a.txt(item.title, 17, featured ? 0xffffffff : Main.INK, true),
                -1, -2, 0, 0, 10, 0, 0);
        add(card, a.txt(item.desc, 13, featured ? 0xffc2e6da : AppTheme.tone(0xff567068,0xffacbfb9), false),
                -1, -2, 0, 0, 2, 0, 0);
        return card;
    }

    /** Phone Scene-style launcher tile: compact rounded square, icon and short label only. */
    private LinearLayout compactTile(Item item) {
        boolean featured = item.featured;
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(a.d(3), a.d(8), a.d(3), a.d(5));
        card.setBackground(a.shape(featured ? Main.DARK : Main.WHITE, 16));
        card.setElevation(a.d(1));
        card.setClickable(true);
        card.setFocusable(true);
        card.setContentDescription(item.title + "：" + item.desc);
        card.setOnClickListener(v -> item.action.run());
        TextView badge = a.txt(item.glyph, 18, featured ? Main.DARK : item.color, true);
        badge.setGravity(Gravity.CENTER);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setBackground(a.shape(featured ? ORANGE : pastel(item.color), 12));
        card.addView(badge, new LinearLayout.LayoutParams(a.d(38), a.d(38)));
        TextView label = a.txt(item.title, 11, featured ? 0xffffffff : Main.INK, true);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(2);
        label.setIncludeFontPadding(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = a.d(5);
        card.addView(label, lp);
        return card;
    }

    private void openGpuLab() {
        GpuLabActivity.bridge = a.api;
        a.startActivity(new Intent(a, GpuLabActivity.class));
    }

    private void toggleRecord() {
        if (FloatMeter.instance != null) {
            FloatMeter.instance.record();
        } else {
            a.requestRecording = true;
            a.startFloat();
        }
    }

    private static int pastel(int color) {
        int r = Color.red(color), g = Color.green(color), b = Color.blue(color);
        return Color.rgb(r + (255 - r) * 86 / 100,
                g + (255 - g) * 86 / 100,
                b + (255 - b) * 86 / 100);
    }

    private void add(LinearLayout parent, View child, int width, int height,
                     float weight, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                width > 0 ? a.d(width) : width, height > 0 ? a.d(height) : height, weight);
        params.setMargins(a.d(left), a.d(top), a.d(right), a.d(bottom));
        parent.addView(child, params);
    }

    private static final class Section {
        final String title;
        final int accent;
        final Item[] items;

        Section(String title, int accent, Item... items) {
            this.title = title;
            this.accent = accent;
            this.items = items;
        }
    }

    private static final class Item {
        final String title, desc, glyph;
        final int color;
        final boolean featured;
        final Runnable action;

        Item(String title, String desc, String glyph, int color, Runnable action) {
            this(title, desc, glyph, color, false, action);
        }

        Item(String title, String desc, String glyph, int color, boolean featured, Runnable action) {
            this.title = title;
            this.desc = desc;
            this.glyph = glyph;
            this.color = color;
            this.featured = featured;
            this.action = action;
        }
    }
}
