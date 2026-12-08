package cybershield;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;

record CudaPerformanceData(List<Sample> samples) {
    CudaPerformanceData {
        samples = List.copyOf(samples);
    }

    record Sample(String label, double cpuMilliseconds, double gpuSpreadMilliseconds,
                  double gpuTotalMilliseconds, OptionalDouble speedup) {
        String fasterDevice() {
            if (speedup.isEmpty()) {
                return "Unavailable";
            }
            int ordering = Double.compare(cpuMilliseconds, gpuTotalMilliseconds);
            return ordering < 0 ? "CPU" : ordering > 0 ? "GPU" : "Equal";
        }
    }

    static CudaPerformanceData from(CudaSimulationResult result) {
        List<Sample> samples = new ArrayList<>();
        int middle = result.configuration().middleComputer();
        for (int index = 0; index < result.scenarios().size(); index++) {
            var scenario = result.scenarios().get(index).scenario();
            samples.add(sample(scenario.label(middle), result.scenarioTimings().get(index)));
        }
        samples.add(sample("Combined total", result.combinedTiming()));
        return new CudaPerformanceData(samples);
    }

    private static Sample sample(String label, CudaSimulationResult.Timing timing) {
        return new Sample(label, timing.cpuMilliseconds(), timing.gpuPropagationMilliseconds(),
                timing.gpuTotalMilliseconds(), timing.speedup());
    }
}
