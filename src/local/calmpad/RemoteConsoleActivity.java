package local.calmpad;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import local.calmpad.remote.RemoteWire;
import rikka.shizuku.Shizuku;

/** Experimental Android-side remote relay UI. Target-agent mode is available first. */
public final class RemoteConsoleActivity extends RefreshActivity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView stateText, pinText, addressText, hintText, startBtn, stopBtn;
    private final Shizuku.OnRequestPermissionResultListener permit = (code, grant) -> runOnUiThread(() -> {
        if (grant == android.content.pm.PackageManager.PERMISSION_GRANTED) startAgent(); else refresh();
    });
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (isFinishing() || isDestroyed()) return;
            refresh();
            handler.postDelayed(this, 500);
        }
    };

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
        v.setPadding(dp(16), dp(12), dp(16), dp(12));
        v.setOnClickListener(click);
        return v;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(Main.WHITE, 22));
        c.setPadding(dp(20), dp(17), dp(20), dp(18));
        c.setElevation(dp(1));
        return c;
    }

    private void add(LinearLayout parent, View child, int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(topDp);
        parent.addView(child, p);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Shizuku.addRequestPermissionResultListener(permit);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Main.BG);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(16), dp(22), dp(28));
        scroll.addView(root);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            WindowInsets i = insets;
            v.setPadding(dp(22) + i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()).left,
                    dp(14) + i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()).top,
                    dp(22) + i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()).right,
                    dp(28) + i.getInsets(WindowInsets.Type.systemBars()).bottom);
            return i;
        });

        TextView back = action("‹ 返回", AppTheme.tone(0xffe1eee7,0xff243834), Main.DARK, v -> finish());
        back.setPadding(dp(14), dp(8), dp(14), dp(8));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(dp(92), -2);
        root.addView(back, bp);

        add(root, text("USB 远测", 29, Main.INK, true), 10);
        add(root, text("实验功能 · Android 受测端代理\n只读回传本机 FPS、负载、内存与温度", 13, Main.SOFT, false), 4);

        LinearLayout relay = card();
        add(relay, text("受测端代理", 19, Main.INK, true), 0);
        add(relay, text("在要被测试的手机上启动。帧迹通过本机 Shizuku 只读采集，再经 USB 网络回传给主机；"
                + "不需要 Root，不修改系统设置，不启动或停止受测应用。", 13, Main.SOFT, false), 8);
        add(relay, text("运行状态", 11, AppTheme.tone(0xff72867e,0xffacbfb9), true), 15);
        stateText = text("未启动", 16, Main.DARK, true);
        stateText.setTextIsSelectable(true);
        add(relay, stateText, 3);
        add(relay, text("本次配对码", 11, AppTheme.tone(0xff72867e,0xffacbfb9), true), 15);
        pinText = text("—", 30, 0xffaf5e37, true);
        pinText.setLetterSpacing(0.10f);
        pinText.setTextIsSelectable(true);
        add(relay, pinText, 1);
        addressText = text("", 13, Main.SOFT, false);
        addressText.setTextIsSelectable(true);
        add(relay, addressText, 11);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        startBtn = action("启动代理", Main.DARK, 0xffffffff, v -> startAgent());
        stopBtn = action("停止代理", AppTheme.tone(0xffe5eee9,0xff243834), Main.DARK, v -> stopAgent());
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, -2, 1);
        ap.rightMargin = dp(6);
        actions.addView(startBtn, ap);
        actions.addView(stopBtn, new LinearLayout.LayoutParams(0, -2, 1));
        add(relay, actions, 17);
        add(root, relay, 18);

        LinearLayout help = card();
        add(help, text("怎么连接", 17, Main.INK, true), 0);
        hintText = text("", 13, Main.SOFT, false);
        add(help, hintText, 8);
        add(root, help, 14);

        add(root, text("安全边界", 14, Main.DARK, true), 20);
        add(root, text("配对码每次启动随机生成，主机必须输入正确配对码才会收到数据。"
                + "传输仅适用于可信的 USB/本机 adb 转发连接，不含互联网服务或云端账号。Windows 主机当前用 "
                + "adb forward tcp:29876 tcp:29876 连接；Android 主机后续通过 USB 网络共享连接。", 12, Main.SOFT, false), 6);
        add(root, text("当前 Android 端首先开放受测端代理；Android 主机界面是下一阶段，不把未完成入口伪装成可用。", 12, Main.SOFT, false), 7);
        setContentView(scroll);
        handler.post(poll);
    }

    private void refresh() {
        boolean run = RemoteAgentService.running;
        stateText.setText(RemoteAgentService.state == null ? "未启动" : RemoteAgentService.state);
        pinText.setText(run && RemoteAgentService.pin.length() > 0 ? RemoteAgentService.pin : "—");
        if (run) {
            String usb = RemoteAgentService.usbAddresses;
            addressText.setText(usb == null || usb.isEmpty()
                    ? "USB 网络地址：未检测到。Android 主机请先在系统设置打开「USB 网络共享」；Windows 主机可用 adb forward tcp:29876 tcp:29876。"
                    : "USB 网络地址：" + usb + "\n这个地址仅在目标手机打开 USB 网络共享/被主机识别后出现。");
            pinText.setTextColor(0xffaf5e37);
        } else {
            addressText.setText("端口：" + RemoteWire.PORT + "。启动后显示本次随机配对码和可用的 USB 网络地址。");
            pinText.setTextColor(0xff8c9f96);
        }
        hintText.setText("1. 受测手机已启动 Shizuku 的 ADB 模式并授权帧迹。\n"
                + "2. 点「启动代理」，把本次六位配对码输入主机。\n"
                + "3. Windows 主机：手机连接电脑后执行\n"
                + "   adb forward tcp:29876 tcp:29876\n"
                + "   主机连接 127.0.0.1:29876 + 配对码。\n"
                + "4. Android 主机：目标手机打开 USB 网络共享，用下方显示的地址和配对码连接。\n"
                + "5. 代理是前台服务，返回桌面或进入游戏后继续运行；点「停止代理」或划掉通知可结束回传。");
        startBtn.setEnabled(!run);
        startBtn.setAlpha(run ? 0.45f : 1f);
        stopBtn.setEnabled(run);
        stopBtn.setAlpha(run ? 1f : 0.45f);
    }

    private void startAgent() {
        try {
            if (!Shizuku.pingBinder()) {
                Toast.makeText(this, "请先启动 Shizuku 的 ADB 模式，再回到这里启动代理", Toast.LENGTH_LONG).show();
                refresh();
                return;
            }
            if (Shizuku.checkSelfPermission() != 0) {
                Shizuku.requestPermission(8);
                return;
            }
            if (Shizuku.getUid() != 2000) {
                Toast.makeText(this, "需要 Shizuku 的 ADB 模式（UID 2000）", Toast.LENGTH_LONG).show();
                return;
            }
            Intent intent = new Intent(this, RemoteAgentService.class).setAction(RemoteAgentService.ACTION_START);
            startForegroundService(intent);
            stateText.setText("正在启动受测端代理…");
        } catch (Throwable e) {
            Toast.makeText(this, "启动失败：" + e.getClass().getSimpleName(), Toast.LENGTH_LONG).show();
        }
        handler.postDelayed(this::refresh, 300);
    }

    private void stopAgent() {
        try { stopService(new Intent(this, RemoteAgentService.class)); } catch (Throwable ignored) {}
        handler.postDelayed(this::refresh, 250);
    }

    @Override protected void onResume() { super.onResume(); handler.removeCallbacks(poll); handler.post(poll); }
    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        try { Shizuku.removeRequestPermissionResultListener(permit); } catch (Throwable ignored) {}
        super.onDestroy();
    }
}
