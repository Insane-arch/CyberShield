package cybershield;

import java.io.IOException;
import java.util.ArrayList;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class ComparisonService {
    private final Supplier<ProjectPaths> paths;
    private final ComparisonCpuService cpu = new ComparisonCpuService();
    private final ComparisonDistributedService distributed = new ComparisonDistributedService();

    ComparisonService(Supplier<ProjectPaths> paths) {
        this.paths = paths;
    }

    Thread start(ComparisonRequest request, Consumer<String> activity, Consumer<ComparisonRun> success,
                 Consumer<Exception> failure) {
        return Thread.ofPlatform().daemon(false).name("CyberShield-comparison").start(() -> {
            try {
                success.accept(run(request, activity));
            } catch (InterruptedException | CancellationException cancelled) {
                failure.accept(new InterruptedException("Comparison cancelled."));
            } catch (IOException | RuntimeException problem) {
                failure.accept(problem);
            }
        });
    }

    ComparisonRun run(ComparisonRequest request, Consumer<String> output) throws IOException, InterruptedException {
        var workload = request.workload();
        output.accept("Running sequential Java reference…" + System.lineSeparator());
        var reference = cpu.sequential(workload);
        String note = "";
        if (request.modes().contains(ComparisonMode.TCP_WORKERS) || request.modes().contains(ComparisonMode.MPI_RANKS)) {
            try {
                reference = ComparisonProcessBaseline.measure(reference);
            } catch (IOException failure) {
                note = "Subprocess baseline unavailable. " + failure.getMessage();
            }
        }
        var rows = new ArrayList<ComparisonRun.Row>();
        rows.add(new ComparisonRun.Row(reference.mode(), reference, ComparisonCorrectness.verify(reference, reference), ""));
        for (var mode : ComparisonMode.values()) {
            if (mode == ComparisonMode.SEQUENTIAL_CPU || !request.modes().contains(mode)) {
                continue;
            }
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Comparison cancelled.");
            }
            output.accept("Running " + mode + "…" + System.lineSeparator());
            try {
                var candidate = runMode(request, mode, output);
                rows.add(new ComparisonRun.Row(mode, candidate, ComparisonCorrectness.verify(reference, candidate), ""));
            } catch (IOException | IllegalArgumentException | IllegalStateException failure) {
                rows.add(ComparisonRun.Row.failed(mode, failure.getMessage()));
                output.accept(mode + " failed. " + failure.getMessage() + System.lineSeparator());
            }
        }
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("Comparison cancelled.");
        }
        return new ComparisonRun(request, reference, rows, note);
    }

    private ComparisonResult runMode(ComparisonRequest request, ComparisonMode mode, Consumer<String> output)
            throws IOException, InterruptedException {
        var workload = request.workload();
        return switch (mode) {
            case SEQUENTIAL_CPU -> cpu.sequential(workload);
            case MULTITHREADED_CPU -> cpu.multithreaded(workload, request.cpuWorkers());
            case DATA_PARALLEL_CPU -> cpu.dataParallel(workload, request.cpuWorkers());
            case THREAD_POOL_CPU -> cpu.threadPool(workload, request.cpuWorkers());
            case CUDA_GPU -> new ComparisonCudaService(paths.get()).run(workload, request.cudaBlockSize());
            case TCP_WORKERS -> distributed.tcp(workload, request.tcp(), request.manageWorkers(), output);
            case MPI_RANKS -> distributed.mpi(workload, request.mpi(), output);
        };
    }
}
