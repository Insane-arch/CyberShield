package cybershield;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;

final class WorkerExchange {
    private WorkerExchange() {
    }

    static String endpointLabel(InetSocketAddress endpoint) {
        String host = endpoint.getHostString();
        if (host.contains(":") && !host.startsWith("[")) {
            host = "[" + host + "]";
        }
        return host + ":" + endpoint.getPort();
    }

    static boolean isTransportFailure(IOException failure) {
        return classify(failure).retryable();
    }

    static DistributedBatch.FailureKind classify(IOException failure) {
        if (failure instanceof TimeoutFailure timeout) {
            return timeout.kind;
        }
        if (failure instanceof ConnectException) {
            return DistributedBatch.FailureKind.CONNECTION_REFUSED;
        }
        if (failure instanceof EOFException) {
            return DistributedBatch.FailureKind.CONNECTION_CLOSED;
        }
        if (failure instanceof SocketException) {
            return DistributedBatch.FailureKind.TRANSPORT;
        }
        return DistributedBatch.FailureKind.PROTOCOL;
    }

    private static final class TimeoutFailure extends IOException {
        private static final long serialVersionUID = 1L;
        private final DistributedBatch.FailureKind kind;

        private TimeoutFailure(DistributedBatch.FailureKind kind, String message, SocketTimeoutException cause) {
            super(message, cause);
            this.kind = kind;
        }
    }

    record TimedResponse(int count, DistributedBatch.ExchangeTiming timing) {
    }

    static int execute(Socket connection, InetSocketAddress endpoint, int size, int steps,
            int scenario, int connectTimeoutMs, int readTimeoutMs) throws IOException {
        return executeTimed(connection, endpoint, size, steps, scenario, connectTimeoutMs, readTimeoutMs).count();
    }

    static TimedResponse executeTimed(Socket connection, InetSocketAddress endpoint, int size, int steps,
            int scenario, int connectTimeoutMs, int readTimeoutMs) throws IOException {
        long connecting = System.nanoTime();
        try {
            connection.connect(endpoint, connectTimeoutMs);
        } catch (SocketTimeoutException failure) {
            throw new TimeoutFailure(DistributedBatch.FailureKind.CONNECT_TIMEOUT,
                    "Connection timeout after " + connectTimeoutMs
                    + " ms at " + endpointLabel(endpoint), failure);
        }
        long connectNanos = System.nanoTime() - connecting;
        connection.setSoTimeout(readTimeoutMs);
        DataOutputStream output = new DataOutputStream(connection.getOutputStream());
        DataInputStream input = new DataInputStream(connection.getInputStream());

        // Each connection contains one task, whose wire ID is always one.
        long writing = System.nanoTime();
        output.writeInt(1);
        new WorkerTaskMessage(1, new DistributedBatch.Task(size, steps, scenario)).writeTo(output);
        output.flush();

        long reading = System.nanoTime();
        try {
            int count = WorkerResponse.readFrom(input, 1, size).compromisedCount();
            var timing = new DistributedBatch.ExchangeTiming(connectNanos, reading - writing,
                    System.nanoTime() - reading);
            return new TimedResponse(count, timing);
        } catch (SocketTimeoutException failure) {
            throw new TimeoutFailure(DistributedBatch.FailureKind.READ_TIMEOUT,
                    "Read timeout after " + readTimeoutMs
                    + " ms at " + endpointLabel(endpoint), failure);
        }
    }
}
