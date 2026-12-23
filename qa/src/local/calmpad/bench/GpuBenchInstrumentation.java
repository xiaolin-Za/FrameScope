package local.calmpad.bench;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import android.util.Log;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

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
                if ("stress".equals(mode)) {
                    long duration = 5000L;
                    try {
                        Object rawDuration = arguments.get("stress_ms");
                        if (rawDuration != null) {
                            duration = Long.parseLong(String.valueOf(rawDuration));
                        }
                    } catch (Exception ignored) {
                    }
                    GpuEngine.StressResult stress = engine.runStress(duration, null,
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
                    out.putString("bandwidth_gbs", format(quick.bandwidth.gbPerSec));
                    out.putString("bandwidth_variability_pct",
                            format(quick.bandwidth.variabilityPct));
                    out.putBoolean("bandwidth_verified", quick.bandwidth.verified);
                    out.putString("ops_per_round", Long.toString(quick.fp32.opsPerRound));
                    out.putString("bytes_per_pass",
                            Long.toString(quick.bandwidth.bytesPerPass));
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
        StringBuilder series = new StringBuilder();
        for (GpuEngine.StressSample sample : stress.samples) {
            if (series.length() > 0) series.append(',');
            series.append(sample.elapsedMs).append(':').append(format(sample.gflops));
        }
        out.putString("series", series.toString());
        Log.i(TAG, "STRESS " + out.toString());
    }

    private static String format(double value) {
        return String.format(Locale.US, "%.3f", value);
    }
}
