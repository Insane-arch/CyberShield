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

    public static void main(String[] args) throws Exception {
        testTaskEncoding();
        System.out.println("PASS: Task wire bytes and legacy task decoding");
        testResponseDecoding();
        System.out.println("PASS: Response wire bytes and legacy response decoding");
        testInvalidMessages();
        System.out.println("PASS: Malformed and incomplete messages are rejected");
    }
}
