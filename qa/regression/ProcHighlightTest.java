package local.calmpad;

public final class ProcHighlightTest {
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    public static void main(String[] args) {
        int[] masks = ProcHighlight.masks(
                new double[]{50, 40, 30, 20, 5},
                new double[]{600 * 1024, 500 * 1024, 400 * 1024, 300 * 1024, 200 * 1024},
                new double[]{1024 * 1024, 512 * 1024, 64 * 1024, 32 * 1024, 15 * 1024});
        for (int i = 0; i < 3; i++) {
            check((masks[i] & ProcHighlight.CPU) != 0, "CPU top3 " + i);
            check((masks[i] & ProcHighlight.MEMORY) != 0, "memory top3 " + i);
            check((masks[i] & ProcHighlight.NETWORK) != 0, "network top3 " + i);
        }
        for (int i = 3; i < 5; i++) {
            check((masks[i] & ProcHighlight.CPU) == 0, "CPU below cut " + i);
            check((masks[i] & ProcHighlight.MEMORY) == 0, "memory below cut " + i);
            check((masks[i] & ProcHighlight.NETWORK) == 0, "network below cut " + i);
        }

        int[] idle = ProcHighlight.masks(
                new double[]{9.9, 4, 1},
                new double[]{100 * 1024, 80 * 1024, 10 * 1024},
                new double[]{1000, 500, 0});
        for (int mask : idle) check(mask == 0, "idle rows have no artificial highlights");

        int[] ties = ProcHighlight.masks(
                new double[]{30, 30, 30, 30, 30},
                new double[]{0, 0, 0, 0, 0},
                new double[]{-1, -1, -1, -1, -1});
        for (int mask : ties) check((mask & ProcHighlight.CPU) != 0, "ties at cutoff stay visible");
        int[] mixed = ProcHighlight.masks(
                new double[]{40, 2, 1, 0},
                new double[]{600 * 1024, 500 * 1024, 10, 10},
                new double[]{4 * 1024 * 1024, 10, 0, 0});
        check(mixed[0] == (ProcHighlight.CPU | ProcHighlight.MEMORY | ProcHighlight.NETWORK), "three colors can coexist");
        check(mixed[1] == ProcHighlight.MEMORY, "memory-only row");
        check(mixed[2] == 0 && mixed[3] == 0, "remaining rows plain");
        check(ProcHighlight.masks(new double[0], new double[0], new double[0]).length == 0, "empty table safe");

        // Four processes of one app share one UID and must not crowd out the
        // next two network-heavy apps from the distinct-UID top three.
        double mb = 1024 * 1024;
        int[] grouped = ProcHighlight.masks(
                new double[7], new double[7],
                new double[]{6 * mb, 6 * mb, 6 * mb, 6 * mb, 4 * mb, 2 * mb, mb},
                new int[]{10, 10, 10, 10, 20, 30, 40});
        for (int i = 0; i < 6; i++) {
            check((grouped[i] & ProcHighlight.NETWORK) != 0, "top three distinct UIDs " + i);
        }
        check((grouped[6] & ProcHighlight.NETWORK) == 0, "fourth distinct UID is not highlighted");
        int[] groupedIdle = ProcHighlight.masks(
                new double[3], new double[3],
                new double[]{6 * mb, 6 * mb, 6 * mb},
                new int[]{10, 10, 20});
        for (int mask : groupedIdle) check((mask & ProcHighlight.NETWORK) != 0, "one or two busy UIDs still visible");

        check("—".equals(ProcHighlight.formatRate(-1)), "unknown rate");
        check("0 KB/s".equals(ProcHighlight.formatRate(0)), "zero rate");
        check("<1 KB/s".equals(ProcHighlight.formatRate(512)), "sub-kilobyte rate");
        check("1.5 KB/s".equals(ProcHighlight.formatRate(1536)), "kilobyte rate with decimal");
        check("100 KB/s".equals(ProcHighlight.formatRate(100 * 1024.0)), "whole kilobyte rate");
        check("1.5 MB/s".equals(ProcHighlight.formatRate(1.5 * 1024 * 1024)), "megabyte rate");
        check("2.0 GB/s".equals(ProcHighlight.formatRate(2.0 * 1024 * 1024 * 1024)), "gigabyte rate");
        System.out.println("PASS ProcHighlightTest");
    }
}
