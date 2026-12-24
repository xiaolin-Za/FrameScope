package local.calmpad.remote.host;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Owns one read-only sampling session against a USB-connected target. */
final class RemoteSession implements TelemetrySession {
    private final AdbClient adb;
    private final AdbClient.Device device;
    private final FrameSampler frames = new FrameSampler();
    private final SystemSampler system = new SystemSampler();
    private final List<Telemetry> samples = new CopyOnWriteArrayList<>();
    private ScheduledExecutorService executor;
    private ScheduledFuture<?> next;
    private volatile boolean running;
    private long startedEpochMs;
    private long intervalMs = 1000;
    private Consumer<Telemetry> onSample = t -> {};
    private Consumer<String> onError = e -> {};

    RemoteSession(AdbClient adb, AdbClient.Device device) {
        this.adb = adb;
        this.device = device;
    }

    @Override public synchronized void start(long intervalMs, Consumer<Telemetry> onSample, Consumer<String> onError) {
        if (running) return;
        this.intervalMs = Math.max(250, intervalMs);
        this.onSample = onSample == null ? t -> {} : onSample;
        this.onError = onError == null ? e -> {} : onError;
        samples.clear();
        system.resetCpu();
        running = true;
        startedEpochMs = System.currentTimeMillis();
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "framescope-remote-sample");
            t.setDaemon(true);
            return t;
        });
        schedule(0);
    }

    private synchronized void schedule(long delayMs) {
        if (!running || executor == null) return;
        next = executor.schedule(this::tick, delayMs, TimeUnit.MILLISECONDS);
    }

    private void tick() {
        if (!running) return;
        try {
            FrameSampler.FrameReading f = frames.sample(adb, device);
            SystemSampler.Reading s = system.sample(adb, device, f.app);
            long now = System.currentTimeMillis();
            Telemetry t = new Telemetry(now, now - startedEpochMs, f.app, f.layer,
                    f.fps, f.frameMs, f.p95Ms, f.p99Ms, f.low1Fps, f.jitterMs, f.frames,
                    s.cpuPct, s.gpuPct, s.availableGiB, s.cpuTempC, s.gpuTempC,
                    s.batteryTempC, s.batteryPct, s.maxCpuMHz, s.powerW,
                    s.appRssMiB, s.backgroundProcesses, s.backgroundTop, s.powerState);
            if (!running) return;
            samples.add(t);
            onSample.accept(t);
        } catch (Throwable e) {
            if (running) {
                String message = e.getMessage();
                if (message == null || message.isBlank()) message = e.toString();
                onError.accept(message);
            }
        } finally {
            schedule(intervalMs);
        }
    }

    @Override public synchronized void stop() {
        running = false;
        if (next != null) { next.cancel(false); next = null; }
        if (executor != null) { executor.shutdownNow(); executor = null; }
    }

    @Override public boolean isRunning() { return running; }

    @Override public List<Telemetry> snapshot() { return new ArrayList<>(samples); }

    @Override public String transportLabel() { return "USB ADB · 受测端无需安装"; }

    AdbClient.Device device() { return device; }

    @Override public void close() { stop(); }
}
