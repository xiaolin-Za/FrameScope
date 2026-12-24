package local.calmpad.remote.host;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import local.calmpad.remote.RemoteWire;

/** Windows host session for the opt-in Android agent over adb forward -> 127.0.0.1. */
final class AgentSession implements TelemetrySession {
    private final AdbClient adb;
    private final AdbClient.Device device;
    private final String pin;
    private final List<Telemetry> samples = new CopyOnWriteArrayList<>();
    private volatile boolean running;
    private volatile Thread readerThread;
    private volatile AgentClient client;
    private Consumer<String> onError = e -> {};
    private Consumer<Telemetry> onSample = t -> {};

    AgentSession(AdbClient adb, AdbClient.Device device, String pin) {
        this.adb = adb; this.device = device; this.pin = pin;
    }

    @Override public synchronized void start(long ignoredIntervalMs, Consumer<Telemetry> onSample,
                                            Consumer<String> onError) {
        if (running) return;
        samples.clear();
        this.onSample = onSample == null ? t -> {} : onSample;
        this.onError = onError == null ? e -> {} : onError;
        running = true;
        Thread t = new Thread(this::run, "framescope-agent-client");
        t.setDaemon(true);
        readerThread = t;
        t.start();
    }

    private void run() {
        try {
            adb.forwardLocal(device, RemoteWire.PORT);
            if (!running) return;
            AgentClient c = AgentClient.connect("127.0.0.1", RemoteWire.PORT, pin, 6000);
            if (!running) { c.close(); return; }
            client = c;
            while (running) {
                Telemetry t = c.read();
                if (t == null) {
                    if (running) throw new IOException("受测端代理已结束连接");
                    break;
                }
                samples.add(t);
                onSample.accept(t);
            }
        } catch (Throwable e) {
            if (running) {
                String m = e.getMessage();
                onError.accept(m == null || m.isEmpty() ? e.toString() : m);
            }
        } finally {
            running = false;
            AgentClient c = client; client = null;
            if (c != null) c.close();
            adb.removeForward(device, RemoteWire.PORT);
        }
    }

    @Override public void stop() {
        running = false;
        AgentClient c = client; client = null;
        if (c != null) c.close();
        Thread t = readerThread;
        if (t != null) t.interrupt();
        adb.removeForward(device, RemoteWire.PORT);
    }

    @Override public boolean isRunning() { return running; }
    @Override public List<Telemetry> snapshot() { return new ArrayList<>(samples); }
    @Override public String transportLabel() { return "受测端代理 · PIN 已配对"; }
}
