
package cybershield;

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

    public CudaSimulationConfig {

        validateComputers(computers);
        validateSteps(steps);

        if (blockSize <= 0) {

            throw new IllegalArgumentException(
                    "Block size must be positive."
            );
        }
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

    public String getSummary() {

        return String.format(

                "=== CUDA SIMULATION CONFIGURATION ===%n" +
                "Computers: %d%n" +
                "Simulation steps: %d%n" +
                "Threads per block: %d%n" +
                "Recommended steps: %d%n" +
                "Initially compromised: Computer 1%n" +
                "Middle defence target: Computer %d%n" +
                "Full propagation budget: %s%n",

                computers,
                steps,
                blockSize,
                recommendedSteps(computers),
                middleComputer(),
                hasFullPropagationBudget() ? "YES" : "NO"
        );
    }
}
