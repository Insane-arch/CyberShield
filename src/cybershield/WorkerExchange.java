package cybershield;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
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
        return failure instanceof SocketException || failure instanceof EOFException
                || failure.getCause() instanceof SocketTimeoutException;
    }

    static int execute(Socket connection, InetSocketAddress endpoint, int size, int steps,
            int scenario, int connectTimeoutMs, int readTimeoutMs) throws IOException {
        try {
            connection.connect(endpoint, connectTimeoutMs);
        } catch (SocketTimeoutException failure) {
            throw new IOException("Connection timeout after " + connectTimeoutMs
                    + " ms at " + endpointLabel(endpoint), failure);
        }
        connection.setSoTimeout(readTimeoutMs);
        DataOutputStream output = new DataOutputStream(connection.getOutputStream());
        DataInputStream input = new DataInputStream(connection.getInputStream());

        // Each connection contains one task, whose wire ID is always one.
        output.writeInt(1);
        output.writeInt(1);
        output.writeInt(size);
        output.writeInt(steps);
        output.writeInt(scenario);
        output.flush();

        int returnedTaskId;
        int result;
        try {
            returnedTaskId = input.readInt();
            if (returnedTaskId != 1) {
                throw new IOException("Unexpected task ID: " + returnedTaskId);
            }
            result = input.readInt();
        } catch (SocketTimeoutException failure) {
            throw new IOException("Read timeout after " + readTimeoutMs
                    + " ms at " + endpointLabel(endpoint), failure);
        }
        if (result < 0 || result > size) {
            throw new IOException("Invalid compromised total: " + result);
        }
        return result;
    }
}
