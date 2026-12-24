package local.calmpad;

import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 温度提示的共同规则：阈值、开关、回差和本机告警记录。 */
final class ThermalAlerts {
    static final int CPU = 6, GPU = 7, BATTERY = 8;
    static final int[] IDS = {CPU, GPU, BATTERY};
    static final String[] NAMES = {"CPU 温度", "GPU 温度", "电池温度"};
    static final int HYSTERESIS = 2;
    static final long RETRIGGER_MS = 20000L;
    static final int LOG_LIMIT = 12;

    private ThermalAlerts() {
    }

    static boolean enabled(SharedPreferences pref, int id) {
        String key = "alert_enabled_" + id;
        if (pref.contains(key)) return pref.getBoolean(key, false);
        // 3.5.0 及之前用 warn{id}=200 表示关闭；先读旧值，旧设置不丢。
        return pref.getInt("warn" + id, 200) < 200;
    }

    static int threshold(SharedPreferences pref, int id) {
        String key = "alert_level_" + id;
        if (pref.contains(key)) return clampLevel(pref.getInt(key, defaultLevel(id)), id);
        int old = pref.getInt("warn" + id, 200);
        return old < 200 ? clampLevel(old, id) : defaultLevel(id);
    }

    static int defaultLevel(int id) {
        return id == BATTERY ? 45 : 90;
    }

    static int minLevel(int id) {
        return 25;
    }

    static int maxLevel(int id) {
        return id == BATTERY ? 60 : 105;
    }

    static int clampLevel(int level, int id) {
        return Math.max(minLevel(id), Math.min(maxLevel(id), level));
    }

    static void setEnabled(SharedPreferences pref, int id, boolean on) {
        pref.edit().putBoolean("alert_enabled_" + id, on).apply();
    }

    static void setLevel(SharedPreferences pref, int id, int level) {
        pref.edit().putInt("alert_level_" + id, clampLevel(level, id)).apply();
    }

    static void resetDefaults(SharedPreferences pref) {
        SharedPreferences.Editor editor = pref.edit();
        for (int id : IDS) {
            editor.putBoolean("alert_enabled_" + id, false);
            editor.putInt("alert_level_" + id, defaultLevel(id));
        }
        editor.apply();
    }

    static String formatTemperature(float temperature) {
        return String.format(Locale.US, "%.1f°C", temperature);
    }

    static String shortName(int id) {
        return id == CPU ? "CPU" : id == GPU ? "GPU" : "电池";
    }

    static String logLine(int id, float temperature, int threshold) {
        String time = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date());
        return time + "    " + NAMES[id - CPU] + " " + formatTemperature(temperature)
                + "  ≥  " + threshold + "°C";
    }

    static void appendLog(SharedPreferences pref, int id, float temperature, int threshold) {
        String joined = logLine(id, temperature, threshold);
        String old = pref.getString("alert_log", "");
        if (!old.isEmpty()) joined += "\n" + old;
        String[] lines = joined.split("\n");
        StringBuilder out = new StringBuilder();
        int keep = Math.min(LOG_LIMIT, lines.length);
        for (int i = 0; i < keep; i++) {
            if (i > 0) out.append('\n');
            out.append(lines[i]);
        }
        pref.edit().putString("alert_log", out.toString()).apply();
    }
}
