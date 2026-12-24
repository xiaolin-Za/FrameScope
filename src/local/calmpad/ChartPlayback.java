package local.calmpad;

/**
 * Pure playback rules used by the live charts. Keeping the timing and
 * interpolation here lets the same behaviour be checked without Android.
 */
final class ChartPlayback {
    static final long MIN_DELAY_MS = 500L;
    static final long MAX_DELAY_MS = 5000L;

    private ChartPlayback() {}

    /**
     * A stream sampled every I milliseconds needs one full interval in the
     * buffer to interpolate without stopping or guessing ahead. Faster streams
     * still keep the requested half-second buffer.
     */
    static long delayFor(long intervalMs) {
        long interval = Math.max(0L, intervalMs);
        return Math.max(MIN_DELAY_MS, Math.min(MAX_DELAY_MS, interval));
    }

    static float lerp(float from, float to, float fraction) {
        if (fraction <= 0f) return from;
        if (fraction >= 1f) return to;
        if (!Float.isFinite(from) || !Float.isFinite(to)) return Float.NaN;
        return from + (to - from) * fraction;
    }

    /** A fractional sample index: between {@code index} and the next sample. */
    static final class Frame {
        final int index;
        final float fraction;
        final float position;

        Frame(int index, float fraction, float position) {
            this.index = index;
            this.fraction = fraction;
            this.position = position;
        }
    }

    /**
     * Finds the point of a timestamped series that was due at {@code target}.
     * The result never extrapolates past the last sample that has arrived.
     */
    static Frame locate(long[] stamps, int count, long target) {
        if (count <= 0) return new Frame(0, 0f, 0f);
        count = Math.min(count, stamps.length);
        if (count == 1 || target <= stamps[0]) return new Frame(0, 0f, 0f);
        if (target >= stamps[count - 1]) {
            return new Frame(count - 1, 0f, count - 1f);
        }
        for (int i = 0; i < count - 1; i++) {
            if (target < stamps[i + 1]) {
                long span = stamps[i + 1] - stamps[i];
                float fraction = span <= 0L ? 1f
                        : (float) (target - stamps[i]) / (float) span;
                fraction = Math.max(0f, Math.min(1f, fraction));
                return new Frame(i, fraction, i + fraction);
            }
        }
        return new Frame(count - 1, 0f, count - 1f);
    }

    static float valueAt(float[] values, int count, Frame frame) {
        if (count <= 0 || values.length == 0) return Float.NaN;
        int i = Math.max(0, Math.min(count - 1, frame.index));
        if (frame.fraction <= 0f || i + 1 >= count) return values[i];
        return lerp(values[i], values[i + 1], frame.fraction);
    }
}
