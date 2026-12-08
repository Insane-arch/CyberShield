package cybershield;

import javax.swing.SwingUtilities;
import java.io.IOException;
import java.util.Objects;
import java.util.function.BiConsumer;

/** One native simulation at a time, with lifecycle state owned by the Swing event thread. */
public final class CudaExecutionController {
    public enum State { IDLE, RUNNING, SUCCEEDED, FAILED }

    private final CudaSimulationService service;
    private State state = State.IDLE;

    public CudaExecutionController(CudaSimulationService service) {
        this.service = Objects.requireNonNull(service);
    }

    public State state() {
        requireEventThread();
        return state;
    }

    public void start(CudaSimulationConfig configuration,
                      BiConsumer<CudaSimulationResult, Exception> completion) {
        requireEventThread();
        Objects.requireNonNull(configuration);
        Objects.requireNonNull(completion);
        if (state == State.RUNNING) {
            throw new IllegalStateException("A CUDA simulation is already running.");
        }
        state = State.RUNNING;

        Thread worker = new Thread(() -> {
            try {
                var result = service.run(configuration);
                finish(result, null, completion);
            } catch (IOException | InterruptedException | RuntimeException failure) {
                finish(null, failure, completion);
            }
        }, "CyberShield-CUDA");
        worker.setDaemon(true);
        worker.start();
    }

    private void finish(CudaSimulationResult result, Exception failure,
                        BiConsumer<CudaSimulationResult, Exception> completion) {
        SwingUtilities.invokeLater(() -> {
            state = failure == null ? State.SUCCEEDED : State.FAILED;
            completion.accept(result, failure);
        });
    }

    private static void requireEventThread() {
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("CUDA controller must be accessed on the Swing event thread.");
        }
    }
}
