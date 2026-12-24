package local.calmpad.remote.host;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** CSV export for USB measurements. It contains no serial number, IMEI or account. */
final class TelemetryCsv {
    static final String HEADER = "elapsed_ms,epoch_ms,app,layer,fps,frame_avg_ms,frame_p95_ms,"
            + "frame_p99_ms,low1_fps,frame_jitter_ms,frames,cpu_pct,gpu_pct,available_GiB,"
            + "cpu_C,gpu_C,battery_C,battery_pct,max_cpu_MHz,power_W,app_rss_MiB,"
            + "background_processes,background_top,power_state";

    private TelemetryCsv() {}

    static void write(Path path, List<Telemetry> samples) throws IOException {
        try (BufferedWriter w = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            w.write('\uFEFF');
            w.write(HEADER);
            w.newLine();
            for (Telemetry t : samples) {
                w.write(String.valueOf(t.elapsedMs));
                w.write(',');
                w.write(String.valueOf(t.epochMs));
                w.write(',');
                w.write(csv(t.app));
                w.write(',');
                w.write(csv(t.layer));
                for (double value : new double[]{t.fps, t.frameMs, t.p95Ms, t.p99Ms,
                        t.low1Fps, t.jitterMs}) {
                    w.write(',');
                    w.write(number(value, 3));
                }
                w.write(',');
                w.write(String.valueOf(t.frameCount));
                for (double value : new double[]{t.cpuPct, t.gpuPct, t.availableGiB,
                        t.cpuTempC, t.gpuTempC, t.batteryTempC, t.batteryPct, t.maxCpuMHz, t.powerW}) {
                    w.write(',');
                    w.write(number(value, 3));
                }
                w.write(',');
                w.write(number(t.appRssMiB, 3));
                w.write(',');
                w.write(String.valueOf(t.backgroundProcesses));
                w.write(',');
                w.write(csv(t.backgroundTop));
                w.write(',');
                w.write(csv(t.powerState));
                w.newLine();
            }
        }
    }

    private static String number(double value, int digits) {
        if (!Double.isFinite(value)) return "";
        return String.format(Locale.US, "%." + digits + "f", value);
    }

    private static String csv(String value) {
        if (value == null) return "";
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
