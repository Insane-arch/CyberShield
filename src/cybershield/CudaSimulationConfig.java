
package cybershield;

import java.util.List;
import java.util.Objects;

/**
 * CyberShield - CUDA Simulation Configuration
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 */
public record CudaSimulationConfig(

        int computers,
        int steps,
        int blockSize

) {

    public static final int MIN_COMPUTERS = 3;
    public static final int MAX_COMPUTERS = 10000;

    public static final int MIN_STEPS = 0;
    public static final int MAX_STEPS = 10000;

    public static final int DEFAULT_COMPUTERS = 100;
    public static final int DEFAULT_STEPS = 99;
    public static final int DEFAULT_BLOCK_SIZE = 128;

    public static final List<Integer> SUPPORTED_BLOCK_SIZES =
            List.of(32, 64, 128, 256, 512, 1024);

    public CudaSimulationConfig {

        validateComputers(computers);
        validateSteps(steps);
        validateBlockSize(blockSize);
    }

    public static void validateComputers(int computers) {

        if (computers < MIN_COMPUTERS ||
                computers > MAX_COMPUTERS) {

            throw new IllegalArgumentException(
                    "Computer count must be between "
                            + MIN_COMPUTERS + " and "
                            + MAX_COMPUTERS + "."
            );
        }
    }

    public static void validateSteps(int steps) {

        if (steps < MIN_STEPS ||
                steps > MAX_STEPS) {

            throw new IllegalArgumentException(
                    "Simulation steps must be between "
                            + MIN_STEPS + " and "
                            + MAX_STEPS + "."
            );
        }
    }

    public static void validateBlockSize(int blockSize) {

        if (!SUPPORTED_BLOCK_SIZES.contains(blockSize)) {

            throw new IllegalArgumentException(
                    "Block size must be one of "
                            + SUPPORTED_BLOCK_SIZES + "."
            );
        }
    }

    public static int recommendedSteps(int computers) {

        validateComputers(computers);

        return computers - 1;
    }

    public static CudaSimulationConfig defaults() {

        return new CudaSimulationConfig(
                DEFAULT_COMPUTERS,
                DEFAULT_STEPS,
                DEFAULT_BLOCK_SIZE
        );
    }

    public static CudaSimulationConfig forNetwork(
            int computers
    ) {

        return new CudaSimulationConfig(
                computers,
                recommendedSteps(computers),
                DEFAULT_BLOCK_SIZE
        );
    }

    public CudaSimulationConfig withComputers(int value) {

        return new CudaSimulationConfig(
                value,
                steps,
                blockSize
        );
    }

    public CudaSimulationConfig withSteps(int value) {

        return new CudaSimulationConfig(
                computers,
                value,
                blockSize
        );
    }

    public CudaSimulationConfig withBlockSize(int value) {

        return new CudaSimulationConfig(
                computers,
                steps,
                value
        );
    }

    public CudaSimulationConfig withAutomaticSteps() {

        return withSteps(
                recommendedSteps(computers)
        );
    }

    public boolean hasFullPropagationBudget() {

        return steps >= recommendedSteps(computers);
    }

    public int middleComputer() {

        return computers / 2 + 1;
    }

    /**
     * Number of CUDA blocks required to cover
     * the complete simulated network.
     */
    public int gpuBlocks() {

        return (computers + blockSize - 1) / blockSize;
    }

    public int configuredThreads() {

        return gpuBlocks() * blockSize;
    }

    public int activeThreads() {

        return computers;
    }

    public int unusedThreads() {

        return configuredThreads() - activeThreads();
    }

    /**
     * Percentage of configured thread positions
     * assigned to actual simulated computers.
     *
     * This is not GPU occupancy.
     */
    public double threadUtilizationPercent() {

        return 100.0 * activeThreads()
                / configuredThreads();
    }

    /**
     * Checks reported hardware launch limits.
     */
    public boolean isCompatibleWith(CudaDeviceInfo device) {

        Objects.requireNonNull(device);

        var limits = device.executionLimits();

        return device.supportsBlockSize(blockSize) &&

                blockSize <=
                        limits.maximumThreadsPerBlock() &&

                blockSize <=
                        limits.maximumBlockDimensions().x() &&

                gpuBlocks() <=
                        limits.maximumGridDimensions().x();
    }

    public void validateForDevice(CudaDeviceInfo device) {

        if (!isCompatibleWith(device)) {

            throw new IllegalArgumentException(
                    "CUDA launch configuration is not supported by "
                            + device.name() + "."
            );
        }
    }

    public String getSummary() {

        return String.format(
                java.util.Locale.ROOT,

                "=== CUDA SIMULATION CONFIGURATION ===%n" +
                "Computers: %d%n" +
                "Simulation steps: %d%n" +
                "Threads per block: %d%n" +
                "Recommended steps: %d%n" +
                "Initially compromised: Computer 1%n" +
                "Middle defence target: Computer %d%n" +
                "Full propagation budget: %s%n" +
                "%n=== GPU LAUNCH GEOMETRY ===%n" +
                "GPU blocks: %d%n" +
                "Configured threads: %d%n" +
                "Active threads: %d%n" +
                "Unused threads: %d%n" +
                "Thread utilization: %.2f%%%n",

                computers,
                steps,
                blockSize,
                recommendedSteps(computers),
                middleComputer(),
                hasFullPropagationBudget() ? "YES" : "NO",
                gpuBlocks(),
                configuredThreads(),
                activeThreads(),
                unusedThreads(),
                threadUtilizationPercent()
        );
    }
}
