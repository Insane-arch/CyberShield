package cybershield;

import java.util.Objects;

/** A simulation request with a one-based ID scoped to its TCP session. */
record WorkerTaskMessage(int id, DistributedBatch.Task task) {
    WorkerTaskMessage {
        if (id < 1) {
            throw new IllegalArgumentException("Task ID must be positive.");
        }
        Objects.requireNonNull(task, "task");
    }
}
