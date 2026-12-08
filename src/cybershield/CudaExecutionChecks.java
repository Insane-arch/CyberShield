package cybershield;

import javax.swing.SwingUtilities;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class CudaExecutionChecks {
    private static final CudaSimulationConfig SMALL = new CudaSimulationConfig(3, 0, 32);

    private CudaExecutionChecks() {}

    public static void main(String[] args) throws Exception {
        checkMissingExecutable();
        if (args.length == 1 && args[0].equals("--native")) {
            checkCancellationAndRestart();
            System.out.println("CUDA execution passed missing executable, cancellation, and restart checks.");
        } else {
            System.out.println("CUDA execution passed the missing executable check.");
        }
    }

    private static void checkMissingExecutable() throws Exception {
        Path root = Files.createTempDirectory("cybershield-no-cuda-");
        try {
            for (String marker : new String[]{"src/cybershield/CyberShieldGUI.java",
                    "cuda/CudaContainment.cu", "scripts/build-cuda.cmd"}) {
                Path file = root.resolve(marker);
                Files.createDirectories(file.getParent());
                Files.createFile(file);
            }
            var controller = new CudaExecutionController(new CudaSimulationService(ProjectPaths.discover(root)));
            var failed = new CompletableFuture<Boolean>();
            SwingUtilities.invokeAndWait(() -> controller.start(SMALL, (result, failure) ->
                    failed.complete(SwingUtilities.isEventDispatchThread() && result == null
                            && controller.state() == CudaExecutionController.State.FAILED
                            && failure instanceof IOException
                            && failure.getMessage().contains("build-cuda.cmd"))));
            require(failed.get(15, TimeUnit.SECONDS), "missing executable delivered on the event thread");
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }

    private static void checkCancellationAndRestart() throws Exception {
        var controller = new CudaExecutionController(new CudaSimulationService(ProjectPaths.discover()));
        var cancelled = new CompletableFuture<Boolean>();
        SwingUtilities.invokeAndWait(() -> {
            controller.start(new CudaSimulationConfig(10000, 10000, 128), (result, failure) ->
                    cancelled.complete(result == null && failure instanceof CancellationException
                            && controller.state() == CudaExecutionController.State.CANCELLED));
            require(controller.state() == CudaExecutionController.State.RUNNING, "running state");
            require(controller.cancel() && !controller.cancel(), "only the initial cancel succeeds");
            require(controller.state() == CudaExecutionController.State.CANCELLING, "cancelling state");
            try {
                controller.start(SMALL, (result, failure) -> {});
            } catch (IllegalStateException expected) {
                return;
            }
            throw new AssertionError("A second run started during cancellation.");
        });
        require(cancelled.get(15, TimeUnit.SECONDS), "completion after cancellation");

        var completed = new CompletableFuture<Boolean>();
        var output = new StringBuilder();
        SwingUtilities.invokeAndWait(() -> controller.start(SMALL, output::append, (result, failure) ->
                completed.complete(failure == null && result != null && result.configuration().equals(SMALL)
                        && controller.state() == CudaExecutionController.State.SUCCEEDED
                        && output.toString().contains("All 4 CPU/GPU state comparisons passed."))));
        require(completed.get(15, TimeUnit.SECONDS), "restart succeeds and delivers native output");
    }

    private static void require(boolean valid, String label) {
        if (!valid) {
            throw new AssertionError(label);
        }
    }
}
