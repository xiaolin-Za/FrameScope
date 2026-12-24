package local.calmpad;

/**
 * Frequency groups for the adapted 8-core tablet: cores 0-5 form the 6-core
 * cluster and cores 6-7 form the 2-core cluster. Invalid/offline cores are
 * ignored; a cluster with no valid reading is unavailable rather than 0 MHz.
 */
final class CpuClusters {
    private CpuClusters() {}

    static float twoMax(float[] mhz) {
        return max(mhz, 6, 8);
    }

    static float sixMax(float[] mhz) {
        return max(mhz, 0, 6);
    }

    private static float max(float[] mhz, int from, int to) {
        if (mhz == null) return -1f;
        float max = -1f;
        for (int i = from; i < Math.min(to, mhz.length); i++) {
            if (mhz[i] > 0f && Float.isFinite(mhz[i])) max = Math.max(max, mhz[i]);
        }
        return max;
    }
}
