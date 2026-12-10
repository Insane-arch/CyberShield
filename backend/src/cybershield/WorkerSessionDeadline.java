package cybershield;

import java.io.IOException;
import java.net.Socket;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** Absolute lifetime of one accepted simulation connection. */
final class WorkerSessionDeadline implements AutoCloseable {
    static final class Expired extends IOException {
        private static final long serialVersionUID = 1L;

        Expired() {
            super("Absolute worker session deadline exceeded.");
        }
    }

    private final long started = System.nanoTime();
    private final long limitNanos;
    private final ScheduledFuture<?> expiration;

    WorkerSessionDeadline(Socket connection, int timeoutMs, ScheduledExecutorService timer) {
        limitNanos = TimeUnit.MILLISECONDS.toNanos(timeoutMs);
        expiration = timeoutMs == 0 ? null : timer.schedule(() -> {
            try {
                connection.close();
            } catch (IOException ignored) {
                // The connection may already have finished and closed.
            }
        }, timeoutMs, TimeUnit.MILLISECONDS);
    }

    boolean enabled() {
        return expiration != null;
    }

    boolean expired() {
        return enabled() && System.nanoTime() - started >= limitNanos;
    }

    void check() throws Expired {
        if (expired()) {
            throw new Expired();
        }
    }

    @Override
    public void close() {
        if (enabled()) {
            expiration.cancel(false);
        }
    }
}
