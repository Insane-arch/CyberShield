package cybershield;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

record DistributedResult(int computers, int steps, Duration elapsed, List<Task> tasks) {
    record Task(int id, String executor, CpuWorkload.Defence defence, int local, int remote) {
        Task {
            Objects.requireNonNull(executor);
            Objects.requireNonNull(defence);
            if (id < 1 || executor.isBlank() || local < 0 || remote < 0) {
                throw new IllegalArgumentException("Invalid distributed task result.");
            }
        }

        boolean matches() {
            return local == remote;
        }
    }

    DistributedResult {
        Objects.requireNonNull(elapsed);
        tasks = List.copyOf(tasks);
        if (computers < 3 || steps < 0 || elapsed.isNegative() || tasks.isEmpty()) {
            throw new IllegalArgumentException("Invalid distributed run result.");
        }
        for (int index = 0; index < tasks.size(); index++) {
            Task task = tasks.get(index);
            if (task.id() != index + 1 || task.local() > computers || task.remote() > computers) {
                throw new IllegalArgumentException("Invalid task ordering or compromised count.");
            }
        }
    }

    boolean matches() {
        return tasks.stream().allMatch(Task::matches);
    }
}
