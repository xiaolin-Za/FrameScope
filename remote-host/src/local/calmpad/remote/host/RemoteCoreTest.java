package local.calmpad.remote.host;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Dependency-free assertions for the desktop core. */
public final class RemoteCoreTest {
    public static void main(String[] args) throws Exception {
        testCsvAndSummary();
        testQuote();
        testWire();
        testProcessSummary();
        System.out.println("PASS RemoteCoreTest");
    }

    private static void testCsvAndSummary() throws Exception {
        Telemetry a = new Telemetry(1000, 1000, "a,b", "layer \"quoted\"", 60, 16.667,
                Double.NaN, 33.3, 30.03, 1.5, 60, 25, 80, 4.25, 45.5, 50.2, 34.1, 91, 2800, 3.2,
                128.25, 37, "com.a 42M · com.b 31M", "插电净放电");
        Telemetry b = new Telemetry(2000, 2000, "game", "SurfaceView #1", Double.NaN,
                Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, 0, Double.NaN, Double.NaN,
                Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN,
                Double.NaN, 0, "", "");
        Path file = Files.createTempFile("framescope-remote-test-", ".csv");
        try {
            TelemetryCsv.write(file, List.of(a, b));
            String text = Files.readString(file, StandardCharsets.UTF_8);
            if (!text.contains("\"a,b\"")) throw new AssertionError("comma escaping");
            if (!text.contains("\"layer \"\"quoted\"\"\"")) throw new AssertionError("quote escaping");
            if (!text.contains(",60.000,16.667,,33.300,30.030,1.500,60,25.000,80.000")) throw new AssertionError("row values");
            if (!text.contains(",128.250,37,com.a 42M · com.b 31M,插电净放电")) throw new AssertionError("app/process/state fields");
            // b's unavailable values must be blank, never numeric zero.
            String rowB = text.lines().filter(x -> x.startsWith("2000,2000,game,")).findFirst()
                    .orElseThrow(() -> new AssertionError("second row missing"));
            if (!rowB.contains("SurfaceView #1,,,,,,,0,")) throw new AssertionError("NaN must export as empty");
            if (text.toLowerCase().contains("serial")) throw new AssertionError("CSV must not contain serial");
            String[] rows = text.split("\\R");
            if (rows.length != 3) throw new AssertionError("row count " + rows.length);
        } finally { Files.deleteIfExists(file); }

        SessionSummary s = SessionSummary.of(List.of(a, b));
        if (s.samples != 2 || s.fpsSamples != 1) throw new AssertionError("summary counts");
        assertClose(s.averageFps, 60, 1e-9);
        assertClose(s.averageCpuPct, 25, 1e-9);
        assertClose(s.averageGpuPct, 80, 1e-9);
        assertClose(s.maxBatteryTempC, 34.1, 1e-9);
        assertClose(s.maxGpuTempC, 50.2, 1e-9);
    }

    private static void testQuote() {
        if (!AdbClient.shellQuote("a'b c").equals("'a'\\''b c'")) throw new AssertionError("shell quote");
    }

    private static void testWire() throws Exception {
        local.calmpad.remote.RemoteWire.Sample in = new local.calmpad.remote.RemoteWire.Sample();
        in.elapsedMs = 1234; in.epochMs = 4567; in.fps = 59.94; in.frameMs = 16.683;
        in.p95Ms = Double.NaN; in.frames = 12; in.cpuPct = 42.5; in.availableGiB = 3.25;
        in.cpuTempC = 55.5; in.batteryPct = 80; in.maxCpuMHz = 2800;
        in.low1Fps = 48.5; in.jitterMs = 0.8; in.powerW = 4.6;
        in.appRssMiB = 128.25; in.backgroundProcesses = 37;
        in.backgroundTop = "com.a 42M"; in.powerState = "插电净放电";
        in.app = "com.example.app"; in.layer = "SurfaceView[com.example.app/Main](BLAST)#7";
        String line = local.calmpad.remote.RemoteWire.encodeSample(in);
        local.calmpad.remote.RemoteWire.Sample out = local.calmpad.remote.RemoteWire.decodeSample(line);
        if (out.elapsedMs != 1234 || !out.app.equals(in.app) || !out.layer.equals(in.layer))
            throw new AssertionError("wire strings/counters");
        assertClose(out.fps, 59.94, 1e-4);
        if (!Double.isNaN(out.p95Ms) || !Double.isNaN(out.gpuTempC))
            throw new AssertionError("wire NaN must round-trip as NaN");
        assertClose(out.low1Fps, 48.5, 1e-4);
        assertClose(out.powerW, 4.6, 1e-4);
        if (out.backgroundProcesses != 37 || !out.backgroundTop.equals("com.a 42M")
                || !out.powerState.equals("插电净放电")) throw new AssertionError("process/state wire fields");
    }

    private static void assertClose(double actual, double expected, double eps) {
        if (Math.abs(actual - expected) > eps) throw new AssertionError(actual + " != " + expected);
    }

    private static void testProcessSummary() {
        String ps = "UID PID PPID RSS STAT TIME+ NAME\n"
                + "10123 111 1 102400 S 00:10 com.game\n"
                + "10123 112 1 51200 S 00:02 com.game:render\n"
                + "10200 201 1 80000 S 00:09 com.chat\n"
                + "10200 202 1 20000 S 00:01 com.chat:push\n"
                + "10300 301 1 30000 S 00:03 com.music\n"
                + "2000 401 1 4096 S 00:00 sh\n";
        local.calmpad.remote.ProcessSummary r = local.calmpad.remote.ProcessSummary.analyze(ps, "com.game");
        assertClose(r.appRssMiB, 150, 1e-9);
        if (r.backgroundProcesses != 3) throw new AssertionError("background process count " + r.backgroundProcesses);
        if (!r.backgroundTop.contains("com.chat 98M") || !r.backgroundTop.contains("com.music 29M"))
            throw new AssertionError("background top " + r.backgroundTop);
        if (r.backgroundTop.contains("local.calmpad")) throw new AssertionError("self process leaked");
    }
}
