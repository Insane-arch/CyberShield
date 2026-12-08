package cybershield;

import java.util.function.Consumer;
import javax.swing.SwingUtilities;

final class CpuBackgroundExecution {
    record Completion(CpuExecutionResult result, Exception failure) {}

    private CpuBackgroundExecution() {}

    static Thread start(CpuWorkload workload, CpuExecutionResult.Mode mode, Consumer<Completion> completed) {
        var thread = new Thread(() -> {
            try {
                var result = new CpuExecutionService().run(workload, mode);
                SwingUtilities.invokeLater(() -> completed.accept(new Completion(result, null)));
            } catch (InterruptedException failure) {
                Thread.currentThread().interrupt();
                SwingUtilities.invokeLater(() -> completed.accept(new Completion(null, failure)));
            } catch (RuntimeException failure) {
                SwingUtilities.invokeLater(() -> completed.accept(new Completion(null, failure)));
            }
        }, "CyberShield-CPU-Simulation");
        thread.start();
        return thread;
    }
}
