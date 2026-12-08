package cybershield;

import java.util.function.IntSupplier;

/** Common stepping and resource ownership for Java containment engines. */
final class CpuStepExecution implements AutoCloseable {
    @FunctionalInterface
    private interface Step {
        int run() throws InterruptedException;
    }

    private final Step step;
    private final IntSupplier count;
    private final Runnable release;

    private CpuStepExecution(Step step, IntSupplier count, Runnable release) {
        this.step = step;
        this.count = count;
        this.release = release;
    }

    static CpuStepExecution sequential(Network network) {
        var simulator = new TargetSequentialSimulator(network);
        return new CpuStepExecution(simulator::runStep, simulator::getCompromisedCount, () -> {});
    }

    static CpuStepExecution perStep(Network network, int workers) {
        var simulator = new DataParallelSimulator(network, workers);
        return new CpuStepExecution(simulator::runStep, simulator::getCompromisedCount, () -> {});
    }

    static CpuStepExecution pooled(Network network, int workers) {
        var simulator = new PooledDataParallelSimulator(network, workers);
        return new CpuStepExecution(simulator::runStep, simulator::getCompromisedCount, simulator::close);
    }

    int runStep() throws InterruptedException {
        return step.run();
    }

    int getCompromisedCount() {
        return count.getAsInt();
    }

    @Override public void close() {
        release.run();
    }
}
