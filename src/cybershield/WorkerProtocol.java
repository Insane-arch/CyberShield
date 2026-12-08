package cybershield;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.SocketTimeoutException;

/** Explicit opt-in framing for the TCP simulation protocol. */
public enum WorkerProtocol {
    LEGACY, FRAMED_V1;

    static final int MAGIC = 0x43535750;
    static final int VERSION = 1;
    static final int FIXED_LENGTH_FRAMES = 1;
    static final int MAX_TASKS = 100;
    private static final int TASK = 1;
    private static final int RESULT = 2;
    private static final int TASK_BYTES = 4 * Integer.BYTES;
    private static final int RESULT_BYTES = 2 * Integer.BYTES;

    enum Problem {
        UNSUPPORTED_VERSION(1), UNSUPPORTED_CAPABILITIES(2), BATCH_LIMIT(3),
        UNEXPECTED_TYPE(4), INVALID_LENGTH(5), INVALID_TASK(6), TRUNCATED(7), PEER_DENIED(8);

        final int code;

        Problem(int code) {
            this.code = code;
        }
    }

    static final class Violation extends IOException {
        private static final long serialVersionUID = 1L;
        final Problem problem;

        Violation(Problem problem, String message, Throwable cause) {
            super(message, cause);
            this.problem = problem;
        }
    }

    record Greeting(WorkerProtocol protocol, int tasks) {
    }

    void negotiate(DataInputStream input, DataOutputStream output, int tasks) throws IOException {
        output.writeInt(MAGIC);
        output.writeInt(VERSION);
        output.writeInt(FIXED_LENGTH_FRAMES);
        output.writeInt(tasks);
        output.flush();
        int marker = input.readInt();
        int status = input.readInt();
        int acceptedVersion = input.readInt();
        int capabilities = input.readInt();
        if (marker != MAGIC || status != 0 || acceptedVersion != VERSION || capabilities != FIXED_LENGTH_FRAMES) {
            throw new IOException("Framed worker negotiation rejected or incompatible (status " + status + ").");
        }
    }

    static Greeting accept(DataInputStream input, DataOutputStream output) throws IOException {
        int first = input.readInt();
        if (first != MAGIC) {
            validateTasks(first);
            return new Greeting(LEGACY, first);
        }
        int tasks;
        try {
            int version = input.readInt();
            int capabilities = input.readInt();
            tasks = input.readInt();
            if (version != VERSION) {
                throw new Violation(Problem.UNSUPPORTED_VERSION, "Unsupported worker protocol version.", null);
            }
            if (capabilities != FIXED_LENGTH_FRAMES) {
                throw new Violation(Problem.UNSUPPORTED_CAPABILITIES, "Unsupported worker protocol capabilities.", null);
            }
            validateTasks(tasks);
        } catch (Violation failure) {
            acknowledge(output, failure.problem.code);
            throw failure;
        }
        acknowledge(output, 0);
        return new Greeting(FRAMED_V1, tasks);
    }

    private static void validateTasks(int tasks) throws Violation {
        if (tasks < 1 || tasks > MAX_TASKS) {
            throw new Violation(Problem.BATCH_LIMIT, "Task count must be between 1 and 100.", null);
        }
    }

    private static void acknowledge(DataOutputStream output, int status) throws IOException {
        output.writeInt(MAGIC);
        output.writeInt(status);
        output.writeInt(VERSION);
        output.writeInt(FIXED_LENGTH_FRAMES);
        output.flush();
    }

    WorkerTaskMessage readTask(DataInputStream input, int id) throws IOException {
        if (this == FRAMED_V1) {
            readHeader(input, TASK, TASK_BYTES);
        }
        try {
            return WorkerTaskMessage.readFrom(input, id);
        } catch (EOFException | SocketTimeoutException transport) {
            throw transport;
        } catch (IOException failure) {
            throw new Violation(Problem.INVALID_TASK, failure.getMessage(), failure);
        }
    }

    void writeTask(DataOutputStream output, WorkerTaskMessage message) throws IOException {
        if (this == FRAMED_V1) {
            writeHeader(output, TASK, TASK_BYTES);
        }
        message.writeTo(output);
    }

    WorkerResponse readResult(DataInputStream input, int id, int maxCount) throws IOException {
        if (this == FRAMED_V1) {
            readHeader(input, RESULT, RESULT_BYTES);
        }
        return WorkerResponse.readFrom(input, id, maxCount);
    }

    void writeResult(DataOutputStream output, WorkerResponse response) throws IOException {
        if (this == FRAMED_V1) {
            writeHeader(output, RESULT, RESULT_BYTES);
        }
        response.writeTo(output);
    }

    private static void writeHeader(DataOutputStream output, int type, int length) throws IOException {
        output.writeInt(type);
        output.writeInt(length);
    }

    private static void readHeader(DataInputStream input, int type, int length) throws IOException {
        if (input.readInt() != type) {
            throw new Violation(Problem.UNEXPECTED_TYPE, "Unexpected worker frame type.", null);
        }
        if (input.readInt() != length) {
            throw new Violation(Problem.INVALID_LENGTH, "Invalid worker frame length.", null);
        }
    }
}
