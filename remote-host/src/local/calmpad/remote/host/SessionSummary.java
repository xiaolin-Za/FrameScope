package local.calmpad.remote.host;

import java.util.List;

/** Small aggregate for the end-of-session summary. Windowed P99 is kept per sample in CSV. */
final class SessionSummary {
    final int samples, fpsSamples;
    final double averageFps, minimumFps, averageCpuPct, averageGpuPct;
    final double maxCpuTempC, maxGpuTempC, maxBatteryTempC;

    private SessionSummary(int samples, int fpsSamples, double averageFps, double minimumFps,
                           double averageCpuPct, double averageGpuPct,
                           double maxCpuTempC, double maxGpuTempC, double maxBatteryTempC) {
        this.samples = samples;
        this.fpsSamples = fpsSamples;
        this.averageFps = averageFps;
        this.minimumFps = minimumFps;
        this.averageCpuPct = averageCpuPct;
        this.averageGpuPct = averageGpuPct;
        this.maxCpuTempC = maxCpuTempC;
        this.maxGpuTempC = maxGpuTempC;
        this.maxBatteryTempC = maxBatteryTempC;
    }

    static SessionSummary of(List<Telemetry> samples) {
        int fpsN = 0;
        double fpsSum = 0, minFps = Double.NaN;
        int cpuN = 0, gpuN = 0;
        double cpuSum = 0, gpuSum = 0;
        double maxCpuT = Double.NaN, maxGpuT = Double.NaN, maxBatT = Double.NaN;
        for (Telemetry t : samples) {
            if (Double.isFinite(t.fps)) {
                fpsN++; fpsSum += t.fps;
                minFps = Double.isNaN(minFps) ? t.fps : Math.min(minFps, t.fps);
            }
            if (Double.isFinite(t.cpuPct)) { cpuN++; cpuSum += t.cpuPct; }
            if (Double.isFinite(t.gpuPct)) { gpuN++; gpuSum += t.gpuPct; }
            maxCpuT = max(maxCpuT, t.cpuTempC);
            maxGpuT = max(maxGpuT, t.gpuTempC);
            maxBatT = max(maxBatT, t.batteryTempC);
        }
        return new SessionSummary(samples.size(), fpsN,
                fpsN == 0 ? Double.NaN : fpsSum / fpsN, minFps,
                cpuN == 0 ? Double.NaN : cpuSum / cpuN,
                gpuN == 0 ? Double.NaN : gpuSum / gpuN,
                maxCpuT, maxGpuT, maxBatT);
    }

    private static double max(double a, double b) {
        if (!Double.isFinite(b)) return a;
        return Double.isFinite(a) ? Math.max(a, b) : b;
    }
}
