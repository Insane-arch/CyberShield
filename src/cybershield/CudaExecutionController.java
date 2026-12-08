package cybershield;

import javax.swing.SwingUtilities;
import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** One native simulation at a time, with lifecycle state owned by the Swing event thread. */
public final class CudaExecutionController {
    public enum State { IDLE, RUNNING, CANCELLING, SUCCEEDED, FAILED, CANCELLED }

    private final CudaSimulationService service;
    private State state = State.IDLE;
    private Thread worker;

    public CudaExecutionController(CudaSimulationService service) {
        this.service = Objects.requireNonNull(service);
    }

    public State state() {
        requireEventThread();
        return state;
    }

    public void start(CudaSimulationConfig configuration,
                      BiConsumer<CudaSimulationResult, Exception> completion) {
        start(configuration, chunk -> {}, completion);
    }

    public void start(CudaSimulationConfig configuration, Consumer<String> output,
                      BiConsumer<CudaSimulationResult, Exception> completion) {
        requireEventThread();
        Objects.requireNonNull(configuration);
        Objects.requireNonNull(output);
        Objects.requireNonNull(completion);
        if (worker != null) {
            throw new IllegalStateException("A CUDA simulation is already running.");
        }
        state = State.RUNNING;

        worker = new Thread(() -> {
            Thread run = Thread.currentThread();
            try {
                var result = service.run(configuration, chunk -> SwingUtilities.invokeLater(() -> {
                    if (worker == run && state == State.RUNNING) {
                        output.accept(chunk);
                    }
                }));
                finish(result, null, completion);
            } catch (IOException | InterruptedException | RuntimeException failure) {
                finish(null, failure, completion);
            }
        }, "CyberShield-CUDA");
        worker.start();
    }

    public boolean cancel() {
        requireEventThread();
        if (state != State.RUNNING) {
            return false;
        }
        state = State.CANCELLING;
        worker.interrupt();
        return true;
    }

    private void finish(CudaSimulationResult result, Exception failure,
                        BiConsumer<CudaSimulationResult, Exception> completion) {
        SwingUtilities.invokeLater(() -> {
            worker = null;
            if (state == State.CANCELLING) {
                state = State.CANCELLED;
                completion.accept(null, new CancellationException("CUDA simulation cancelled."));
            } else {
                state = failure == null ? State.SUCCEEDED : State.FAILED;
                completion.accept(result, failure);
            }
        });
    }

    private static void requireEventThread() {
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("CUDA controller must be accessed on the Swing event thread.");
        }
    }
}
