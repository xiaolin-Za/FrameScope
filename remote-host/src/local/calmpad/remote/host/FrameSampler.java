package local.calmpad.remote.host;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads SurfaceFlinger presentation timestamps of the focused app's preferred layer. */
final class FrameSampler {
    static final class FrameReading {
        String app = "", layer = "";
        double fps = Double.NaN, frameMs = Double.NaN, p95Ms = Double.NaN, p99Ms = Double.NaN;
        double low1Fps = Double.NaN, jitterMs = Double.NaN;
        int frames = 0;
    }

    private static final Pattern FOCUS = Pattern.compile("mCurrentFocus=Window\\{[^\\n]*? u0 ([\\w.]+)/");
    private static final long WINDOW_NS = 1_100_000_000L;
    private static final long STALE_NS = 500_000_000L;
    private String previousLayer = "";
    private long previousMaxStamp = 0;
    private long lastAdvanceHostNs = 0;
    private String cachedPackage = "", cachedLayer = "";
    private long cachedAtNs = 0;

    FrameReading sample(AdbClient adb, AdbClient.Device device) {
        FrameReading out = new FrameReading();
        try {
            String focusText = adb.shell(device, "dumpsys window displays", 5000);
            Matcher focus = FOCUS.matcher(focusText);
            if (!focus.find()) return out;
            out.app = focus.group(1);
            String pkg = out.app;
            String layer = "";
            long hostNow = System.nanoTime();
            if (pkg.equals(cachedPackage) && hostNow - cachedAtNs < 3_000_000_000L) {
                layer = cachedLayer;
            } else {
                int rank = 0;
                String list = adb.shell(device, "dumpsys SurfaceFlinger --list", 6000);
                for (String line : list.split("\\R")) {
                    String row = line.trim();
                    if (!row.contains(pkg + "/")) continue;
                    Matcher m = Pattern.compile("(?:RequestedLayerState\\{)?(.+?#\\d+)(?:\\s|\\}|$)").matcher(row);
                    if (!m.find()) continue;
                    String name = m.group(1);
                    int score = name.contains("SurfaceView")
                            ? (name.contains("BLAST") ? 4 : 3)
                            : name.startsWith("VRI-") ? 2 : 0;
                    if (score > rank && name.length() < 300) { rank = score; layer = name; }
                }
                if (rank > 0) {
                    cachedPackage = pkg;
                    cachedLayer = layer;
                    cachedAtNs = hostNow;
                }
            }
            if (layer.isEmpty()) return out;
            out.layer = layer;
            String output = adb.shell(device,
                    "dumpsys SurfaceFlinger --latency " + AdbClient.shellQuote(layer), 6000);
            String[] lines = output.split("\\R");
            if (lines.length < 3) return out;

            List<Long> stamps = new ArrayList<>();
            for (String raw : lines) {
                String[] t = raw.trim().split("\\s+");
                if (t.length != 3) continue;
                long timestamp;
                try { timestamp = Long.parseLong(t[1]); }
                catch (NumberFormatException e) { continue; }
                if (timestamp > 0) stamps.add(timestamp);
            }
            if (stamps.size() < 2) return out;
            stamps.sort(Long::compareTo);
            long maxStamp = stamps.get(stamps.size() - 1);
            long advanceNow = System.nanoTime();
            if (!layer.equals(previousLayer)) {
                previousLayer = layer;
                previousMaxStamp = 0;
                lastAdvanceHostNs = 0;
            }
            if (previousMaxStamp == 0 || maxStamp > previousMaxStamp) {
                if (previousMaxStamp != 0) lastAdvanceHostNs = advanceNow;
                previousMaxStamp = maxStamp;
            } else if (lastAdvanceHostNs == 0 || advanceNow - lastAdvanceHostNs > STALE_NS) {
                // No new presented frame since the previous sample: do not report an old value.
                return out;
            }
            // The host and target monotonic clocks are unrelated. First observe the timestamp
            // advancing across two samples, then use the newest frame as the window reference.
            if (lastAdvanceHostNs == 0) return out;
            long latest = stamps.get(stamps.size() - 1);
            stamps.removeIf(stamp -> latest - stamp > WINDOW_NS);
            if (stamps.size() < 2) return out;
            long first = stamps.get(0), last = stamps.get(stamps.size() - 1);
            if (last - first < 30_000_000L) return out;
            double fps = (stamps.size() - 1) * 1_000_000_000d / (last - first);
            if (!(fps > 0 && fps <= 300)) return out;
            double[] intervals = new double[stamps.size() - 1];
            for (int i = 1; i < stamps.size(); i++)
                intervals[i - 1] = (stamps.get(i) - stamps.get(i - 1)) / 1_000_000d;
            Arrays.sort(intervals);
            out.frames = stamps.size();
            out.fps = fps;
            out.frameMs = 1000d / fps;
            out.p95Ms = percentile(intervals, .95);
            out.p99Ms = percentile(intervals, .99);
            if (out.p99Ms > 0) out.low1Fps = 1000d / out.p99Ms;
            double sum = 0;
            for (double v : intervals) sum += v;
            double mean = sum / intervals.length, variance = 0;
            for (double v : intervals) { double d = v - mean; variance += d * d; }
            out.jitterMs = Math.sqrt(variance / Math.max(1, intervals.length));
            return out;
        } catch (Exception ignored) {
            // Missing layer, unsupported SurfaceFlinger output or adb hiccup: unavailable.
            return out;
        }
    }

    private static double percentile(double[] sorted, double q) {
        if (sorted.length == 0) return Double.NaN;
        int idx = Math.min(sorted.length - 1, Math.max(0, (int) Math.ceil(sorted.length * q) - 1));
        return sorted[idx];
    }
}
