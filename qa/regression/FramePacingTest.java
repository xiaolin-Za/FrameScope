package local.calmpad;

public final class FramePacingTest {
    private static int checks;

    private static void near(String name, double actual, double expected, double tolerance) {
        checks++;
        if (!Double.isFinite(actual) || Math.abs(actual - expected) > tolerance) {
            throw new AssertionError(name + ": expected " + expected + " +/- " + tolerance
                    + " but was " + actual);
        }
    }

    private static void eq(String name, int actual, int expected) {
        checks++;
        if (actual != expected) {
            throw new AssertionError(name + ": expected " + expected + " but was " + actual);
        }
    }

    private static long[] constant(double ms, int frames) {
        long[] out = new long[frames];
        long step = Math.round(ms * 1_000_000.0);
        for (int i = 0; i < frames; i++) out[i] = 1_000_000_000L + i * step;
        return out;
    }

    public static void main(String[] args) {
        maybe("null rejected", FramePacing.analyze(null) == null);
        maybe("short rejected", FramePacing.analyze(new long[]{0, 1}) == null);
        maybe("duplicate timestamp rejected", FramePacing.analyze(new long[]{0, 10, 10}) == null);
        maybe("backwards rejected", FramePacing.analyze(new long[]{0, 10, 9}) == null);

        FramePacing.Result steady = FramePacing.analyze(constant(1000.0 / 60.0, 121));
        near("60Hz fps", steady.framesPerSecond, 60.0, 0.01);
        near("60Hz avg ms", steady.averageMs, 16.6667, 0.001);
        near("60Hz p95 ms", steady.p95Ms, 16.6667, 0.001);
        near("60Hz max ms", steady.maxMs, 16.6667, 0.001);
        near("60Hz duration s", steady.durationMs / 1000.0, 2.0, 0.001);
        eq("60Hz frames", steady.frames, 121);
        eq("60Hz no long intervals", steady.longIntervals, 0);

        FramePacing.Result high = FramePacing.analyze(constant(1000.0 / 165.0, 331));
        near("165Hz fps", high.framesPerSecond, 165.0, 0.05);
        near("165Hz avg ms", high.averageMs, 6.0606, 0.001);
        near("165Hz p95 ms", high.p95Ms, 6.0606, 0.001);

        long[] dropped = constant(1000.0 / 120.0, 31);
        for (int i = 15; i < dropped.length; i++) dropped[i] += Math.round(1000.0 / 120.0 * 1_000_000.0);
        FramePacing.Result miss = FramePacing.analyze(dropped);
        eq("one long interval counted", miss.longIntervals, 1);
        near("max sees 2x gap", miss.maxMs, 1000.0 / 60.0, 0.001);
        near("median ignores single drop", miss.medianMs, 1000.0 / 120.0, 0.001);
        maybe("average slows", miss.framesPerSecond < 120.0);

        // Odd and even interval counts exercise both median branches.
        FramePacing.Result odd = FramePacing.analyze(new long[]{0, 10_000_000L, 21_000_000L, 31_000_000L});
        near("odd median", odd.medianMs, 10.0, 0.0001);
        FramePacing.Result even = FramePacing.analyze(new long[]{0, 10_000_000L, 20_000_000L,
                31_000_000L, 42_000_000L});
        near("even median", even.medianMs, 10.5, 0.0001);

        System.out.println("FramePacingTest PASS (" + checks + " assertions)");
    }

    private static void maybe(String name, boolean ok) {
        checks++;
        if (!ok) throw new AssertionError(name);
    }
}
