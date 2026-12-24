package local.calmpad;

import java.util.Arrays;
import java.util.Locale;

/** Pure thresholds and formatting for the process table's high-usage accents. */
final class ProcHighlight {
    static final int CPU = 1;
    static final int MEMORY = 2;
    static final int NETWORK = 4;

    static final double MIN_CPU_PERCENT = 10.0;
    static final double MIN_MEMORY_KIB = 256.0 * 1024.0;
    static final double MIN_NETWORK_BYTES_PER_SECOND = 16.0 * 1024.0;
    static final int TOP_PER_CATEGORY = 3;

    private ProcHighlight() {}

    /**
     * Highlights up to three eligible leaders in each category. Ties at the
     * cutoff are kept; a low idle value below its floor is never highlighted.
     */
    static int[] masks(double[] cpu, double[] memoryKiB, double[] networkBps) {
        return masks(cpu, memoryKiB, networkBps, null);
    }

    /**
     * Network counters are per UID, so its top three are ranked by distinct
     * UID; every process sharing a winning UID gets the same network accent.
     */
    static int[] masks(double[] cpu, double[] memoryKiB, double[] networkBps, int[] uids) {
        int n = cpu.length;
        if (memoryKiB.length != n || networkBps.length != n) {
            throw new IllegalArgumentException("usage arrays differ in length");
        }
        if (uids != null && uids.length != n) {
            throw new IllegalArgumentException("UID array differs in length");
        }
        int[] result = new int[n];
        double cpuCutoff = cutoff(cpu, MIN_CPU_PERCENT);
        double memoryCutoff = cutoff(memoryKiB, MIN_MEMORY_KIB);
        for (int i = 0; i < n; i++) {
            if (eligible(cpu[i], cpuCutoff)) result[i] |= CPU;
            if (eligible(memoryKiB[i], memoryCutoff)) result[i] |= MEMORY;
        }
        if (uids == null) {
            double networkCutoff = cutoff(networkBps, MIN_NETWORK_BYTES_PER_SECOND);
            for (int i = 0; i < n; i++) {
                if (eligible(networkBps[i], networkCutoff)) result[i] |= NETWORK;
            }
        } else {
            int[] uniqueUids = new int[n];
            double[] uniqueNet = new double[n];
            int uniqueCount = 0;
            for (int i = 0; i < n; i++) {
                int position = -1;
                for (int j = 0; j < uniqueCount; j++) {
                    if (uniqueUids[j] == uids[i]) { position = j; break; }
                }
                if (position < 0) {
                    uniqueUids[uniqueCount] = uids[i];
                    uniqueNet[uniqueCount] = networkBps[i];
                    uniqueCount++;
                } else if (networkBps[i] > uniqueNet[position]) {
                    uniqueNet[position] = networkBps[i];
                }
            }
            double networkCutoff = cutoff(Arrays.copyOf(uniqueNet, uniqueCount),
                    MIN_NETWORK_BYTES_PER_SECOND);
            for (int i = 0; i < n; i++) {
                for (int j = 0; j < uniqueCount; j++) {
                    if (uniqueUids[j] == uids[i]) {
                        if (eligible(uniqueNet[j], networkCutoff)) result[i] |= NETWORK;
                        break;
                    }
                }
            }
        }
        return result;
    }

    private static boolean eligible(double value, double cutoff) {
        return Double.isFinite(value) && !Double.isNaN(cutoff) && value >= cutoff;
    }

    private static double cutoff(double[] values, double minimum) {
        double[] eligible = new double[values.length];
        int count = 0;
        for (double value : values) {
            if (Double.isFinite(value) && value >= minimum) eligible[count++] = value;
        }
        if (count == 0) return Double.NaN;
        Arrays.sort(eligible, 0, count);
        return eligible[Math.max(0, count - TOP_PER_CATEGORY)];
    }

    /** Human-readable transfer rate for the narrow 网络 column. */
    static String formatRate(double bytesPerSecond) {
        if (!Double.isFinite(bytesPerSecond) || bytesPerSecond < 0.0) return "—";
        if (bytesPerSecond < 1.0) return "0 KB/s";
        if (bytesPerSecond < 1024.0) return "<1 KB/s";
        double kb = bytesPerSecond / 1024.0;
        if (kb < 1024.0) return kb < 10.0 ? String.format(Locale.US, "%.1f KB/s", kb)
                : String.format(Locale.US, "%.0f KB/s", kb);
        double mb = kb / 1024.0;
        if (mb < 1024.0) return mb < 10.0 ? String.format(Locale.US, "%.1f MB/s", mb)
                : String.format(Locale.US, "%.0f MB/s", mb);
        double gb = mb / 1024.0;
        return String.format(Locale.US, "%.1f GB/s", gb);
    }
}
