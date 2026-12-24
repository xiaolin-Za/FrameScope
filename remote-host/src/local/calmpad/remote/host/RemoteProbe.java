package local.calmpad.remote.host;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** Headless smoke-test entry for the USB collectors. It never changes device state. */
public final class RemoteProbe {
    public static void main(String[] args) throws Exception {
        String adbPath = null, serial = null, csv = null;
        long interval = 1000;
        int seconds = 4;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--adb" -> adbPath = args[++i];
                case "--serial" -> serial = args[++i];
                case "--csv" -> csv = args[++i];
                case "--interval" -> interval = Long.parseLong(args[++i]);
                case "--seconds" -> seconds = Integer.parseInt(args[++i]);
                default -> throw new IllegalArgumentException("unknown option " + args[i]);
            }
        }
        if (adbPath != null) System.setProperty("framescope.adb", adbPath);
        AdbClient adb = AdbClient.discover();
        AdbClient.Device selected = null;
        int readyIndex = 0;
        for (AdbClient.Device d : adb.devices()) {
            if (!d.ready()) continue;
            if (serial == null || serial.equals(d.serial)) selected = d;
            readyIndex++;
        }
        if (selected == null) {
            System.out.println("PROBE_RESULT no_authorized_device");
            System.exit(2);
        }
        System.out.println("PROBE transport=usb-adb ready_devices=" + readyIndex);
        RemoteSession session = new RemoteSession(adb, selected);
        final int[] count = {0};
        session.start(interval, t -> {
            count[0]++;
            System.out.println(String.format(Locale.US,
                    "SAMPLE %d fps=%s avgMs=%s p95=%s p99=%s frames=%d cpu=%s gpu=%s memGiB=%s "
                            + "cpuC=%s gpuC=%s batC=%s batPct=%s maxMHz=%s app=%s layer=%s",
                    count[0], f(t.fps), f(t.frameMs), f(t.p95Ms), f(t.p99Ms), t.frameCount,
                    f(t.cpuPct), f(t.gpuPct), f(t.availableGiB), f(t.cpuTempC), f(t.gpuTempC),
                    f(t.batteryTempC), f(t.batteryPct), f(t.maxCpuMHz),
                    t.app.isEmpty() ? "-" : t.app, t.layer.isEmpty() ? "-" : t.layer));
        }, e -> System.out.println("SAMPLE_ERROR " + e));
        Thread.sleep(seconds * 1000L);
        session.stop();
        List<Telemetry> samples = session.snapshot();
        SessionSummary sum = SessionSummary.of(samples);
        System.out.println(String.format(Locale.US,
                "PROBE_SUMMARY samples=%d fpsSamples=%d avgFps=%s minFps=%s avgCpu=%s avgGpu=%s "
                        + "maxCpuC=%s maxGpuC=%s maxBatC=%s",
                sum.samples, sum.fpsSamples, f(sum.averageFps), f(sum.minimumFps),
                f(sum.averageCpuPct), f(sum.averageGpuPct), f(sum.maxCpuTempC),
                f(sum.maxGpuTempC), f(sum.maxBatteryTempC)));
        if (csv != null) {
            TelemetryCsv.write(Path.of(csv), samples);
            System.out.println("PROBE_CSV bytes=" + java.nio.file.Files.size(Path.of(csv)));
        }
        if (sum.samples == 0) System.exit(3);
    }

    private static String f(double x) {
        return Double.isFinite(x) ? String.format(Locale.US, "%.2f", x) : "-";
    }
}
