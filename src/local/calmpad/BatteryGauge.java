package local.calmpad;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.BatteryManager;

/**
 * Reads the battery broadcast and turns signed battery current into two
 * independent values: discharge power and charge power.
 *
 * HONOR MagicOS reports CURRENT_NOW and CHARGE_COUNTER in milli-units while
 * Android documents micro-units. For that known ROM, a reading whose implied
 * full-charge capacity is implausibly small is calibrated by 1000. A normal
 * device, and a fixed MagicOS build that reports correct units, is untouched.
 */
public final class BatteryGauge {
    public static final double POWER_EPSILON_W = 0.005;

    public static final class Reading {
        public long atMs;
        public float temperatureC = -1f;
        public float percent = -1f;
        public float voltageV = -1f;
        public int plugged;
        public int status = BatteryManager.BATTERY_STATUS_UNKNOWN;
        public double currentMa = Double.NaN;
        public double netW = Double.NaN;
        public double dischargeW = Double.NaN;
        public double chargeW = Double.NaN;
        public boolean unitCalibrated;
    }

    private BatteryGauge() {
    }

    public static Reading read(Context context) {
        Reading r = new Reading();
        r.atMs = System.currentTimeMillis();
        try {
            Intent battery = context.registerReceiver(null,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (battery != null) {
                r.temperatureC = battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
                int scale = Math.max(1, battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
                r.percent = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100f / scale;
                r.voltageV = battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / 1000f;
                r.plugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
                r.status = battery.getIntExtra(BatteryManager.EXTRA_STATUS,
                        BatteryManager.BATTERY_STATUS_UNKNOWN);
            }
        } catch (Throwable ignored) {
        }
        BatteryManager bm = context.getSystemService(BatteryManager.class);
        if (bm == null) return r;
        int rawCurrent = Integer.MIN_VALUE;
        int counter = Integer.MIN_VALUE;
        try {
            rawCurrent = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            counter = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
        } catch (Throwable ignored) {
        }
        boolean milliScaled = isKnownMilliReportingRom(context)
                && chargeCounterLooksMilliScaled(counter, Math.round(r.percent));
        r.unitCalibrated = milliScaled;
        if (rawCurrent != Integer.MIN_VALUE) {
            // MagicOS's value is already mA; the Android API documents microamps.
            r.currentMa = milliScaled ? rawCurrent : rawCurrent / 1000.0;
            if (r.voltageV > 0) r.netW = r.currentMa * r.voltageV / 1000.0;
        }
        if (Double.isFinite(r.netW)) {
            if (r.netW > POWER_EPSILON_W) {
                r.chargeW = r.netW;
            } else if (r.netW < -POWER_EPSILON_W) {
                r.dischargeW = -r.netW;
            } else if (r.plugged != 0) {
                r.chargeW = 0.0;
            } else {
                r.dischargeW = 0.0;
            }
        }
        return r;
    }

    private static boolean isKnownMilliReportingRom(Context context) {
        try {
            PackageManager pm = context.getPackageManager();
            return pm.hasSystemFeature("com.hihonor.software.features.honor")
                    || pm.hasSystemFeature("com.hihonor.system.feature");
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean chargeCounterLooksMilliScaled(int counter, int percent) {
        if (counter <= 0 || percent <= 0) return false;
        long impliedFullCapacity = (long) counter * 100L / percent;
        return impliedFullCapacity < 100_000L;
    }

    public static String plugLabel(int plugged) {
        switch (plugged) {
            case BatteryManager.BATTERY_PLUGGED_AC:
                return "交流电源";
            case BatteryManager.BATTERY_PLUGGED_USB:
                return "USB 供电";
            case BatteryManager.BATTERY_PLUGGED_WIRELESS:
                return "无线充电";
            case BatteryManager.BATTERY_PLUGGED_DOCK:
                return "底座供电";
            default:
                return "电池供电";
        }
    }
}
