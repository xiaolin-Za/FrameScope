package local.calmpad.remote.host;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import local.calmpad.remote.RemoteWire;

/** Blocking PIN-authenticated client for the installed Android target agent. */
final class AgentClient implements AutoCloseable {
    private final Socket socket;
    private final BufferedReader in;
    private final BufferedWriter out;

    private AgentClient(Socket socket) throws IOException {
        this.socket = socket;
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        this.out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
    }

    static AgentClient connect(String host, int port, String pin, int timeoutMs) throws IOException {
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            socket.setSoTimeout(timeoutMs);
            AgentClient client = new AgentClient(socket);
            client.out.write(RemoteWire.hello(pin.trim()));
            client.out.flush();
            String reply = client.in.readLine();
            if (reply == null) throw new IOException("代理没有响应");
            if (!reply.equals("OK " + RemoteWire.VERSION)) {
                if (reply.startsWith("ERR ")) throw new IOException("配对码不正确或代理拒绝连接");
                throw new IOException("代理握手响应异常");
            }
            socket.setSoTimeout(0);
            return client;
        } catch (IOException e) {
            try { socket.close(); } catch (IOException ignored) {}
            throw e;
        }
    }

    /** Returns null on clean EOF; throws on socket/parser error. */
    Telemetry read() throws IOException {
        while (true) {
            String line = in.readLine();
            if (line == null) return null;
            if (line.isEmpty()) continue;
            if (!RemoteWire.isSample(line)) continue;
            RemoteWire.Sample s = RemoteWire.decodeSample(line);
            return new Telemetry(s.epochMs, s.elapsedMs, s.app, s.layer,
                    s.fps, s.frameMs, s.p95Ms, s.p99Ms, s.low1Fps, s.jitterMs, s.frames,
                    s.cpuPct, s.gpuPct, s.availableGiB, s.cpuTempC, s.gpuTempC,
                    s.batteryTempC, s.batteryPct, s.maxCpuMHz, s.powerW,
                    s.appRssMiB, s.backgroundProcesses, s.backgroundTop, s.powerState);
        }
    }

    @Override public void close() {
        try { out.close(); } catch (IOException ignored) {}
        try { in.close(); } catch (IOException ignored) {}
        try { socket.close(); } catch (IOException ignored) {}
    }
}
