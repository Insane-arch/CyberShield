package cybershield;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.Objects;

/** A simulation request with a one-based ID scoped to its TCP session. */
record WorkerTaskMessage(int id, DistributedBatch.Task task) {
    WorkerTaskMessage {
        if (id < 1) {
            throw new IllegalArgumentException("Task ID must be positive.");
        }
        Objects.requireNonNull(task, "task");
    }

    void writeTo(DataOutput output) throws IOException {
        output.writeInt(id);
        output.writeInt(task.computers());
        output.writeInt(task.steps());
        output.writeInt(task.scenario());
    }

    static WorkerTaskMessage readFrom(DataInput input, int expectedId) throws IOException {
        int id = input.readInt();
        int size = input.readInt();
        int steps = input.readInt();
        int scenario = input.readInt();
        if (id != expectedId) {
            throw new IOException("Invalid parameters for task " + id + ". Expected task ID " + expectedId);
        }
        try {
            return new WorkerTaskMessage(id, new DistributedBatch.Task(size, steps, scenario));
        } catch (IllegalArgumentException failure) {
            throw new IOException("Invalid parameters for task " + id, failure);
        }
    }
}
