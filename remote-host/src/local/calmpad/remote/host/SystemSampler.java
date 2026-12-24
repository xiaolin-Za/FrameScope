package local.calmpad.remote.host;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import local.calmpad.remote.ProcessSummary;

/** Batched read-only shell sampling for CPU, GPU, memory, thermals and battery. */
final class SystemSampler {
    static final class Reading {
        double cpuPct = Double.NaN;
        double gpuPct = Double.NaN;
        double availableGiB = Double.NaN;
        double cpuTempC = Double.NaN;
        double gpuTempC = Double.NaN;
        double batteryTempC = Double.NaN;
        double batteryPct = Double.NaN;
        double maxCpuMHz = Double.NaN;
        double powerW = Double.NaN;
        double appRssMiB = Double.NaN;
        int backgroundProcesses = 0;
        String backgroundTop = "", powerState = "";
    }

    private static final String SCRIPT = String.join("\n",
            "echo @@STAT",
            "head -n 12 /proc/stat",
            "echo @@FREQ",
            "for f in /sys/devices/system/cpu/cpu[0-9]*/cpufreq/scaling_cur_freq; do",
            "  if [ -r \"$f\" ]; then printf '%s ' \"$f\"; cat \"$f\"; fi",
            "done",
            "echo @@GPU",
            "cat /sys/class/kgsl/kgsl-3d0/gpubusy 2>/dev/null || true",
            "echo @@MEM",
            "grep -E '^(MemTotal|MemAvailable):' /proc/meminfo 2>/dev/null || true",
            "echo @@PS",
            "ps -A -o UID,PID,PPID,RSS,STAT,TIME+,NAME 2>/dev/null || true",
            "echo @@THERMAL",
            "dumpsys thermalservice 2>/dev/null || true",
            "echo @@BATTERY",
            "dumpsys battery 2>/dev/null || true");

    private long previousTotal = -1, previousIdle = -1;

    Reading sample(AdbClient adb, AdbClient.Device device, String foregroundApp) throws Exception {
        String output = adb.shell(device, SCRIPT, 7000);
        Map<String, String> sections = split(output);
        Reading r = new Reading();
        readCpu(sections.getOrDefault("@@STAT", ""), r);
        readFreq(sections.getOrDefault("@@FREQ", ""), r);
        readGpu(sections.getOrDefault("@@GPU", ""), r);
        readMemory(sections.getOrDefault("@@MEM", ""), r);
        ProcessSummary ps = ProcessSummary.analyze(sections.getOrDefault("@@PS", ""), foregroundApp);
        r.appRssMiB = ps.appRssMiB;
        r.backgroundProcesses = ps.backgroundProcesses;
        r.backgroundTop = ps.backgroundTop;
        readThermal(sections.getOrDefault("@@THERMAL", ""), r);
        readBattery(sections.getOrDefault("@@BATTERY", ""), r);
        return r;
    }

    void resetCpu() { previousTotal = -1; previousIdle = -1; }

    private static Map<String, String> split(String output) {
        Map<String, String> map = new HashMap<>();
        String key = null;
        StringBuilder value = new StringBuilder();
        for (String line : output.split("\\R")) {
            if (line.matches("@@[A-Z]+")) {
                if (key != null) map.put(key, value.toString());
                key = line.trim();
                value.setLength(0);
            } else if (key != null) {
                value.append(line).append('\n');
            }
        }
        if (key != null) map.put(key, value.toString());
        return map;
    }

    private void readCpu(String section, Reading r) {
        for (String line : section.split("\\R")) {
            if (!line.startsWith("cpu ")) continue;
            String[] t = line.trim().split("\\s+");
            if (t.length < 9) return;
            try {
                long total = 0, idle = Long.parseLong(t[4]) + Long.parseLong(t[5]);
                for (int i = 1; i <= 8; i++) total += Long.parseLong(t[i]);
                if (previousTotal > 0 && total > previousTotal && idle >= previousIdle) {
                    double busy = 100d * (1d - (double) (idle - previousIdle) / (total - previousTotal));
                    r.cpuPct = clamp(busy, 0, 100);
                }
                previousTotal = total;
                previousIdle = idle;
                return;
            } catch (NumberFormatException e) { return; }
        }
    }

    private static void readFreq(String section, Reading r) {
        Pattern p = Pattern.compile("/cpu(\\d+)/cpufreq/scaling_cur_freq\\s+([0-9]+)");
        double max = Double.NaN;
        for (String line : section.split("\\R")) {
            Matcher m = p.matcher(line.trim());
            if (!m.find()) continue;
            try {
                double mhz = Long.parseLong(m.group(2)) / 1000d;
                if (Double.isNaN(max) || mhz > max) max = mhz;
            } catch (NumberFormatException ignored) {}
        }
        r.maxCpuMHz = max;
    }

    private static void readGpu(String section, Reading r) {
        String[] t = section.trim().split("\\s+");
        if (t.length < 2) return;
        try {
            long busy = Long.parseLong(t[0]), total = Long.parseLong(t[1]);
            if (total > 0) r.gpuPct = clamp(100d * busy / total, 0, 100);
        } catch (NumberFormatException ignored) {}
    }

    private static void readMemory(String section, Reading r) {
        for (String line : section.split("\\R")) {
            String[] t = line.trim().split("\\s+");
            if (t.length >= 2 && t[0].equals("MemAvailable:")) {
                try { r.availableGiB = Long.parseLong(t[1]) / 1048576d; }
                catch (NumberFormatException ignored) {}
                return;
            }
        }
    }

    private static void readThermal(String section, Reading r) {
        int start = section.indexOf("Current temperatures from HAL:");
        if (start < 0) return;
        String tail = section.substring(start);
        Matcher m = Pattern.compile("mValue=(-?[0-9.]+), mType=([01]), mName=(CPU|GPU)")
                .matcher(tail);
        double cpu = Double.NaN, gpu = Double.NaN;
        while (m.find()) {
            try {
                double value = Double.parseDouble(m.group(1));
                if ("0".equals(m.group(2))) cpu = Double.isNaN(cpu) ? value : Math.max(cpu, value);
                else gpu = Double.isNaN(gpu) ? value : Math.max(gpu, value);
            } catch (NumberFormatException ignored) {}
        }
        r.cpuTempC = cpu;
        r.gpuTempC = gpu;
    }

    private static void readBattery(String section, Reading r) {
        for (String line : section.split("\\R")) {
            String row = line.trim();
            if (row.startsWith("temperature:")) {
                try { r.batteryTempC = Integer.parseInt(row.substring(12).trim()) / 10d; }
                catch (NumberFormatException ignored) {}
            } else if (row.startsWith("level:")) {
                try { r.batteryPct = Integer.parseInt(row.substring(6).trim()); }
                catch (NumberFormatException ignored) {}
            } else if (row.startsWith("status:")) {
                try {
                    int status = Integer.parseInt(row.substring(7).trim());
                    r.powerState = switch (status) {
                        case 2 -> "充电中（系统状态）";
                        case 3 -> "放电中";
                        case 4 -> "已接通未充电";
                        case 5 -> "已充满";
                        default -> "电源状态未知";
                    };
                } catch (NumberFormatException ignored) {}
            }
        }
    }

    private static double clamp(double x, double lo, double hi) {
        return Math.max(lo, Math.min(hi, x));
    }
}
