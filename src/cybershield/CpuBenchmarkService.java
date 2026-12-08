package cybershield;

import java.util.ArrayList;
import java.util.List;

final class CpuBenchmarkService {
    @FunctionalInterface
    interface Measurement {
        long measure() throws InterruptedException;
    }

    static List<Long> repeat(CpuBenchmarkConfig config, Measurement measurement) throws InterruptedException {
        var measured = new ArrayList<Long>(config.trials());
        for (int index = -config.warmups(); index < config.trials(); index++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("CPU benchmark interrupted.");
            }
            long elapsed = measurement.measure();
            if (elapsed < 0) {
                throw new IllegalStateException("CPU measurement must be nonnegative.");
            }
            if (index >= 0) {
                measured.add(elapsed);
            }
        }
        return List.copyOf(measured);
    }
}
