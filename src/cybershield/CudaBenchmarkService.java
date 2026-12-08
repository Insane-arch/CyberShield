package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.SwingWorker;

/** Executes the native benchmark script using a fresh background worker for each request. */
final class CudaBenchmarkService {
    private static final String SUCCESS = "ALL CUDA BENCHMARKS COMPLETED SUCCESSFULLY";
    private final ProjectPaths paths;
    private final NativeProcessExecutor executor = new NativeProcessExecutor();

    CudaBenchmarkService(ProjectPaths paths) {
        this.paths = paths;
    }

    NativeProcessResult run(CudaBenchmarkConfig config, Consumer<String> output)
            throws IOException, InterruptedException {
        if (!Files.isRegularFile(paths.getCudaBenchmarkScript())) {
            throw new IOException("Cannot find the CUDA benchmark script in the project directory.");
        }
        if (!new CudaExecutableDetector(paths).isSimulationExecutableAvailable()) {
            throw new IOException("Build the CUDA containment executable with scripts\\build-cuda.cmd.");
        }
        Duration timeout = Duration.ofMinutes(Math.max(5, config.totalExecutions()));
        var result = executor.executeChecked(CudaBenchmarkCommand.build(paths, config),
                paths.getProjectRoot(), timeout, output);
        if (result.getOutputLines().stream().map(String::strip).noneMatch(SUCCESS::equals)) {
            throw new IOException("The CUDA benchmark did not report successful verification.");
        }
        return result;
    }

    SwingWorker<NativeProcessResult, String> start(CudaBenchmarkConfig config, Consumer<String> output,
                                                    BiConsumer<NativeProcessResult, Throwable> completion) {
        var worker = new SwingWorker<NativeProcessResult, String>() {
            @Override protected NativeProcessResult doInBackground() throws Exception {
                return CudaBenchmarkService.this.run(config, chunk -> publish(chunk));
            }

            @Override protected void process(List<String> chunks) {
                chunks.forEach(output);
            }

            @Override protected void done() {
                NativeProcessResult result;
                try {
                    result = get();
                } catch (CancellationException failure) {
                    completion.accept(null, failure);
                    return;
                } catch (ExecutionException failure) {
                    completion.accept(null, failure.getCause());
                    return;
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    completion.accept(null, failure);
                    return;
                }
                completion.accept(result, null);
            }
        };
        worker.execute();
        return worker;
    }
}
