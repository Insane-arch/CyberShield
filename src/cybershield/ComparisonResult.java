package cybershield;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;

record ComparisonResult(ComparisonMode mode, ComparisonWorkload workload, List<Task> tasks,
                        Map<ComparisonTiming, Duration> timings, int parallelism, boolean engineStatesVerified) {
    record Task(CpuWorkload.Defence defence, int compromised, List<CpuExecutionResult.NodeState> finalStates) {
        Task {
            Objects.requireNonNull(defence);
            finalStates = List.copyOf(finalStates);
        }
    }

    ComparisonResult {
        Objects.requireNonNull(mode);
        Objects.requireNonNull(workload);
        tasks = List.copyOf(tasks);
        timings = Map.copyOf(timings);
        if (parallelism < 1 || timings.isEmpty() || timings.values().stream().anyMatch(Duration::isNegative)) {
            throw new IllegalArgumentException("Invalid comparison timing or parallelism.");
        }
        if (tasks.size() != workload.tasks()) {
            throw new IllegalArgumentException("The result must contain every workload scenario.");
        }
        var expected = workload.scenarios(1);
        for (int index = 0; index < tasks.size(); index++) {
            Task task = tasks.get(index);
            if (task.defence() != expected.get(index).defence() || task.compromised() < 0
                    || task.compromised() > workload.computers()
                    || (!task.finalStates().isEmpty() && task.finalStates().size() != workload.computers())) {
                throw new IllegalArgumentException("Invalid result for workload task " + (index + 1) + ".");
            }
        }
    }
}
