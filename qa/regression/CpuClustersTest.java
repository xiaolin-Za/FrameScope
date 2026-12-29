package local.calmpad;

public final class CpuClustersTest {
    private static int checks;

    private static void eq(String name, float actual, float expected) {
        checks++;
        if (Float.compare(actual, expected) != 0) {
            throw new AssertionError(name + ": expected " + expected + " but was " + actual);
        }
    }

    public static void main(String[] args) {
        float[] balanced = {3190f, 3190f, 3190f, 3190f, 3190f, 3190f, 3760f, 3760f};
        eq("two cluster max", CpuClusters.twoMax(balanced), 3760f);
        eq("six cluster max", CpuClusters.sixMax(balanced), 3190f);

        float[] skewed = {2200f, 3000f, 1800f, 3190f, 3190f, 2800f, 3050f, 3760f};
        eq("two picks only cores 6-7", CpuClusters.twoMax(skewed), 3760f);
        eq("six picks only cores 0-5", CpuClusters.sixMax(skewed), 3190f);

        float[] idle = {800f, 0f, 0f, -1f, 0f, 1200f, 800f, 0f};
        eq("two ignores invalid cores", CpuClusters.twoMax(idle), 800f);
        eq("six ignores invalid cores", CpuClusters.sixMax(idle), 1200f);

        float[] unavailable = {0f, -1f, 0f, Float.NaN, 0f, -1f, 0f, Float.POSITIVE_INFINITY};
        eq("two unavailable is not zero", CpuClusters.twoMax(unavailable), -1f);
        eq("six unavailable is not zero", CpuClusters.sixMax(unavailable), -1f);

        eq("null two", CpuClusters.twoMax(null), -1f);
        eq("null six", CpuClusters.sixMax(null), -1f);
        eq("short array", CpuClusters.twoMax(new float[]{3190f, 3600f}), -1f);

        System.out.println("CpuClustersTest PASS (" + checks + " assertions)");
    }
}
