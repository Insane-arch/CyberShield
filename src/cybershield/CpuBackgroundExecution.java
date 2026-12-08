package cybershield;

import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

final class CpuBackgroundExecution {
    record Completion<T>(T result, Exception failure) {}

    private CpuBackgroundExecution() {}

    static Thread start(CpuWorkload workload, CpuExecutionResult.Mode mode,
                        Consumer<Completion<CpuExecutionResult>> completed) {
        return start(() -> new CpuExecutionService().run(workload, mode), completed);
    }

    static Thread benchmark(CpuBenchmarkPlan plan, Consumer<Completion<CpuBenchmarkResult>> completed) {
        return start(() -> new CpuBenchmarkService().run(plan), completed);
    }

    static Thread export(Path destination, CpuBenchmarkResult result, Consumer<Completion<Path>> completed) {
        return start(() -> {
            CpuBenchmarkCsv.write(destination, result);
            return destination;
        }, completed);
    }

    private static <T> Thread start(Callable<T> job, Consumer<Completion<T>> completed) {
        var thread = new Thread(() -> {
            Completion<T> outcome;
            try {
                outcome = new Completion<>(job.call(), null);
            } catch (Exception failure) {
                outcome = new Completion<>(null, failure);
            }
            var completedOutcome = outcome;
            boolean interrupted = Thread.interrupted() || completedOutcome.failure() instanceof InterruptedException;
            try {
                SwingUtilities.invokeLater(() -> completed.accept(completedOutcome));
            } finally {
                if (interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        }, "CyberShield-CPU-Execution");
        thread.start();
        return thread;
    }
}
