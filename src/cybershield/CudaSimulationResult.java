package cybershield;

import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;

/** Structured data from a single native CPU/CUDA comparison. */
public record CudaSimulationResult(
        CudaSimulationConfig configuration,
        LaunchGeometry geometry,
        List<ScenarioResult> scenarios,
        List<Timing> scenarioTimings,
        Timing combinedTiming
) {
    public CudaSimulationResult {
        Objects.requireNonNull(configuration);
        Objects.requireNonNull(geometry);
        scenarios = List.copyOf(scenarios);
        scenarioTimings = List.copyOf(scenarioTimings);
        Objects.requireNonNull(combinedTiming);
    }

    public enum Scenario {
        NO_DEFENCE,
        ISOLATE_SOURCE,
        ISOLATE_MIDDLE,
        PROTECT_MIDDLE;

        public String label(int middle) {
            return switch (this) {
                case NO_DEFENCE -> "No defence";
                case ISOLATE_SOURCE -> "Isolate Computer 1";
                case ISOLATE_MIDDLE -> "Isolate Computer " + middle;
                case PROTECT_MIDDLE -> "Protect Computer " + middle;
            };
        }
    }

    public record ScenarioResult(
            Scenario scenario, int cpuCompromised, int gpuCompromised,
            boolean statesMatch, boolean expectedStatesMatch
    ) {
        public ScenarioResult {
            Objects.requireNonNull(scenario);
        }
    }

    public record LaunchGeometry(
            String deviceName, int blockCount, int threadsPerBlock, int configuredThreads,
            int activeThreads, int unusedThreads, int maximumThreadsPerBlock
    ) {
        public LaunchGeometry {
            Objects.requireNonNull(deviceName);
        }
    }

    public record Timing(
            double cpuMilliseconds, double gpuPropagationMilliseconds,
            double gpuTotalMilliseconds, OptionalDouble speedup
    ) {
        public Timing {
            Objects.requireNonNull(speedup);
        }
    }
}
