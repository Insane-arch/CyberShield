package cybershield;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.SocketTimeoutException;

/** Explicit opt-in framing for the TCP simulation protocol. */
public enum WorkerProtocol {
    LEGACY, FRAMED_V1, FRAMED_DURABLE_V1;

    static final int MAGIC = 0x43535750;
    static final int VERSION = 1;
    static final int FIXED_LENGTH_FRAMES = 1;
    static final int DURABLE_TASK_IDENTITIES = 2;
    static final int MAX_TASKS = 100;
    private static final int TASK = 1;
    private static final int RESULT = 2;
    private static final int DURABLE_TASK = 3;
    private static final int TASK_BYTES = 4 * Integer.BYTES;
    private static final int RESULT_BYTES = 2 * Integer.BYTES;
    private static final int DURABLE_TASK_BYTES = TASK_BYTES + 2 * Long.BYTES + Integer.BYTES + 32;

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

    record DurableTask(WorkerTaskMessage message, DurableTaskIdentity identity) {
    }

    private int capabilities() {
        return this == FRAMED_DURABLE_V1 ? FIXED_LENGTH_FRAMES | DURABLE_TASK_IDENTITIES : FIXED_LENGTH_FRAMES;
    }

    void negotiate(DataInputStream input, DataOutputStream output, int tasks) throws IOException {
        output.writeInt(MAGIC);
        output.writeInt(VERSION);
        output.writeInt(capabilities());
        output.writeInt(tasks);
        output.flush();
        int marker = input.readInt();
        int status = input.readInt();
        int acceptedVersion = input.readInt();
        int capabilities = input.readInt();
        if (marker != MAGIC || status != 0 || acceptedVersion != VERSION || capabilities != capabilities()) {
            throw new IOException("Framed worker negotiation rejected or incompatible (status " + status + ").");
        }
    }

    static Greeting accept(DataInputStream input, DataOutputStream output) throws IOException {
        return accept(input, output, false);
    }

    static Greeting accept(DataInputStream input, DataOutputStream output, boolean durableEnabled) throws IOException {
        int first = input.readInt();
        if (first != MAGIC) {
            validateTasks(first);
            return new Greeting(LEGACY, first);
        }
        int tasks;
        WorkerProtocol selected;
        try {
            int version = input.readInt();
            int capabilities = input.readInt();
            tasks = input.readInt();
            if (version != VERSION) {
                throw new Violation(Problem.UNSUPPORTED_VERSION, "Unsupported worker protocol version.", null);
            }
            if (capabilities == FIXED_LENGTH_FRAMES) {
                selected = FRAMED_V1;
            } else if (durableEnabled && capabilities == FRAMED_DURABLE_V1.capabilities()) {
                selected = FRAMED_DURABLE_V1;
            } else {
                throw new Violation(Problem.UNSUPPORTED_CAPABILITIES, "Unsupported worker protocol capabilities.", null);
            }
            validateTasks(tasks);
        } catch (Violation failure) {
            acknowledge(output, failure.problem.code, FIXED_LENGTH_FRAMES);
            throw failure;
        }
        acknowledge(output, 0, selected.capabilities());
        return new Greeting(selected, tasks);
    }

    private static void validateTasks(int tasks) throws Violation {
        if (tasks < 1 || tasks > MAX_TASKS) {
            throw new Violation(Problem.BATCH_LIMIT, "Task count must be between 1 and 100.", null);
        }
    }

    private static void acknowledge(DataOutputStream output, int status, int capabilities) throws IOException {
        output.writeInt(MAGIC);
        output.writeInt(status);
        output.writeInt(VERSION);
        output.writeInt(capabilities);
        output.flush();
    }

    WorkerTaskMessage readTask(DataInputStream input, int id) throws IOException {
        if (this == FRAMED_DURABLE_V1) {
            throw new IllegalStateException("Durable sessions require an explicit task identity.");
        }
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
        if (this == FRAMED_DURABLE_V1) {
            throw new IllegalStateException("Durable sessions require an explicit task identity.");
        }
        if (this == FRAMED_V1) {
            writeHeader(output, TASK, TASK_BYTES);
        }
        message.writeTo(output);
    }

    WorkerResponse readResult(DataInputStream input, int id, int maxCount) throws IOException {
        if (this != LEGACY) {
            readHeader(input, RESULT, RESULT_BYTES);
        }
        return WorkerResponse.readFrom(input, id, maxCount);
    }

    void writeResult(DataOutputStream output, WorkerResponse response) throws IOException {
        if (this != LEGACY) {
            writeHeader(output, RESULT, RESULT_BYTES);
        }
        response.writeTo(output);
    }

    static void writeDurableTask(DataOutputStream output, DurableTask task) throws IOException {
        var identity = task.identity();
        if (!identity.matches(task.message().task())) {
            throw new IllegalArgumentException("Durable identity must match the task workload.");
        }
        writeHeader(output, DURABLE_TASK, DURABLE_TASK_BYTES);
        task.message().writeTo(output);
        output.writeLong(identity.executionId().getMostSignificantBits());
        output.writeLong(identity.executionId().getLeastSignificantBits());
        output.writeInt(identity.slot());
        output.write(java.util.HexFormat.of().parseHex(identity.workloadFingerprint()));
    }

    static DurableTask readDurableTask(DataInputStream input, int id) throws IOException {
        readHeader(input, DURABLE_TASK, DURABLE_TASK_BYTES);
        try {
            var message = WorkerTaskMessage.readFrom(input, id);
            var execution = new java.util.UUID(input.readLong(), input.readLong());
            int slot = input.readInt();
            byte[] digest = new byte[32];
            input.readFully(digest);
            var identity = new DurableTaskIdentity(execution, slot, java.util.HexFormat.of().formatHex(digest));
            if (!identity.matches(message.task())) {
                throw new IllegalArgumentException("Durable fingerprint does not match the task workload.");
            }
            return new DurableTask(message, identity);
        } catch (EOFException | SocketTimeoutException transport) {
            throw transport;
        } catch (IllegalArgumentException | IOException invalid) {
            throw new Violation(Problem.INVALID_TASK, invalid.getMessage(), invalid);
        }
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
