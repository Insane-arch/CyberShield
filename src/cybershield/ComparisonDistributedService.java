package cybershield;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

final class ComparisonDistributedService {
    ComparisonResult mpi(ComparisonWorkload workload, MpjConfiguration config, Consumer<String> output)
            throws IOException, InterruptedException {
        ComparisonMode.MPI_RANKS.requireCompatible(workload);
        var result = new MpjExecutionService().execute(config, output);
        var tasks = result.tasks().stream()
                .map(row -> new ComparisonResult.Task(row.defence(), row.remote(), List.of())).toList();
        return new ComparisonResult(ComparisonMode.MPI_RANKS, workload, tasks,
                Map.of(ComparisonTiming.PROCESS, result.elapsed()), config.ranks(), false);
    }

    ComparisonResult tcp(ComparisonWorkload workload, DistributedConfiguration config, boolean manageWorkers,
                         Consumer<String> output) throws IOException, InterruptedException {
        ComparisonMode.TCP_WORKERS.requireCompatible(workload);
        var coordinator = new DistributedCoordinatorService();
        var tasks = new ArrayList<ComparisonResult.Task>();
        Duration elapsed = Duration.ZERO;
        for (int group = 0; group < workload.repetitions(); group++) {
            if (output != null) {
                output.accept("TCP scenario group " + (group + 1) + " of " + workload.repetitions() + System.lineSeparator());
            }
            var result = manageWorkers ? coordinator.executeWithLoopbackWorkers(config, output)
                    : coordinator.execute(config, output);
            for (var row : result.tasks()) {
                tasks.add(new ComparisonResult.Task(row.defence(), row.remote(), List.of()));
            }
            elapsed = elapsed.plus(result.elapsed());
        }
        return new ComparisonResult(ComparisonMode.TCP_WORKERS, workload, tasks,
                Map.of(ComparisonTiming.PROCESS, elapsed), config.endpoints().size(), false);
    }
}
