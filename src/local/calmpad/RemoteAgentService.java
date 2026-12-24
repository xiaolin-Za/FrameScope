package local.calmpad;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.content.ComponentName;
import android.content.ServiceConnection;
import android.content.Context;
import android.content.SharedPreferences;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.Locale;
import local.calmpad.remote.RemoteWire;
import local.calmpad.remote.ProcessSummary;
import rikka.shizuku.Shizuku;

/**
 * Experimental installed-target relay. It only reads local metrics through the existing
 * Shizuku user service and serves them to the paired host over a PIN-protected TCP session.
 */
public final class RemoteAgentService extends Service {
    static final int NOTIFICATION_ID = 0x465252;
    static final String CHANNEL = "framescope_remote_agent";
    static final String ACTION_START = "local.calmpad.remote.START";
    static final String ACTION_STOP = "local.calmpad.remote.STOP";
    static volatile boolean running;
    static volatile String state = "未启动";
    static volatile String pin = "";
    static volatile String usbAddresses = "";
    static volatile String clientName = "";
    static final java.util.concurrent.atomic.AtomicLong sampleCount = new java.util.concurrent.atomic.AtomicLong();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Object clientLock = new Object();
    private ServerSocket server;
    private Thread acceptThread, sampleThread;
    private Socket client;
    private BufferedWriter clientOut;
    private volatile IBridge api;
    private boolean binding;
    private Sample.Reader reader;
    private Shizuku.UserServiceArgs args;
    private volatile long sampleOriginElapsed = 0;

    private final Shizuku.OnBinderReceivedListener arrived = () -> handler.post(this::connectShizuku);
    private final Shizuku.OnBinderDeadListener died = () -> handler.post(() -> {
        api = null; binding = false;
        if (running) state = "Shizuku 已断开，等待重连…";
    });
    private final Shizuku.OnRequestPermissionResultListener permit = (code, grant) ->
            handler.post(() -> { if (grant == android.content.pm.PackageManager.PERMISSION_GRANTED) connectShizuku(); });
    private final ServiceConnection conn = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            api = IBridge.Stub.asInterface(binder);
            binding = false;
            if (running) state = "Shizuku 已连接 · 等待主机连接";
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            api = null; binding = false;
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        args = new Shizuku.UserServiceArgs(new ComponentName(this, Bridge.class))
                .daemon(false).processNameSuffix("control").version(57);
        createChannel();
        startForeground(NOTIFICATION_ID, notification("受测端代理已启动，等待 Shizuku 连接"));
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                int result = checkCallingOrSelfPermission("android.permission.POST_NOTIFICATIONS");
                if (result != 0) state = "受测端已启动（通知权限未授权，仍可连接）";
            } catch (Throwable ignored) {}
        }
        Shizuku.addBinderReceivedListenerSticky(arrived);
        Shizuku.addBinderDeadListener(died);
        Shizuku.addRequestPermissionResultListener(permit);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!running) begin();
        return START_NOT_STICKY;
    }

    private void begin() {
        running = true;
        usbAddresses = findUsbAddresses();
        pin = String.format(Locale.US, "%06d", new SecureRandom().nextInt(1_000_000));
        state = "正在打开本地回传端口…";
        try {
            server = new ServerSocket();
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(RemoteWire.PORT));
        } catch (Throwable e) {
            running = false;
            state = "端口 " + RemoteWire.PORT + " 无法启动（可能被占用）";
            stopSelf();
            return;
        }
        reader = new Sample.Reader(this);
        sampleCount.set(0);
        acceptThread = new Thread(this::acceptLoop, "framescope-remote-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
        sampleThread = new Thread(this::sampleLoop, "framescope-remote-agent");
        sampleThread.setDaemon(true);
        sampleThread.start();
        connectShizuku();
        notifyText("受测端代理运行中 · PIN " + pin);
    }

    private void connectShizuku() {
        if (!running || api != null || binding) return;
        try {
            if (!Shizuku.pingBinder()) {
                state = "需要 Shizuku ADB 模式：请先启动并授权 Shizuku";
                return;
            }
            if (Shizuku.checkSelfPermission() != 0) {
                state = "等待 Shizuku 授权：返回主界面点连接，或点下方「请求授权」";
                try { Shizuku.requestPermission(8); } catch (Throwable ignored) {}
                return;
            }
            if (Shizuku.getUid() != 2000) {
                state = "Shizuku 不是 ADB 模式，无法读取帧率/系统指标";
                return;
            }
            binding = true;
            state = "正在连接 Shizuku 采样服务…";
            Shizuku.bindUserService(args, conn);
            handler.postDelayed(() -> {
                if (binding && api == null) { binding = false; state = "Shizuku 连接超时，正在重试…"; if (running) connectShizuku(); }
            }, 8000);
        } catch (Throwable e) {
            binding = false;
            state = "连接 Shizuku 失败：" + shortError(e);
        }
    }

    private void acceptLoop() {
        while (running) {
            Socket socket;
            try { socket = server.accept(); }
            catch (Throwable e) { if (running) state = "监听失败：" + shortError(e); break; }
            try {
                socket.setSoTimeout(6000);
                BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                BufferedWriter out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
                String hello = in.readLine();
                if (!("HELLO " + RemoteWire.VERSION + " " + pin).equals(hello)) {
                    out.write(RemoteWire.error("auth")); out.newLine(); out.flush(); socket.close();
                    state = "有主机尝试连接，但配对码不正确";
                    continue;
                }
                socket.setSoTimeout(0);
                synchronized (clientLock) {
                    closeClientLocked();
                    client = socket; clientOut = out;
                }
                sampleOriginElapsed = SystemClock.elapsedRealtime();
                sampleCount.set(0);
                out.write(RemoteWire.ok()); out.flush();
                clientName = "主机已连接";
                state = "正在向主机回传采样…";
                notifyText("主机已连接 · 正在回传本机性能");
                // Keep the input stream reader alive only to notice a graceful EOF.
                new Thread(() -> {
                    try { while (running && !socket.isClosed() && in.readLine() != null) {} }
                    catch (Throwable ignored) {}
                    synchronized (clientLock) {
                        if (client == socket) closeClientLocked();
                    }
                }, "framescope-remote-client-watch").start();
            } catch (Throwable e) {
                try { socket.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private void sampleLoop() {
        while (running) {
            long tick = SystemClock.elapsedRealtime();
            IBridge b = api;
            if (b != null) {
                try {
                    Sample s = reader.take(b, false, false, true);
                    RemoteWire.Sample r = new RemoteWire.Sample();
                    long origin = sampleOriginElapsed;
                    r.elapsedMs = origin > 0 ? Math.max(0, tick - origin) : 0;
                    r.epochMs = System.currentTimeMillis();
                    r.fps = s.v[0]; r.frameMs = s.v[12];
                    r.p95Ms = s.p95Ms; r.p99Ms = s.p99Ms; r.frames = s.frameCount;
                    r.low1Fps = s.low1Fps; r.jitterMs = s.jitterMs;
                    r.cpuPct = s.v[1]; r.gpuPct = s.v[2]; r.availableGiB = s.v[3];
                    r.cpuTempC = s.v[6]; r.gpuTempC = s.v[7]; r.batteryTempC = s.v[8];
                    r.batteryPct = s.v[10];
                    float maxMHz = Float.NaN;
                    for (int i = 15; i <= 22; i++) if (Float.isFinite(s.v[i])) maxMHz = Float.isNaN(maxMHz) ? s.v[i] : Math.max(maxMHz, s.v[i]);
                    r.maxCpuMHz = maxMHz;
                    r.powerW = s.v[9];
                    r.app = s.app == null ? "" : s.app;
                    r.layer = "";
                    r.powerState = powerLabel(s.v[9], s.v[13] != 0);
                    try {
                        ProcessSummary ps = ProcessSummary.analyze(b.call(9, "", 0), r.app);
                        r.appRssMiB = ps.appRssMiB;
                        r.backgroundProcesses = ps.backgroundProcesses;
                        r.backgroundTop = ps.backgroundTop;
                    } catch (Throwable ignored) {}
                    sampleCount.incrementAndGet();
                    synchronized (clientLock) {
                        if (clientOut != null) {
                            try { clientOut.write(RemoteWire.encodeSample(r)); clientOut.newLine(); clientOut.flush(); }
                            catch (Throwable e) { closeClientLocked(); state = "主机已断开 · 等待重新连接"; }
                        }
                    }
                    if (sampleCount.get() == 1) state = client == null ? "Shizuku 已连接 · 等待主机输入配对码" : state;
                } catch (Throwable e) {
                    state = "采样失败：" + shortError(e);
                }
            }
            long spent = SystemClock.elapsedRealtime() - tick;
            try { Thread.sleep(Math.max(80, 1000 - spent)); } catch (InterruptedException e) { break; }
        }
    }

    private void closeClientLocked() {
        try { if (clientOut != null) clientOut.close(); } catch (Throwable ignored) {}
        try { if (client != null) client.close(); } catch (Throwable ignored) {}
        client = null; clientOut = null; clientName = "";
    }

    private static String shortError(Throwable e) {
        String m = e.getMessage();
        return m == null || m.isEmpty() ? e.getClass().getSimpleName() : m;
    }

    private static String powerLabel(float watts, boolean plugged) {
        if (!Float.isFinite(watts)) return plugged ? "已接通（功率不可用）" : "电池供电（功率不可用）";
        if (watts > 0.005f) return "充电中";
        if (watts < -0.005f) return plugged ? "插电净放电" : "电池放电";
        return plugged ? "已接通未充放" : "电池供电";
    }

    private static String findUsbAddresses() {
        StringBuilder b = new StringBuilder();
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                String n = ni.getName().toLowerCase(Locale.ROOT);
                if (!(n.startsWith("rndis") || n.startsWith("ncm") || n.startsWith("usb"))) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address) || a.isLoopbackAddress()) continue;
                    if (b.length() > 0) b.append(", ");
                    b.append(a.getHostAddress()).append(":").append(RemoteWire.PORT);
                }
            }
        } catch (Throwable ignored) {}
        return b.toString();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            NotificationChannel ch = new NotificationChannel(CHANNEL, "帧迹 USB 远测", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("USB 远测受测端代理运行状态");
            nm.createNotificationChannel(ch);
        }
    }

    private Notification notification(String text) {
        Intent open = new Intent(this, RemoteConsoleActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(getApplicationInfo().icon)
                .setContentTitle("帧迹 · USB 远测受测端")
                .setContentText(text)
                .setContentIntent(pi)
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .build();
    }

    private void notifyText(String text) {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            nm.notify(NOTIFICATION_ID, notification(text));
        } catch (Throwable ignored) {}
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        running = false;
        try { Shizuku.removeBinderReceivedListener(arrived); } catch (Throwable ignored) {}
        try { Shizuku.removeBinderDeadListener(died); } catch (Throwable ignored) {}
        try { Shizuku.removeRequestPermissionResultListener(permit); } catch (Throwable ignored) {}
        try { if (server != null) server.close(); } catch (Throwable ignored) {}
        synchronized (clientLock) { closeClientLocked(); }
        if (acceptThread != null) acceptThread.interrupt();
        if (sampleThread != null) sampleThread.interrupt();
        handler.removeCallbacksAndMessages(null);
        try { if (api != null) Shizuku.unbindUserService(args, conn, true); } catch (Throwable ignored) {}
        api = null; binding = false;
        state = "已停止";
        usbAddresses = "";
        pin = "";
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
