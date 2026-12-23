package local.calmpad.bench;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import android.util.Log;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import local.calmpad.BatteryGauge;
import local.calmpad.GpuEngine;

/**
 * Headless device test for the Ignite compute engine.
 *
 * am instrument -w -e mode quick local.calmpad.bench/.GpuBenchInstrumentation
 * am instrument -w -e mode stress -e stress_ms 3000 local.calmpad.bench/.GpuBenchInstrumentation
 */
public class GpuBenchInstrumentation extends Instrumentation {
    private static final String TAG = "IgniteBench";
    private Bundle arguments;

    @Override
    public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        this.arguments = arguments;
        start();
    }

    @Override
    public void onStart() {
        final Bundle arguments = this.arguments;
        new Thread(() -> {
            Bundle out = new Bundle();
            GpuEngine engine = new GpuEngine();
            try {
                String mode = arguments == null ? "quick" : arguments.getString("mode", "quick");
                engine.open();
                GpuEngine.Info info = engine.info();
                out.putString("gpu", info.renderer);
                out.putString("gl", info.version);
                out.putString("short_gl", info.shortVersion);
                out.putString("glsl", info.shadingLanguage);
                out.putInt("max_invocations", info.maxWorkGroupInvocations);
                Log.i(TAG, "GPU=" + info.renderer + " | " + info.version
                        + " | maxInvocations=" + info.maxWorkGroupInvocations);
                if ("battery".equals(mode)) {
                    addBattery(out);
                } else if ("stress".equals(mode)) {
                    long duration = 5000L;
                    try {
                        Object rawDuration = arguments.get("stress_ms");
                        if (rawDuration != null) {
                            duration = Long.parseLong(String.valueOf(rawDuration));
                        }
                    } catch (Exception ignored) {
                    }
                    GpuEngine.Mode kernel = GpuEngine.DEFAULT_MODE;
                    if (arguments.containsKey("kernel_op") || arguments.containsKey("kernel_width")
                            || arguments.containsKey("kernel_half")) {
                        String op = arguments.getString("kernel_op", "MADD");
                        int width = Integer.parseInt(arguments.getString("kernel_width", "4"));
                        boolean half = Boolean.parseBoolean(
                                arguments.getString("kernel_half", "false"));
                        kernel = new GpuEngine.Mode(op, width, half);
                    }
                    GpuEngine.StressResult stress = engine.runStress(kernel, duration, null,
                            new AtomicBoolean(false));
                    addStress(out, stress);
                } else {
                    GpuEngine.QuickResult quick = engine.runQuick(null, new AtomicBoolean(false));
                    out.putString("fp32_gflops", format(quick.fp32.gflops));
                    out.putString("fp32_variability_pct", format(quick.fp32.variabilityPct));
                    out.putString("fp32_min_gflops", format(quick.fp32.minGflops));
                    out.putString("fp32_max_gflops", format(quick.fp32.maxGflops));
                    out.putBoolean("fp32_verified", quick.fp32.verified);
                    out.putString("half_mediump_gflops", format(quick.half.gflops));
                    out.putString("half_variability_pct", format(quick.half.variabilityPct));
                    out.putBoolean("half_verified", quick.half.verified);
                    out.putString("matrix_gflops", format(quick.matrix.gflops));
                    out.putString("matrix_variability_pct", format(quick.matrix.variabilityPct));
                    out.putBoolean("matrix_verified", quick.matrix.verified);
                    out.putString("integer_gops", format(quick.integer.gflops));
                    out.putString("integer_variability_pct",
                            format(quick.integer.variabilityPct));
                    out.putBoolean("integer_verified", quick.integer.verified);
                    out.putString("bandwidth_gbs", format(quick.bandwidth.gbPerSec));
                    out.putString("bandwidth_variability_pct",
                            format(quick.bandwidth.variabilityPct));
                    out.putBoolean("bandwidth_verified", quick.bandwidth.verified);
                    out.putString("ops_per_round", Long.toString(quick.fp32.opsPerRound));
                    out.putString("bytes_per_pass",
                            Long.toString(quick.bandwidth.bytesPerPass));
                    addBattery(out);
                    Log.i(TAG, "QUICK " + out.toString());
                }
                finish(Activity.RESULT_OK, out);
            } catch (Throwable t) {
                Log.e(TAG, "Benchmark failed", t);
                out.putString("error", Log.getStackTraceString(t));
                finish(Activity.RESULT_CANCELED, out);
            } finally {
                engine.close();
            }
        }, "ignite-headless-bench").start();
    }

    private static void addStress(Bundle out, GpuEngine.StressResult stress) {
        out.putString("samples", Integer.toString(stress.samples.size()));
        out.putString("duration_ms", Long.toString(stress.durationMs));
        out.putString("peak_gflops", format(stress.peakGflops));
        out.putString("average_gflops", format(stress.averageGflops));
        out.putString("tail_gflops", format(stress.tailGflops));
        out.putString("retention_pct", format(stress.retentionPct));
        out.putBoolean("verified", stress.verified);
        out.putBoolean("cancelled", stress.cancelled);
        out.putString("mode", stress.modeLabel);
        StringBuilder series = new StringBuilder();
        for (GpuEngine.StressSample sample : stress.samples) {
            if (series.length() > 0) series.append(',');
            series.append(sample.elapsedMs).append(':').append(format(sample.gflops));
        }
        out.putString("series", series.toString());
        Log.i(TAG, "STRESS " + out.toString());
    }

    private void addBattery(Bundle out) {
        BatteryGauge.Reading b = BatteryGauge.read(getTargetContext());
        out.putBoolean("battery_unit_calibrated", b.unitCalibrated);
        out.putString("battery_current_ma", format(b.currentMa));
        out.putString("battery_net_w", format(b.netW));
        out.putString("battery_discharge_w", format(b.dischargeW));
        out.putString("battery_charge_w", format(b.chargeW));
        out.putString("battery_voltage_v", format(b.voltageV));
        out.putString("battery_plugged", BatteryGauge.plugLabel(b.plugged)
                + " (" + b.plugged + ")");
        out.putString("battery_status", Integer.toString(b.status));
        boolean checks = BatteryGauge.chargeCounterLooksMilliScaled(10987, 91)
                && BatteryGauge.chargeCounterLooksMilliScaled(6978, 100)
                && !BatteryGauge.chargeCounterLooksMilliScaled(3500000, 50)
                && !BatteryGauge.chargeCounterLooksMilliScaled(71000, 1);
        out.putBoolean("battery_calibration_checks", checks);
    }

    private static String format(double value) {
        return String.format(Locale.US, "%.3f", value);
    }
}
