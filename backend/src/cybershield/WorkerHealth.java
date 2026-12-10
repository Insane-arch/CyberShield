package cybershield;

import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;

/** Checks explicitly configured worker health ports. */
public final class WorkerHealth {
    private static final int MAGIC = 0x4353484c;
    private static final int VERSION = 1;
    private static final int READY = 1;
    private static final int BUSY = 2;
    private static final int REQUEST_TIMEOUT_MS = 1000;

    public enum State { READY, BUSY, UNREACHABLE, INVALID_RESPONSE }

    public record Observation(InetSocketAddress endpoint, State state, Instant checkedAt, String diagnostic) {
        public boolean isResponding() {
            return state == State.READY || state == State.BUSY;
        }
    }

    private WorkerHealth() {
    }

    /** Uses the timeout for both connection establishment and each response read. */
    public static Observation check(InetSocketAddress endpoint, int timeoutMs) {
        validateEndpoint(endpoint);
        if (timeoutMs < 1) {
            throw new IllegalArgumentException("Supply a positive health timeout.");
        }
        try (Socket socket = new Socket()) {
            socket.connect(endpoint, timeoutMs);
            socket.setSoTimeout(timeoutMs);
            var output = new DataOutputStream(socket.getOutputStream());
            var input = new DataInputStream(socket.getInputStream());
            output.writeInt(MAGIC);
            output.writeInt(VERSION);
            output.flush();
            if (input.readInt() != MAGIC || input.readInt() != VERSION) {
                return observed(endpoint, State.INVALID_RESPONSE, "Unexpected health protocol header.");
            }
            return switch (input.readInt()) {
                case READY -> observed(endpoint, State.READY, null);
                case BUSY -> observed(endpoint, State.BUSY, null);
                default -> observed(endpoint, State.INVALID_RESPONSE, "Unknown worker health state.");
            };
        } catch (EOFException failure) {
            return observed(endpoint, State.INVALID_RESPONSE, "Incomplete health response.");
        } catch (IOException failure) {
            return observed(endpoint, State.UNREACHABLE, failure.toString());
        }
    }

    static void validateEndpoint(InetSocketAddress endpoint) {
        if (endpoint.isUnresolved() || endpoint.getPort() == 0) {
            throw new IllegalArgumentException("Supply a resolved endpoint with a valid port.");
        }
    }

    private static Observation observed(InetSocketAddress endpoint, State state, String diagnostic) {
        return new Observation(endpoint, state, Instant.now(), diagnostic);
    }

    static final class Listener implements Closeable {
        private final ServerSocket server;
        private final AtomicBoolean busy;
        private Socket active;

        Listener(InetSocketAddress endpoint, AtomicBoolean busy) throws IOException {
            this.server = new ServerSocket(endpoint.getPort(), 0, endpoint.getAddress());
            this.busy = busy;
            Thread thread = new Thread(this::serve, "CyberShield-worker-health");
            thread.setDaemon(true);
            thread.start();
        }

        private void serve() {
            while (!server.isClosed()) {
                Socket accepted;
                try {
                    accepted = server.accept();
                } catch (IOException failure) {
                    if (!server.isClosed()) {
                        System.err.println("Worker health listener failed: " + failure);
                    }
                    return;
                }
                try (Socket socket = accepted) {
                    if (!register(socket)) {
                        return;
                    }
                    socket.setSoTimeout(REQUEST_TIMEOUT_MS);
                    var input = new DataInputStream(socket.getInputStream());
                    if (input.readInt() == MAGIC && input.readInt() == VERSION) {
                        var output = new DataOutputStream(socket.getOutputStream());
                        output.writeInt(MAGIC);
                        output.writeInt(VERSION);
                        output.writeInt(busy.get() ? BUSY : READY);
                        output.flush();
                    }
                } catch (IOException ignored) {
                    // Each health connection is independent of the simulation service.
                }
            }
        }

        private synchronized boolean register(Socket socket) {
            if (server.isClosed()) {
                return false;
            }
            active = socket;
            return true;
        }

        @Override
        public synchronized void close() throws IOException {
            try {
                server.close();
            } finally {
                if (active != null) {
                    active.close();
                }
            }
        }
    }
}
