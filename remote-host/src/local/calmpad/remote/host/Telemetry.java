package local.calmpad.remote.host;

/** One read-only snapshot. NaN always means unavailable, never zero. */
final class Telemetry {
    final long epochMs;
    final long elapsedMs;
    final String app;
    final String layer;
    final double fps;
    final double frameMs;
    final double p95Ms;
    final double p99Ms;
    final double low1Fps;
    final double jitterMs;
    final int frameCount;
    final double cpuPct;
    final double gpuPct;
    final double availableGiB;
    final double cpuTempC;
    final double gpuTempC;
    final double batteryTempC;
    final double batteryPct;
    final double maxCpuMHz;
    final double powerW;
    final double appRssMiB;
    final int backgroundProcesses;
    final String backgroundTop;
    final String powerState;

    Telemetry(long epochMs, long elapsedMs, String app, String layer,
              double fps, double frameMs, double p95Ms, double p99Ms,
              double low1Fps, double jitterMs, int frameCount,
              double cpuPct, double gpuPct, double availableGiB,
              double cpuTempC, double gpuTempC, double batteryTempC,
              double batteryPct, double maxCpuMHz, double powerW,
              double appRssMiB, int backgroundProcesses, String backgroundTop, String powerState) {
        this.epochMs = epochMs;
        this.elapsedMs = elapsedMs;
        this.app = app == null ? "" : app;
        this.layer = layer == null ? "" : layer;
        this.fps = fps;
        this.frameMs = frameMs;
        this.p95Ms = p95Ms;
        this.p99Ms = p99Ms;
        this.low1Fps = low1Fps;
        this.jitterMs = jitterMs;
        this.frameCount = frameCount;
        this.cpuPct = cpuPct;
        this.gpuPct = gpuPct;
        this.availableGiB = availableGiB;
        this.cpuTempC = cpuTempC;
        this.gpuTempC = gpuTempC;
        this.batteryTempC = batteryTempC;
        this.batteryPct = batteryPct;
        this.maxCpuMHz = maxCpuMHz;
        this.powerW = powerW;
        this.appRssMiB = appRssMiB;
        this.backgroundProcesses = backgroundProcesses;
        this.backgroundTop = backgroundTop == null ? "" : backgroundTop;
        this.powerState = powerState == null ? "" : powerState;
    }
}
