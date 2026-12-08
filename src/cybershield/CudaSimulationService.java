package cybershield;

import java.io.IOException;
import java.util.Objects;
import java.util.function.Consumer;

/** Runs one native CPU/CUDA comparison on a background thread supplied by the caller. */
public final class CudaSimulationService {
    private final CudaCommandBuilder commands;
    private final CudaExecutableDetector dependencies;
    private final NativeProcessExecutor executor = new NativeProcessExecutor();

    public CudaSimulationService(ProjectPaths paths) {
        commands = new CudaCommandBuilder(paths);
        dependencies = new CudaExecutableDetector(paths);
    }

    public CudaSimulationResult run(CudaSimulationConfig configuration)
            throws IOException, InterruptedException {
        return run(configuration, null);
    }

    CudaSimulationResult run(CudaSimulationConfig configuration, Consumer<String> outputObserver)
            throws IOException, InterruptedException {
        Objects.requireNonNull(configuration);
        CudaDependencies.require(dependencies.checkContainmentExecutable(),
                "Build it with scripts\\build-cuda.cmd.");
        var output = executor.executeChecked(commands.build(configuration), commands.getWorkingDirectory(),
                NativeProcessExecutor.DEFAULT_TIMEOUT, outputObserver);
        CudaSimulationResult result;
        try {
            result = CudaSimulationOutputParser.parse(output.getStandardOutput());
        } catch (IllegalArgumentException failure) {
            throw new IOException("Cannot read CUDA simulation results. " + failure.getMessage(), failure);
        }
        if (!result.configuration().equals(configuration)) {
            throw new IOException("CUDA reported a workload different from the requested configuration.");
        }
        return result;
    }
}
