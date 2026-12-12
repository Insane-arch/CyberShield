package cybershield;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.util.Arrays;

public final class WorkerProtocolChecks {
    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void testTaskEncoding() throws Exception {
        var message = new WorkerTaskMessage(2, new DistributedBatch.Task(1000, 999, NetworkFactory.PROTECTION));
        var buffer = new ByteArrayOutputStream();
        message.writeTo(new DataOutputStream(buffer));
        byte[] protocolBytes = {0, 0, 0, 2, 0, 0, 3, (byte) 0xe8, 0, 0, 3, (byte) 0xe7, 0, 0, 0, 2};
        check(Arrays.equals(buffer.toByteArray(), protocolBytes), "Task must use four big-endian integers in order");
        var input = new DataInputStream(new ByteArrayInputStream(protocolBytes));
        check(WorkerTaskMessage.readFrom(input, 2).equals(message), "Legacy task did not decode correctly");
        check(input.read() == -1, "Task decoder left bytes unread");
    }

    private static void testResponseDecoding() throws Exception {
        byte[] protocolBytes = {0, 0, 0, 2, 0, 0, 1, (byte) 0x90};
        var input = new DataInputStream(new ByteArrayInputStream(protocolBytes));
        WorkerResponse response = WorkerResponse.readFrom(input, 2, 400);
        check(response.equals(new WorkerResponse(2, 400)), "Legacy response did not decode correctly");
        check(input.read() == -1, "Response decoder left bytes unread");

        var buffer = new ByteArrayOutputStream();
        response.writeTo(new DataOutputStream(buffer));
        check(Arrays.equals(buffer.toByteArray(), protocolBytes), "Worker changed the response wire format");
    }

    private static void testInvalidMessages() throws Exception {
        var truncatedTask = new DataInputStream(new ByteArrayInputStream(new byte[] {0, 0, 0, 1}));
        try {
            WorkerTaskMessage.readFrom(truncatedTask, 1);
            throw new AssertionError("Accepted an incomplete task");
        } catch (EOFException expected) {
            // The caller handles a connection that ends mid-message.
        }

        byte[] invalidTask = {0, 0, 0, 1, 0, 0, 0, 2, 0, 0, 0, 0, 0, 0, 0, 0};
        var taskInput = new DataInputStream(new ByteArrayInputStream(invalidTask));
        try {
            WorkerTaskMessage.readFrom(taskInput, 1);
            throw new AssertionError("Accepted a task with an invalid computer count");
        } catch (IOException expected) {
            check(expected.getCause() instanceof IllegalArgumentException, "Expected task validation failure");
        }

        var wrongId = new DataInputStream(new ByteArrayInputStream(new byte[] {0, 0, 0, 2}));
        try {
            WorkerResponse.readFrom(wrongId, 1, 100);
            throw new AssertionError("Accepted a response intended for another task");
        } catch (IOException expected) {
            check(expected.getMessage() != null && expected.getMessage().startsWith("Unexpected task ID"),
                    "Expected a response ID error before reading the count");
        }
    }

    private static DataInputStream integers(int... values) throws IOException {
        var buffer = new ByteArrayOutputStream();
        var output = new DataOutputStream(buffer);
        for (int value : values) {
            output.writeInt(value);
        }
        return new DataInputStream(new ByteArrayInputStream(buffer.toByteArray()));
    }

    private static void testFramedProtocol() throws Exception {
        var protocol = WorkerProtocol.FRAMED_V1;
        var hello = new ByteArrayOutputStream();
        protocol.negotiate(integers(WorkerProtocol.MAGIC, 0, 1, 1), new DataOutputStream(hello), 2);
        var reply = new ByteArrayOutputStream();
        var offered = new DataInputStream(new ByteArrayInputStream(hello.toByteArray()));
        check(WorkerProtocol.accept(offered, new DataOutputStream(reply))
                .equals(new WorkerProtocol.Greeting(protocol, 2)), "Negotiation changed the task count");
        var response = new DataInputStream(new ByteArrayInputStream(reply.toByteArray()));
        check(response.readInt() == WorkerProtocol.MAGIC && response.readInt() == 0, "Invalid negotiation reply");
        reply.reset();
        check(WorkerProtocol.accept(integers(1), new DataOutputStream(reply)).protocol() == WorkerProtocol.LEGACY
                && reply.size() == 0, "Legacy request must receive no negotiation reply");

        var partialReply = new ByteArrayOutputStream();
        try {
            WorkerProtocol.accept(integers(WorkerProtocol.MAGIC, 1, 1), new DataOutputStream(partialReply));
            throw new AssertionError("Accepted an incomplete negotiation offer.");
        } catch (EOFException expected) {
            check(partialReply.size() == 0, "Worker answered an incomplete negotiation offer.");
        }
        try {
            protocol.negotiate(integers(WorkerProtocol.MAGIC, 0, 1), new DataOutputStream(hello), 2);
            throw new AssertionError("Accepted an incomplete negotiation acknowledgement.");
        } catch (EOFException expected) {
            // An incomplete acknowledgement is a transport failure.
        }

        checkRejection(2, 1, 1, WorkerProtocol.Problem.UNSUPPORTED_VERSION);
        checkRejection(1, 2, 1, WorkerProtocol.Problem.UNSUPPORTED_CAPABILITIES);
        checkRejection(1, 1, 101, WorkerProtocol.Problem.BATCH_LIMIT);

        var task = new WorkerTaskMessage(1, new DistributedBatch.Task(10, 3, 0));
        var frame = new ByteArrayOutputStream();
        protocol.writeTask(new DataOutputStream(frame), task);
        var input = new DataInputStream(new ByteArrayInputStream(frame.toByteArray()));
        check(protocol.readTask(input, 1).equals(task) && input.read() == -1, "Framed task did not round trip");
        frame.reset();
        protocol.writeResult(new DataOutputStream(frame), new WorkerResponse(2, 1));
        try {
            protocol.readResult(new DataInputStream(new ByteArrayInputStream(frame.toByteArray())), 1, 10);
            throw new AssertionError("Accepted a framed result for the wrong task.");
        } catch (IOException expected) {
            check(expected.getMessage().startsWith("Unexpected task ID"), "Expected response ID diagnostic");
        }
        checkFrameRejection(integers(2, 16), 1, WorkerProtocol.Problem.UNEXPECTED_TYPE);
        checkFrameRejection(integers(1, -1), 1, WorkerProtocol.Problem.INVALID_LENGTH);
        checkFrameRejection(integers(1, 17), 1, WorkerProtocol.Problem.INVALID_LENGTH);
        checkFrameRejection(integers(1, 16, 1, 10, 3, 0), 2, WorkerProtocol.Problem.INVALID_TASK);
        try {
            protocol.readTask(integers(1, 16, 1, 10), 1);
            throw new AssertionError("Accepted a truncated frame");
        } catch (EOFException expected) {
            // The worker reports truncated sessions and closes the connection.
        }
    }

    private static void testAdjacentTaskFrames() throws IOException {
        var first = new WorkerTaskMessage(1, new DistributedBatch.Task(10, 3, 0));
        var second = new WorkerTaskMessage(2, new DistributedBatch.Task(12, 5, 1));
        var protocol = WorkerProtocol.FRAMED_V1;
        var bytes = new ByteArrayOutputStream();
        var output = new DataOutputStream(bytes);
        protocol.writeTask(output, first);
        protocol.writeTask(output, second);

        var input = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        check(protocol.readTask(input, 1).equals(first), "First frame changed or lost its boundary.");
        check(protocol.readTask(input, 2).equals(second), "Second frame changed or lost its boundary.");
        check(input.read() == -1, "Framed tasks left unread bytes.");
    }

    private static void checkRejection(int version, int capabilities, int tasks, WorkerProtocol.Problem expected)
            throws IOException {
        var reply = new ByteArrayOutputStream();
        try {
            WorkerProtocol.accept(integers(WorkerProtocol.MAGIC, version, capabilities, tasks),
                    new DataOutputStream(reply));
            throw new AssertionError("Invalid negotiation succeeded");
        } catch (WorkerProtocol.Violation failure) {
            check(failure.problem == expected, "Unexpected negotiation failure");
            var response = new DataInputStream(new ByteArrayInputStream(reply.toByteArray()));
            check(response.readInt() == WorkerProtocol.MAGIC && response.readInt() == expected.code,
                    "Negotiation reply did not contain the rejection code");
        }
    }

    private static void checkFrameRejection(DataInputStream input, int expectedId, WorkerProtocol.Problem expected)
            throws IOException {
        try {
            WorkerProtocol.FRAMED_V1.readTask(input, expectedId);
            throw new AssertionError("Invalid frame decoded");
        } catch (WorkerProtocol.Violation failure) {
            check(failure.problem == expected, "Unexpected frame failure");
        }
    }

    public static void main(String[] args) throws Exception {
        testTaskEncoding();
        System.out.println("PASS: Task wire bytes and legacy task decoding");
        testResponseDecoding();
        System.out.println("PASS: Response wire bytes and legacy response decoding");
        testInvalidMessages();
        System.out.println("PASS: Malformed and incomplete messages are rejected");
        testFramedProtocol();
        testAdjacentTaskFrames();
        testDurableProtocol();
        System.out.println("PASS: Version negotiation, legacy compatibility and bounded framed messages");
    }

    private static void testDurableProtocol() throws Exception {
        var protocol = WorkerProtocol.FRAMED_DURABLE_V1;
        int capabilities = WorkerProtocol.FIXED_LENGTH_FRAMES | WorkerProtocol.DURABLE_TASK_IDENTITIES;
        checkRejection(1, capabilities, 1, WorkerProtocol.Problem.UNSUPPORTED_CAPABILITIES);
        var hello = new ByteArrayOutputStream();
        protocol.negotiate(integers(WorkerProtocol.MAGIC, 0, 1, capabilities), new DataOutputStream(hello), 1);
        var greeting = WorkerProtocol.accept(new DataInputStream(new ByteArrayInputStream(hello.toByteArray())),
                new DataOutputStream(new ByteArrayOutputStream()), true);
        check(greeting.protocol() == protocol, "Durable negotiation changed the capability.");
        var message = new WorkerTaskMessage(1, new DistributedBatch.Task(10, 3, 0));
        var identity = DurableTaskIdentity.forTask(new java.util.UUID(73, 81), 7, message.task());
        var durable = new WorkerProtocol.DurableTask(message, identity);
        var frame = new ByteArrayOutputStream();
        WorkerProtocol.writeDurableTask(new DataOutputStream(frame), durable);
        byte[] bytes = frame.toByteArray();
        var reassigned = new WorkerTaskMessage(2, message.task());
        var equivalentIdentity = DurableTaskIdentity.forTask(identity.executionId(), identity.slot(), message.task());
        frame.reset();
        WorkerProtocol.writeDurableTask(new DataOutputStream(frame),
                new WorkerProtocol.DurableTask(reassigned, equivalentIdentity));
        byte[] replay = frame.toByteArray();
        check(replay.length == bytes.length && Arrays.equals(bytes, 12, bytes.length, replay, 12, replay.length),
                "Rescheduling changed the serialized durable workload or identity.");
        check(WorkerProtocol.readDurableTask(new DataInputStream(new ByteArrayInputStream(replay)), 2)
                .identity().equals(identity), "Replay did not restore the original durable task identity.");
        check(WorkerProtocol.readDurableTask(new DataInputStream(new ByteArrayInputStream(bytes)), 1).equals(durable),
                "Durable task frame did not preserve identity.");
        try {
            var truncated = new ByteArrayInputStream(bytes, 0, bytes.length - 1);
            WorkerProtocol.readDurableTask(new DataInputStream(truncated), 1);
            throw new AssertionError("Accepted a truncated durable fingerprint.");
        } catch (EOFException expected) {
            // A partial identity must be reported as a transport failure.
        }
        bytes[bytes.length - 1] ^= 1;
        try {
            WorkerProtocol.readDurableTask(new DataInputStream(new ByteArrayInputStream(bytes)), 1);
            throw new AssertionError("Mismatched workload fingerprint accepted.");
        } catch (WorkerProtocol.Violation expected) {
            check(expected.problem == WorkerProtocol.Problem.INVALID_TASK, "Wrong durable validation failure.");
        }
    }
}
