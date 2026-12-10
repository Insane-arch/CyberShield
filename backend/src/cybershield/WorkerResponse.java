package cybershield;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/** The verified session ID and final compromised count returned for one task. */
record WorkerResponse(int taskId, int compromisedCount) {
    void writeTo(DataOutput output) throws IOException {
        output.writeInt(taskId);
        output.writeInt(compromisedCount);
    }

    static WorkerResponse readFrom(DataInput input, int expectedTaskId, int maxCount) throws IOException {
        int taskId = input.readInt();
        if (taskId != expectedTaskId) {
            throw new IOException("Unexpected task ID: " + taskId + " (expected " + expectedTaskId + ")");
        }
        int count = input.readInt();
        if (count < 0 || count > maxCount) {
            throw new IOException("Invalid compromised total: " + count + " (maximum " + maxCount + ")");
        }
        return new WorkerResponse(taskId, count);
    }
}
