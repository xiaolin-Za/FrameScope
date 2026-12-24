package local.calmpad.remote.host;

import java.util.List;
import java.util.function.Consumer;

/** Common lifecycle for direct USB ADB and installed-agent sessions. */
interface TelemetrySession extends AutoCloseable {
    void start(long intervalMs, Consumer<Telemetry> onSample, Consumer<String> onError);
    void stop();
    boolean isRunning();
    List<Telemetry> snapshot();
    String transportLabel();
    @Override default void close() { stop(); }
}
