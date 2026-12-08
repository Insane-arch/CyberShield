package cybershield;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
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

    public static void main(String[] args) throws Exception {
        testTaskEncoding();
        System.out.println("PASS: Task wire bytes and legacy task decoding");
    }
}
