package cybershield;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

public final class CoordinatorRetryChecks {
    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void checkAttempts(String name, int retries, String expectedError,
            int... replies) throws Exception {
        InetAddress loopback = InetAddress.getLoopbackAddress();
        try (ServerSocket server = new ServerSocket(0, 8, loopback)) {
            server.setSoTimeout(3000);
            FutureTask<Void> fixture = new FutureTask<>(() -> {
                for (int reply : replies) {
                    try (Socket connection = server.accept()) {
                        connection.setSoTimeout(3000);
                        DataInputStream input = new DataInputStream(connection.getInputStream());
                        check(input.readInt() == 1 && input.readInt() == 1
                                && input.readInt() == 100 && input.readInt() == 99
                                && input.readInt() == 0, "Unexpected request on a retry attempt");
                        if (reply != -1) {
                            DataOutputStream output = new DataOutputStream(connection.getOutputStream());
                            output.writeInt(reply == -2 ? 2 : 1);
                            output.writeInt(reply == -2 ? 100 : reply);
                            output.flush();
                        }
                    }
                }

                server.setSoTimeout(400);
                try (Socket unexpected = server.accept()) {
                    throw new AssertionError("Coordinator attempted an extra connection");
                } catch (SocketTimeoutException expected) {
                    return null;
                }
            });
            Thread thread = new Thread(fixture, "retry-fixture");
            thread.start();

            try {
                int result = MultiWorkerCoordinator.executeWithRetry(
                        new InetSocketAddress(loopback, server.getLocalPort()),
                        100, 99, 0, 1000, 1000, retries);
                check(expectedError == null && result == 100, "Unexpected successful result");
            } catch (IOException failure) {
                check(expectedError != null && (expectedError.equals("EOF")
                        ? failure instanceof EOFException
                        : failure.getMessage().contains(expectedError)), "Wrong failure: " + failure);
            }
            fixture.get(5, TimeUnit.SECONDS);
            System.out.println("PASS: " + name);
        }
    }

    private static void checkRetryDelayInterruption() throws Exception {
        InetAddress loopback = InetAddress.getLoopbackAddress();
        try (ServerSocket server = new ServerSocket(0, 1, loopback)) {
            server.setSoTimeout(2000);
            var endpoint = (InetSocketAddress) server.getLocalSocketAddress();
            var result = new FutureTask<Boolean>(() -> {
                try {
                    MultiWorkerCoordinator.executeWithRetry(endpoint, 100, 99, 0, 1000, 1000, 1, 5000);
                    return false;
                } catch (InterruptedIOException cancelled) {
                    return Thread.currentThread().isInterrupted();
                }
            });
            var coordinator = new Thread(result, "retry-delay-check");
            coordinator.setDaemon(true);
            coordinator.start();
            try {
                try (Socket first = server.accept()) {
                    first.setSoTimeout(2000);
                    check(first.getInputStream().readNBytes(20).length == 20, "First request was incomplete");
                }
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
                while (coordinator.getState() != Thread.State.TIMED_WAITING && System.nanoTime() < deadline) {
                    Thread.sleep(10);
                }
                check(coordinator.getState() == Thread.State.TIMED_WAITING, "Retry delay did not start");
                coordinator.interrupt();
                check(result.get(2, TimeUnit.SECONDS), "Interrupted retry did not preserve interruption");
            } finally {
                coordinator.interrupt();
            }
        }
        System.out.println("PASS: Interrupting a retry delay cancels the next attempt");
    }

    public static void main(String[] args) throws Exception {
        checkAttempts("Retry recovers after the first response is lost", 1, null, -1, 100);
        checkAttempts("Retry stops at the configured limit", 2, "EOF", -1, -1, -1);
        checkAttempts("Zero retries preserves single-attempt behavior", 0, "EOF", -1);
        checkAttempts("Wrong task IDs are terminal", 2, "Unexpected task ID", -2);
        checkAttempts("Out-of-range totals are terminal", 2, "Invalid compromised total", 101);
        checkRetryDelayInterruption();
    }
}
