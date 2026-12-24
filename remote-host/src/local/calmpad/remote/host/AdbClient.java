package local.calmpad.remote.host;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

/** Thin, read-only USB ADB transport for the desktop host. */
final class AdbClient {
    static final class Device {
        final String serial;
        final String state;
        final String model;

        Device(String serial, String state, String model) {
            this.serial = serial;
            this.state = state;
            this.model = model;
        }

        boolean ready() { return "device".equals(state); }

        String stateLabel() {
            return switch (state) {
                case "device" -> "已授权";
                case "unauthorized" -> "等待手机允许 USB 调试";
                case "offline" -> "离线";
                case "no permissions" -> "无设备访问权限";
                default -> state;
            };
        }

        @Override public String toString() {
            String name = model == null || model.isBlank() ? "Android 设备" : model;
            return name + "  ·  " + stateLabel();
        }
    }

    final String executable;

    private AdbClient(String executable) { this.executable = executable; }

    static AdbClient discover() throws IOException {
        String property = System.getProperty("framescope.adb");
        String env = System.getenv("ADB");
        List<String> candidates = new ArrayList<>();
        if (property != null && !property.isBlank()) candidates.add(property);
        if (env != null && !env.isBlank()) candidates.add(env);
        candidates.add(isWindows() ? "adb.exe" : "adb");
        if (isWindows()) candidates.add("adb");

        IOException last = null;
        for (String candidate : candidates) {
            try {
                if ((candidate.contains("/") || candidate.contains("\\"))
                        && !Files.isRegularFile(Path.of(candidate))) continue;
                String version = runRaw(List.of(candidate, "version"), 4000);
                if (version.contains("Android Debug Bridge")) return new AdbClient(candidate);
            } catch (IOException e) {
                last = e;
            }
        }
        throw new IOException("未找到 adb。请安装 Android Platform Tools 并把 adb 加入 PATH，"
                + "或用 -Dframescope.adb=<adb.exe 路径> 指定。", last);
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    List<Device> devices() throws IOException {
        String text = runRaw(List.of(executable, "devices", "-l"), 6000);
        Map<String, Device> result = new LinkedHashMap<>();
        for (String raw : text.split("\\R")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("List of devices") || line.startsWith("*")) continue;
            String[] t = line.split("\\s+");
            if (t.length < 2) continue;
            // This host phase is USB-only; skip adb mDNS transport aliases.
            if (t[0].startsWith("adb-") || t[0].contains("._adb-tls-connect.")) continue;
            String model = "";
            for (String item : t) {
                if (item.startsWith("model:")) model = item.substring(6).replace('_', ' ');
            }
            result.put(t[0], new Device(t[0], t[1], model));
        }
        return new ArrayList<>(result.values());
    }

    String shell(Device device, String command) throws IOException {
        return shell(device, command, 6000);
    }

    String shell(Device device, String command, long timeoutMs) throws IOException {
        if (!device.ready()) throw new IOException("设备状态：" + device.stateLabel());
        return runRaw(List.of(executable, "-s", device.serial, "shell", command), timeoutMs);
    }

    /** Forward a host loopback TCP port to the USB device (used by the opt-in agent mode). */
    void forwardLocal(Device device, int port) throws IOException {
        if (!device.ready()) throw new IOException("设备状态：" + device.stateLabel());
        runRaw(List.of(executable, "-s", device.serial, "forward",
                "tcp:" + port, "tcp:" + port), 5000);
    }

    void removeForward(Device device, int port) {
        try {
            runRaw(List.of(executable, "-s", device.serial, "forward",
                    "--remove", "tcp:" + port), 2500);
        } catch (IOException ignored) {}
    }

    private static String runRaw(List<String> command, long timeoutMs) throws IOException {
        Process process = null;
        try {
            ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
            process = builder.start();
            try { process.getOutputStream().close(); } catch (IOException ignored) {}
            final Process p = process;
            CompletableFuture<byte[]> reader = CompletableFuture.supplyAsync(() -> {
                try { return p.getInputStream().readAllBytes(); }
                catch (IOException e) { throw new CompletionException(e); }
            });
            if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                throw new IOException("ADB 命令超时（" + timeoutMs + " ms）");
            }
            byte[] bytes = reader.get(2, TimeUnit.SECONDS);
            String output = new String(bytes, StandardCharsets.UTF_8).trim();
            if (process.exitValue() != 0) {
                String first = output.isEmpty() ? ("exit " + process.exitValue()) : output;
                throw new IOException("ADB 返回错误：" + first.substring(0, Math.min(first.length(), 240)));
            }
            return output;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("ADB 命令被中断", e);
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
            throw new IOException("读取 ADB 输出失败", e);
        } finally {
            if (process != null) process.destroy();
        }
    }

    static String shellQuote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }
}
