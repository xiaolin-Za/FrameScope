package local.calmpad;

import java.util.Arrays;

/** Pure statistics over Choreographer frame timestamps (nanoseconds, monotonic). */
final class FramePacing {
    private FramePacing() {}

    static final class Result {
        final int frames;
        final double durationMs;
        final double framesPerSecond;
        final double averageMs;
        final double medianMs;
        final double p95Ms;
        final double maxMs;
        final int longIntervals;

        Result(int frames, double durationMs, double framesPerSecond, double averageMs,
               double medianMs, double p95Ms, double maxMs, int longIntervals) {
            this.frames = frames;
            this.durationMs = durationMs;
            this.framesPerSecond = framesPerSecond;
            this.averageMs = averageMs;
            this.medianMs = medianMs;
            this.p95Ms = p95Ms;
            this.maxMs = maxMs;
            this.longIntervals = longIntervals;
        }
    }

    static Result analyze(long[] timestamps) {
        if (timestamps == null || timestamps.length < 3) return null;
        int intervals = timestamps.length - 1;
        long totalNs = timestamps[timestamps.length - 1] - timestamps[0];
        if (totalNs <= 0) return null;
        double[] ms = new double[intervals];
        for (int i = 0; i < intervals; i++) {
            long ns = timestamps[i + 1] - timestamps[i];
            if (ns <= 0) return null;
            ms[i] = ns / 1_000_000.0;
        }
        Arrays.sort(ms);
        double median = (intervals & 1) == 0
                ? (ms[intervals / 2 - 1] + ms[intervals / 2]) / 2.0
                : ms[intervals / 2];
        int p95Index = (int) Math.ceil(intervals * 0.95) - 1;
        p95Index = Math.max(0, Math.min(intervals - 1, p95Index));
        int longIntervals = 0;
        if (median > 0.0) for (double value : ms) {
            double ratio = value / median;
            if (ratio >= 1.5) longIntervals++;
        }
        return new Result(timestamps.length, totalNs / 1_000_000.0,
                intervals * 1_000_000_000.0 / totalNs,
                totalNs / (double) intervals / 1_000_000.0,
                median, ms[p95Index], ms[intervals - 1], longIntervals);
    }
}
