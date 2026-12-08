package cybershield;

import java.nio.file.Files;
import java.nio.file.Path;

public final class CudaSimulationOutputChecks {
    private static final String VALID = """
            CyberShield - CPU and CUDA Comparison
            GPU: Fixture GPU
            Computers: 16
            Simulation steps: 7
            Threads per block: 64
            GPU blocks: 1
            Configured threads per launch: 64
            Active simulation threads: 16
            Unused threads per launch: 48
            GPU maximum threads per block: 1024
            Initially compromised: Computer 1
            Middle defence target: Computer 9

            Scenario       CPU GPU Match Expected
            No defence       8   8   YES    PASS
            Isolate Computer 1  1 1 YES PASS
            Isolate Computer 9  8 8 YES PASS
            Protect Computer 9  8 8 YES PASS

            === CPU/GPU PERFORMANCE MEASUREMENTS ===
            Scenario                CPU GPU Spread GPU Total Speedup
            No defence             1.00      0.50      2.00 0.5000x
            Isolate Computer 1     1.00      0.50      2.00 0.5000x
            Isolate Computer 9     1.00      0.50      2.00 0.5000x
            Protect Computer 9     1.00      0.50      2.00 0.5000x
            -------------------------------
            Combined total         4.00      2.00      8.00 0.5000x

            === TIMING METHODOLOGY ===
            All 4 CPU/GPU state comparisons passed.
            """;

    private CudaSimulationOutputChecks() {}

    public static void main(String[] args) throws Exception {
        var result = CudaSimulationOutputParser.parse(VALID.replace("\n", "\r\n"));
        require(result.configuration().equals(new CudaSimulationConfig(16, 7, 64)), "workload");
        require(result.geometry().unusedThreads() == 48, "geometry");
        require(result.scenarios().size() == 4 && result.scenarios().get(1).cpuCompromised() == 1,
                "scenario counts");
        require(result.scenarioTimings().get(0).gpuPropagationMilliseconds() == 0.5, "spread");
        require(result.combinedTiming().speedup().orElseThrow() == 0.5, "speedup");

        String zero = VALID.replace("Simulation steps: 7", "Simulation steps: 0")
                .replace("8   8", "1   1").replace("8 8 YES", "1 1 YES")
                .replace("0.50      2.00 0.5000x", "0.00      0.00 N/A")
                .replace("2.00      8.00 0.5000x", "0.00      0.00 N/A");
        var zeroResult = CudaSimulationOutputParser.parse(zero);
        require(zeroResult.combinedTiming().speedup().isEmpty(), "unavailable speedup");
        require(zeroResult.combinedTiming().gpuPropagationMilliseconds() == 0, "no propagation");

        rejects("missing footer", VALID.replace("All 4 CPU/GPU state comparisons passed.", ""));
        rejects("duplicate workload", VALID.replace("Computers: 16", "Computers: 16\nComputers: 16"));
        rejects("contradictory geometry", VALID.replace("GPU blocks: 1", "GPU blocks: 2"));
        rejects("wrong middle", VALID.replace("Middle defence target: Computer 9",
                "Middle defence target: Computer 8"));
        rejects("failed scenario", VALID.replace("YES PASS", "NO FAIL"));
        rejects("wrong count", VALID.replace("8 8 YES", "7 7 YES"));
        rejects("duplicate scenario", VALID.replace("Protect Computer 9  8", "Isolate Computer 9  8"));
        rejects("duplicate timing", VALID.replace("Protect Computer 9     1", "Isolate Computer 9     1"));
        rejects("timing sum", VALID.replace("4.00      2.00      8.00", "5.00      2.00     10.00"));
        rejects("contradictory speedup", VALID.replace("0.5000x", "2.0000x"));
        rejects("invalid time", VALID.replace("0.50      2.00", "-0.50      2.00"));
        for (String sample : args) {
            CudaSimulationOutputParser.parse(Files.readString(Path.of(sample)));
        }
        System.out.println("CUDA output parsing passed 18 fixture assertions and "
                + args.length + " native sample validations.");
    }

    private static void rejects(String label, String output) {
        try {
            CudaSimulationOutputParser.parse(output);
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Accepted malformed output: " + label);
    }

    private static void require(boolean valid, String label) {
        if (!valid) {
            throw new AssertionError(label);
        }
    }
}
