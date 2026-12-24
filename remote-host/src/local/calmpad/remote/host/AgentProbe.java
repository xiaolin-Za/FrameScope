package local.calmpad.remote.host;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** Headless smoke-test for the opt-in installed-agent path via adb forward + PIN. */
public final class AgentProbe {
    public static void main(String[] args) throws Exception {
        String adbPath = null, serial = null, pin = null, csv = null;
        int seconds = 4;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--adb" -> adbPath = args[++i];
                case "--serial" -> serial = args[++i];
                case "--pin" -> pin = args[++i];
                case "--csv" -> csv = args[++i];
                case "--seconds" -> seconds = Integer.parseInt(args[++i]);
                default -> throw new IllegalArgumentException("unknown option " + args[i]);
            }
        }
        if (adbPath != null) System.setProperty("framescope.adb", adbPath);
        if (pin == null) throw new IllegalArgumentException("--pin required");
        AdbClient adb = AdbClient.discover();
        AdbClient.Device device = null;
        for (AdbClient.Device d : adb.devices()) if (serial == null ? d.ready() : serial.equals(d.serial) && d.ready()) device = d;
        if (device == null) { System.out.println("AGENT_PROBE no_authorized_device"); System.exit(2); }
        AgentSession session = new AgentSession(adb, device, pin);
        final int[] n = {0};
        session.start(1000, t -> {
            n[0]++;
            System.out.println(String.format(Locale.US,
                    "AGENT_SAMPLE %d fps=%s cpu=%s gpu=%s memGiB=%s cpuC=%s gpuC=%s batC=%s batPct=%s maxMHz=%s",
                    n[0], f(t.fps), f(t.cpuPct), f(t.gpuPct), f(t.availableGiB), f(t.cpuTempC),
                    f(t.gpuTempC), f(t.batteryTempC), f(t.batteryPct), f(t.maxCpuMHz)));
        }, e -> System.out.println("AGENT_ERROR " + e));
        Thread.sleep(seconds * 1000L);
        session.stop();
        List<Telemetry> samples = session.snapshot();
        SessionSummary sum = SessionSummary.of(samples);
        System.out.println(String.format(Locale.US,
                "AGENT_SUMMARY samples=%d fpsSamples=%d avgCpu=%s avgGpu=%s maxBatC=%s",
                sum.samples, sum.fpsSamples, f(sum.averageCpuPct), f(sum.averageGpuPct), f(sum.maxBatteryTempC)));
        if (csv != null && !samples.isEmpty()) {
            TelemetryCsv.write(Path.of(csv), samples);
            System.out.println("AGENT_CSV bytes=" + java.nio.file.Files.size(Path.of(csv)));
        }
        if (samples.isEmpty()) System.exit(3);
    }
    private static String f(double x) { return Double.isFinite(x) ? String.format(Locale.US, "%.2f", x) : "-"; }
}
