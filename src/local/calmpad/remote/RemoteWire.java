package local.calmpad.remote;

import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Small, dependency-free protocol shared by the desktop host, Android host and target agent.
 * Transport is newline-delimited UTF-8 over TCP (USB tethering or adb forward on localhost).
 */
public final class RemoteWire {
    public static final int PORT = 29876;
    public static final int VERSION = 3;

    private RemoteWire() {}

    public static final class Sample {
        public long elapsedMs, epochMs;
        public double fps = Double.NaN, frameMs = Double.NaN, p95Ms = Double.NaN, p99Ms = Double.NaN;
        public double low1Fps = Double.NaN, jitterMs = Double.NaN;
        public int frames;
        public double cpuPct = Double.NaN, gpuPct = Double.NaN, availableGiB = Double.NaN;
        public double cpuTempC = Double.NaN, gpuTempC = Double.NaN, batteryTempC = Double.NaN;
        public double batteryPct = Double.NaN, maxCpuMHz = Double.NaN, powerW = Double.NaN;
        public double appRssMiB = Double.NaN;
        public int backgroundProcesses = 0;
        public String backgroundTop = "", powerState = "";
        public String app = "", layer = "";
    }

    public static String hello(String pin) { return "HELLO " + VERSION + " " + pin + "\n"; }
    public static String ok() { return "OK " + VERSION + "\n"; }
    public static String error(String code) { return "ERR " + code + "\n"; }

    public static String encodeSample(Sample s) {
        StringBuilder b = new StringBuilder("SAMPLE");
        appendNum(b, s.elapsedMs);
        appendNum(b, s.epochMs);
        appendDouble(b, s.fps);
        appendDouble(b, s.frameMs);
        appendDouble(b, s.p95Ms);
        appendDouble(b, s.p99Ms);
        appendNum(b, s.frames);
        appendDouble(b, s.low1Fps);
        appendDouble(b, s.jitterMs);
        appendDouble(b, s.cpuPct);
        appendDouble(b, s.gpuPct);
        appendDouble(b, s.availableGiB);
        appendDouble(b, s.cpuTempC);
        appendDouble(b, s.gpuTempC);
        appendDouble(b, s.batteryTempC);
        appendDouble(b, s.batteryPct);
        appendDouble(b, s.maxCpuMHz);
        appendDouble(b, s.powerW);
        appendDouble(b, s.appRssMiB);
        appendNum(b, s.backgroundProcesses);
        b.append('\t').append(enc(s.backgroundTop == null ? "" : s.backgroundTop));
        b.append('\t').append(enc(s.powerState == null ? "" : s.powerState));
        b.append('\t').append(enc(s.app == null ? "" : s.app));
        b.append('\t').append(enc(s.layer == null ? "" : s.layer));
        return b.toString();
    }

    public static Sample decodeSample(String line) throws IOException {
        String[] t = line.split("\t", -1);
        if (t.length != 25 || !t[0].equals("SAMPLE"))
            throw new IOException("invalid sample row");
        try {
            Sample s = new Sample();
            s.elapsedMs = (long) number(t[1]);
            s.epochMs = (long) number(t[2]);
            s.fps = number(t[3]);
            s.frameMs = number(t[4]);
            s.p95Ms = number(t[5]);
            s.p99Ms = number(t[6]);
            s.frames = (int) number(t[7]);
            s.low1Fps = number(t[8]);
            s.jitterMs = number(t[9]);
            s.cpuPct = number(t[10]);
            s.gpuPct = number(t[11]);
            s.availableGiB = number(t[12]);
            s.cpuTempC = number(t[13]);
            s.gpuTempC = number(t[14]);
            s.batteryTempC = number(t[15]);
            s.batteryPct = number(t[16]);
            s.maxCpuMHz = number(t[17]);
            s.powerW = number(t[18]);
            s.appRssMiB = number(t[19]);
            s.backgroundProcesses = (int) number(t[20]);
            s.backgroundTop = dec(t[21]);
            s.powerState = dec(t[22]);
            s.app = dec(t[23]);
            s.layer = dec(t[24]);
            return s;
        } catch (RuntimeException e) {
            throw new IOException("malformed sample row", e);
        }
    }

    public static boolean isSample(String line) { return line != null && line.startsWith("SAMPLE\t"); }

    private static void appendNum(StringBuilder b, long n) { b.append('\t').append(n); }

    private static void appendDouble(StringBuilder b, double v) {
        b.append('\t');
        if (Double.isFinite(v)) b.append(String.format(Locale.US, "%.4f", v));
    }

    private static double number(String value) {
        return value.isEmpty() ? Double.NaN : Double.parseDouble(value);
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }

    private static String dec(String s) {
        try { return URLDecoder.decode(s, "UTF-8"); }
        catch (Exception e) { throw new IllegalArgumentException(e); }
    }
}
