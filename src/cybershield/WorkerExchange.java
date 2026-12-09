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
import java.util.function.BiConsumer;

final class WorkerExchange {
    enum WriteStage { STARTED, FLUSHED }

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
        return open(connection, endpoint, 1, connectTimeoutMs, readTimeoutMs)
                .execute(1, new DistributedBatch.Task(size, steps, scenario));
    }

    static Session open(Socket connection, InetSocketAddress endpoint, int taskCount,
            int connectTimeoutMs, int readTimeoutMs) throws IOException {
        return open(connection, endpoint, taskCount, connectTimeoutMs, readTimeoutMs, WorkerProtocol.LEGACY);
    }

    static Session open(Socket connection, InetSocketAddress endpoint, int taskCount,
            int connectTimeoutMs, int readTimeoutMs, WorkerProtocol protocol) throws IOException {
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
        var output = new DataOutputStream(connection.getOutputStream());
        var input = new DataInputStream(connection.getInputStream());
        if (protocol != WorkerProtocol.LEGACY) {
            try {
                protocol.negotiate(input, output, taskCount);
            } catch (SocketTimeoutException failure) {
                throw readTimeout(endpoint, readTimeoutMs, failure);
            }
        }
        return new Session(endpoint, readTimeoutMs, connectNanos, taskCount, protocol, input, output);
    }

    private static TimeoutFailure readTimeout(InetSocketAddress endpoint, int timeout, SocketTimeoutException cause) {
        return new TimeoutFailure(DistributedBatch.FailureKind.READ_TIMEOUT,
                "Read timeout after " + timeout + " ms at " + endpointLabel(endpoint), cause);
    }

    record Session(InetSocketAddress endpoint, int readTimeoutMs, long connectNanos, int taskCount,
            WorkerProtocol protocol, DataInputStream input, DataOutputStream output) {
        TimedResponse execute(int id, DistributedBatch.Task task) throws IOException {
            return execute(id, task, null);
        }

        TimedResponse execute(int id, DistributedBatch.Task task, BiConsumer<Integer, WriteStage> observer)
                throws IOException {
            return execute(id, task, observer, null);
        }

        TimedResponse execute(int id, DistributedBatch.Task task, BiConsumer<Integer, WriteStage> observer,
                DurableTaskIdentity identity) throws IOException {
            if (observer != null) {
                observer.accept(id, WriteStage.STARTED);
            }
            long writing = System.nanoTime();
            if (id == 1 && protocol == WorkerProtocol.LEGACY) {
                output.writeInt(taskCount);
            }
            var message = new WorkerTaskMessage(id, task);
            if (protocol == WorkerProtocol.FRAMED_DURABLE_V1) {
                WorkerProtocol.writeDurableTask(output, new WorkerProtocol.DurableTask(message, identity));
            } else {
                protocol.writeTask(output, message);
            }
            output.flush();

            long reading = System.nanoTime();
            if (observer != null) {
                observer.accept(id, WriteStage.FLUSHED);
            }
            try {
                int count = protocol.readResult(input, id, task.computers()).compromisedCount();
                var timing = new DistributedBatch.ExchangeTiming(id == 1 ? connectNanos : 0, reading - writing,
                        System.nanoTime() - reading);
                return new TimedResponse(count, timing);
            } catch (SocketTimeoutException failure) {
                throw readTimeout(endpoint, readTimeoutMs, failure);
            }
        }
    }
}
