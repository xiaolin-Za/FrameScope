package local.calmpad;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;

/**
 * User-visible foreground logger that records only while external power is
 * delivering a positive net current into the battery. It is independent of the
 * battery page and of the manual performance recorder.
 */
public final class ChargeLogService extends Service {
    static final String PREF_AUTO = "charge_auto_record";
    static final String ACTION_ENABLE = "enable";
    static final String ACTION_DISABLE = "disable";
    static final int NOTIFY_ID = 83;

    static volatile ChargeLogService instance;
    static volatile File activeFile;
    static volatile int samples;
    static volatile double latestWatts = Double.NaN;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private BufferedWriter writer;
    private int segmentSamples;
    private int misses;
    private long segmentStartMono;
    private PowerManager.WakeLock wakeLock;
    private boolean destroyed, receiverRegistered;

    static boolean isEnabled(Context context) {
        return context.getSharedPreferences("rules", Context.MODE_PRIVATE)
                .getBoolean(PREF_AUTO, true);
    }

    /** Start or restart the always-visible recorder from a foreground activity. */
    static void ensure(Context context) {
        if (!isEnabled(context)) return;
        context.startForegroundService(new Intent(context, ChargeLogService.class)
                .setAction(ACTION_ENABLE));
    }

    static void disable(Context context) {
        context.getSharedPreferences("rules", Context.MODE_PRIVATE)
                .edit().putBoolean(PREF_AUTO, false).apply();
        context.stopService(new Intent(context, ChargeLogService.class));
    }

    static boolean isRecording() { return activeFile != null; }

    static File[] chargeFiles(Context context) {
        File[] fs = context.getFilesDir().listFiles((dir, name) ->
                name.matches("charge-[0-9]+\\.csv"));
        if (fs == null) return new File[0];
        java.util.Arrays.sort(fs, (x, y) -> y.getName().compareTo(x.getName()));
        return fs;
    }

    /** Wall-clock start embedded in a charge-<epoch>.csv file name. */
    static long fileTimestamp(File f) {
        try {
            String name = f.getName();
            return Long.parseLong(name.substring(name.lastIndexOf('-') + 1, name.lastIndexOf('.')));
        } catch (Exception ignored) {
            return 0L;
        }
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (destroyed) return;
            sample();
            handler.postDelayed(this, 1000);
        }
    };

    private final BroadcastReceiver powerChange = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (destroyed) return;
            String action = intent == null ? null : intent.getAction();
            if (Intent.ACTION_POWER_CONNECTED.equals(action)) acquireWake();
            sample();
            if (Intent.ACTION_POWER_DISCONNECTED.equals(action)) finishSegment();
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        prefs = getSharedPreferences("rules", MODE_PRIVATE);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.createNotificationChannel(new NotificationChannel("charge_auto",
                    "自动充电记录", NotificationManager.IMPORTANCE_LOW));
        }
        PowerManager pm = getSystemService(PowerManager.class);
        if (pm != null) {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FrameScope:charge-record");
            wakeLock.setReferenceCounted(false);
        }
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_POWER_CONNECTED);
        filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
        try {
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(powerChange, filter, Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(powerChange, filter);
            receiverRegistered = true;
        } catch (Throwable ignored) {}
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (prefs == null) prefs = getSharedPreferences("rules", MODE_PRIVATE);
        String action = intent == null ? null : intent.getAction();
        if (ACTION_DISABLE.equals(action)) {
            prefs.edit().putBoolean(PREF_AUTO, false).apply();
            finishSegment();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!prefs.getBoolean(PREF_AUTO, true)) {
            finishSegment();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }
        startForeground(NOTIFY_ID, notification("正在检查充电状态…"));
        handler.removeCallbacks(tick);
        sample();
        handler.postDelayed(tick, 1000);
        return START_STICKY;
    }

    private Notification notification(String detail) {
        Intent disable = new Intent(this, ChargeLogService.class).setAction(ACTION_DISABLE);
        PendingIntent stop = PendingIntent.getService(this, 3, disable, PendingIntent.FLAG_IMMUTABLE);
        PendingIntent open = PendingIntent.getActivity(this, 4,
                new Intent(this, Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "charge_auto")
                .setSmallIcon(getApplicationInfo().icon)
                .setContentTitle("帧迹 · 自动充电记录")
                .setContentText(detail)
                .setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "停止自动记录", stop).build())
                .setOngoing(true).build();
    }

    private void updateNotification(String detail) {
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.notify(NOTIFY_ID, notification(detail));
        } catch (Throwable ignored) {}
    }

    private void acquireWake() {
        try {
            if (wakeLock != null && !wakeLock.isHeld()) wakeLock.acquire();
        } catch (Throwable ignored) {}
    }

    private void releaseWake() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        } catch (Throwable ignored) {}
    }

    private void sample() {
        if (destroyed) return;
        BatteryGauge.Reading r = BatteryGauge.read(this);
        boolean plugged = r.plugged != 0;
        if (plugged) acquireWake();
        else releaseWake();
        boolean charging = Double.isFinite(r.chargeW) && r.chargeW > BatteryGauge.POWER_EPSILON_W;
        if (charging) {
            misses = 0;
            append(r);
        } else if (plugged && activeFile != null) {
            // Charger current can briefly dip near zero when system load
            // changes. Keep the segment through a short dip, but write a
            // zero-current row so history never counts that gap as charging.
            if (misses == 0) writeGap(r);
            misses++;
            if (misses >= 6) finishSegment();
        } else {
            finishSegment();
        }
        latestWatts = charging ? r.chargeW : Double.NaN;
        String detail;
        if (charging) {
            detail = "正在记录充电 · " + String.format(java.util.Locale.US, "%.2f W", r.chargeW)
                    + " · " + segmentSamples + " 个样本";
        } else if (plugged) {
            detail = "已接入电源，等待正向充电电流";
        } else {
            detail = "等待插入电源；正向充电时自动记录";
        }
        updateNotification(detail);
    }

    private void append(BatteryGauge.Reading r) {
        if (writer == null && !startSegment()) return;
        Sample s = new Sample();
        s.time = Math.max(0L, SystemClock.elapsedRealtime() - segmentStartMono);
        s.app = "";
        if (r.temperatureC >= 0f) s.v[8] = r.temperatureC;
        if (Double.isFinite(r.netW)) s.v[9] = (float) r.netW;
        if (r.percent >= 0f) s.v[10] = r.percent;
        s.v[13] = r.plugged == 0 ? 0f : 1f;
        if (r.voltageV > 0f) s.v[31] = r.voltageV;
        if (Double.isFinite(r.currentMa)) s.v[32] = (float) r.currentMa;
        try {
            writer.write(s.csv());
            writer.newLine();
            writer.flush();
            segmentSamples++;
            samples = segmentSamples;
        } catch (Throwable t) {
            finishSegment();
        }
    }

    private void writeGap(BatteryGauge.Reading r) {
        if (writer == null) return;
        Sample s = new Sample();
        s.time = Math.max(0L, SystemClock.elapsedRealtime() - segmentStartMono);
        s.app = "";
        if (r.temperatureC >= 0f) s.v[8] = r.temperatureC;
        if (Double.isFinite(r.netW)) s.v[9] = (float) r.netW;
        if (r.percent >= 0f) s.v[10] = r.percent;
        s.v[13] = 1f;
        if (r.voltageV > 0f) s.v[31] = r.voltageV;
        s.v[32] = 0f;
        try {
            writer.write(s.csv());
            writer.newLine();
            writer.flush();
        } catch (Throwable t) {
            finishSegment();
        }
    }

    private boolean startSegment() {
        try {
            long stamp = System.currentTimeMillis();
            File f = new File(getFilesDir(), "charge-" + stamp + ".csv");
            while (f.exists()) {
                stamp++;
                f = new File(getFilesDir(), "charge-" + stamp + ".csv");
            }
            writer = new BufferedWriter(new FileWriter(f));
            writer.write(Sample.columns);
            writer.newLine();
            writer.flush();
            segmentStartMono = SystemClock.elapsedRealtime();
            segmentSamples = 0;
            misses = 0;
            samples = 0;
            activeFile = f;
            return true;
        } catch (Throwable t) {
            writer = null;
            activeFile = null;
            return false;
        }
    }

    private void finishSegment() {
        try {
            if (writer != null) writer.close();
        } catch (Throwable ignored) {}
        File f = activeFile;
        if (f != null && segmentSamples < 2) {
            try { f.delete(); } catch (Throwable ignored) {}
        }
        writer = null;
        activeFile = null;
        segmentSamples = 0;
        misses = 0;
        samples = 0;
    }

    @Override public void onDestroy() {
        destroyed = true;
        handler.removeCallbacksAndMessages(null);
        if (receiverRegistered) {
            try { unregisterReceiver(powerChange); } catch (Throwable ignored) {}
            receiverRegistered = false;
        }
        finishSegment();
        releaseWake();
        instance = null;
        super.onDestroy();
    }
}
