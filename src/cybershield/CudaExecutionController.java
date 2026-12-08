package cybershield;

import javax.swing.SwingUtilities;
import java.io.IOException;
import java.util.Objects;
import java.util.function.BiConsumer;

/** Runs the native comparison off the Swing event dispatch thread. */
public final class CudaExecutionController {
    private final CudaSimulationService service;

    public CudaExecutionController(CudaSimulationService service) {
        this.service = Objects.requireNonNull(service);
    }

    public void start(CudaSimulationConfig configuration,
                      BiConsumer<CudaSimulationResult, Exception> completion) {
        Objects.requireNonNull(configuration);
        Objects.requireNonNull(completion);
        Thread worker = new Thread(() -> {
            try {
                var result = service.run(configuration);
                SwingUtilities.invokeLater(() -> completion.accept(result, null));
            } catch (IOException | InterruptedException | RuntimeException failure) {
                SwingUtilities.invokeLater(() -> completion.accept(null, failure));
            }
        }, "CyberShield-CUDA");
        worker.setDaemon(true);
        worker.start();
    }
}
