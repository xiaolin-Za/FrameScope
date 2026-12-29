package local.calmpad;

public final class ChartPlaybackTest {
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
    private static void near(float actual, float expected, String label) {
        if (Float.isNaN(actual) || Math.abs(actual - expected) > 0.0001f) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }

    public static void main(String[] args) {
        check(ChartPlayback.delayFor(0L) == 500L, "empty interval gets minimum buffer");
        check(ChartPlayback.delayFor(-50L) == 500L, "negative interval gets minimum buffer");
        check(ChartPlayback.delayFor(250L) == 500L, "fast stream keeps half-second buffer");
        check(ChartPlayback.delayFor(500L) == 500L, "half-second stream fits one interval");
        check(ChartPlayback.delayFor(1000L) == 1000L, "one-second stream buffers one interval");
        check(ChartPlayback.delayFor(5000L) == 5000L, "slow stream keeps its interval");
        check(ChartPlayback.delayFor(60000L) == 5000L, "buffer is bounded");

        near(ChartPlayback.lerp(10f, 20f, 0f), 10f, "lerp start");
        near(ChartPlayback.lerp(10f, 20f, 0.25f), 12.5f, "lerp quarter");
        near(ChartPlayback.lerp(10f, 20f, 1f), 20f, "lerp end");
        check(Float.isNaN(ChartPlayback.lerp(Float.NaN, 20f, 0.5f)), "NaN gap is not invented");
        check(Float.isNaN(ChartPlayback.lerp(10f, Float.POSITIVE_INFINITY, 0.5f)), "infinite gap is not invented");
        check(Float.isNaN(ChartPlayback.lerp(Float.NaN, 20f, 0f)), "original NaN at start is preserved");
        near(ChartPlayback.lerp(Float.NaN, 20f, 1f), 20f, "valid endpoint is preserved");

        long[] stamps = {1000L, 1500L, 2200L};
        ChartPlayback.Frame start = ChartPlayback.locate(stamps, 3, 0L);
        check(start.index == 0 && start.fraction == 0f && start.position == 0f, "before first sample holds first");
        ChartPlayback.Frame quarter = ChartPlayback.locate(stamps, 3, 1125L);
        check(quarter.index == 0, "fractional sample index");
        near(quarter.fraction, 0.25f, "fraction is time based");
        near(quarter.position, 0.25f, "absolute fractional position");
        ChartPlayback.Frame exact = ChartPlayback.locate(stamps, 3, 1500L);
        check(exact.index == 1 && exact.fraction == 0f, "exact timestamp lands on sample");
        ChartPlayback.Frame late = ChartPlayback.locate(stamps, 3, 1800L);
        check(late.index == 1, "irregular interval second segment");
        near(late.fraction, 300f / 700f, "irregular interval fraction");
        ChartPlayback.Frame end = ChartPlayback.locate(stamps, 3, 999999L);
        check(end.index == 2 && end.fraction == 0f, "never extrapolates past latest sample");
        ChartPlayback.Frame empty = ChartPlayback.locate(stamps, 0, 1500L);
        check(empty.index == 0 && empty.fraction == 0f, "empty series is safe");

        float[] values = {10f, 20f, Float.NaN};
        near(ChartPlayback.valueAt(values, 3, quarter), 12.5f, "interpolated displayed value");
        near(ChartPlayback.valueAt(values, 3, exact), 20f, "exact displayed value");
        check(Float.isNaN(ChartPlayback.valueAt(values, 3, late)), "NaN next segment is not invented");
        check(Float.isNaN(ChartPlayback.valueAt(values, 0, exact)), "empty value series is NaN");
        System.out.println("PASS ChartPlaybackTest");
    }
}
