package local.calmpad;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;

/** Point-by-point data files for saved compute test archives. */
final class BenchmarkArchive {
    private static final String PREFIX = "ignite-series-";
    private static final String SUFFIX = ".json";

    private BenchmarkArchive() {}

    static final class GflopsPoint {
        long elapsedMs;
        double gflops;
    }

    static final class HardwarePoint {
        long elapsedMs;
        float gpuTemp = Float.NaN, cpuTemp = Float.NaN, batteryTemp = Float.NaN;
        float batteryW = Float.NaN, batteryPct = Float.NaN, batteryVoltage = Float.NaN;
        float currentMa = Float.NaN, cpuMaxMhz = Float.NaN;
        final float[] cpuCoreMhz = new float[8];
        float gpuLoad = Float.NaN, cpuLoad = Float.NaN, memAvailableGiB = Float.NaN;
        int thermalStatus = -1;

        HardwarePoint() {
            Arrays.fill(cpuCoreMhz, Float.NaN);
        }
    }

    static final class Data {
        final ArrayList<GflopsPoint> gpu = new ArrayList<>();
        final ArrayList<GflopsPoint> cpu = new ArrayList<>();
        final ArrayList<HardwarePoint> hardware = new ArrayList<>();
        int version = 1;

        JSONObject toJson() throws Exception {
            JSONObject out = new JSONObject();
            out.put("version", 3);
            JSONArray g = new JSONArray();
            for (GflopsPoint p : gpu) g.put(new JSONArray().put(p.elapsedMs).put(p.gflops));
            JSONArray c = new JSONArray();
            for (GflopsPoint p : cpu) c.put(new JSONArray().put(p.elapsedMs).put(p.gflops));
            JSONArray h = new JSONArray();
            for (HardwarePoint p : hardware) {
                JSONArray row = new JSONArray().put(p.elapsedMs).put(num(p.gpuTemp)).put(num(p.cpuTemp))
                        .put(num(p.batteryTemp)).put(num(p.batteryW)).put(num(p.batteryPct))
                        .put(num(p.batteryVoltage)).put(num(p.currentMa)).put(num(p.cpuMaxMhz))
                        .put(num(p.gpuLoad)).put(num(p.cpuLoad)).put(num(p.memAvailableGiB))
                        .put(p.thermalStatus);
                for (float mhz : p.cpuCoreMhz) row.put(num(mhz));
                h.put(row);
            }
            out.put("gpu", g);
            out.put("cpu", c);
            out.put("hardware", h);
            return out;
        }

        static Data fromJson(JSONObject o) {
            Data d = new Data();
            d.version = o.optInt("version", 1);
            JSONArray g = o.optJSONArray("gpu");
            if (g != null) for (int i = 0; i < g.length(); i++) {
                JSONArray row = g.optJSONArray(i);
                if (row == null || row.length() < 2) continue;
                GflopsPoint p = new GflopsPoint();
                p.elapsedMs = row.optLong(0);
                p.gflops = row.optDouble(1, Double.NaN);
                if (Double.isFinite(p.gflops)) d.gpu.add(p);
            }
            JSONArray c = o.optJSONArray("cpu");
            if (c != null) for (int i = 0; i < c.length(); i++) {
                JSONArray row = c.optJSONArray(i);
                if (row == null || row.length() < 2) continue;
                GflopsPoint p = new GflopsPoint();
                p.elapsedMs = row.optLong(0);
                p.gflops = row.optDouble(1, Double.NaN);
                if (Double.isFinite(p.gflops)) d.cpu.add(p);
            }
            JSONArray h = o.optJSONArray("hardware");
            if (h != null) for (int i = 0; i < h.length(); i++) {
                JSONArray row = h.optJSONArray(i);
                if (row == null || row.length() < 2) continue;
                HardwarePoint p = new HardwarePoint();
                p.elapsedMs = row.optLong(0);
                p.gpuTemp = (float) row.optDouble(1, Double.NaN);
                p.cpuTemp = (float) row.optDouble(2, Double.NaN);
                p.batteryTemp = (float) row.optDouble(3, Double.NaN);
                p.batteryW = (float) row.optDouble(4, Double.NaN);
                p.batteryPct = (float) row.optDouble(5, Double.NaN);
                p.batteryVoltage = (float) row.optDouble(6, Double.NaN);
                p.currentMa = (float) row.optDouble(7, Double.NaN);
                p.cpuMaxMhz = (float) row.optDouble(8, Double.NaN);
                p.gpuLoad = (float) row.optDouble(9, Double.NaN);
                p.cpuLoad = (float) row.optDouble(10, Double.NaN);
                p.memAvailableGiB = (float) row.optDouble(11, Double.NaN);
                p.thermalStatus = row.optInt(12, -1);
                if (d.version >= 3) {
                    for (int core = 0; core < p.cpuCoreMhz.length; core++) {
                        p.cpuCoreMhz[core] = (float) row.optDouble(13 + core, Double.NaN);
                    }
                }
                d.hardware.add(p);
            }
            return d;
        }
    }

    private static Object num(float value) {
        return Float.isFinite(value) ? (Double) (double) value : JSONObject.NULL;
    }

    static File file(Context context, String id) {
        if (id == null || !id.matches("[A-Za-z0-9_-]+")) return null;
        return new File(context.getFilesDir(), PREFIX + id + SUFFIX);
    }

    static void save(Context context, String id, Data data) throws Exception {
        File target = file(context, id);
        if (target == null) throw new IllegalArgumentException("invalid archive id");
        File tmp = new File(context.getFilesDir(), target.getName() + ".tmp");
        try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
            writer.write(data.toJson().toString());
            writer.flush();
        }
        if (target.exists() && !target.delete()) throw new java.io.IOException("cannot replace archive");
        if (!tmp.renameTo(target)) throw new java.io.IOException("cannot finalize archive");
    }

    static Data load(Context context, String id) {
        try {
            File f = file(context, id);
            if (f == null || !f.isFile()) return new Data();
            byte[] bytes = Files.readAllBytes(f.toPath());
            return Data.fromJson(new JSONObject(new String(bytes, StandardCharsets.UTF_8)));
        } catch (Throwable ignored) {
            return new Data();
        }
    }

    static void delete(Context context, String id) {
        File f = file(context, id);
        if (f != null && f.exists()) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    static void deleteAll(Context context) {
        File[] fs = context.getFilesDir().listFiles((dir, name) ->
                name.startsWith(PREFIX) && (name.endsWith(SUFFIX) || name.endsWith(".tmp")));
        if (fs != null) for (File f : fs) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }
}
