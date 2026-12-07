
package cybershield;

/**
 * CyberShield - CUDA Simulation Configuration
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 *
 * Immutable configuration for native CUDA simulations.
 */
public record CudaSimulationConfig(

        int computers,
        int steps,
        int blockSize

) {

    public static final int DEFAULT_COMPUTERS = 100;

    public static final int DEFAULT_STEPS = 99;

    public static final int DEFAULT_BLOCK_SIZE = 128;

    public CudaSimulationConfig {

        if (computers <= 0) {

            throw new IllegalArgumentException(
                    "Computer count must be positive."
            );
        }

        if (steps < 0) {

            throw new IllegalArgumentException(
                    "Simulation steps must not be negative."
            );
        }

        if (blockSize <= 0) {

            throw new IllegalArgumentException(
                    "Block size must be positive."
            );
        }
    }

    public static CudaSimulationConfig defaults() {

        return new CudaSimulationConfig(

                DEFAULT_COMPUTERS,

                DEFAULT_STEPS,

                DEFAULT_BLOCK_SIZE
        );
    }

    public CudaSimulationConfig withComputers(
            int value
    ) {

        return new CudaSimulationConfig(
                value,
                steps,
                blockSize
        );
    }

    public CudaSimulationConfig withSteps(
            int value
    ) {

        return new CudaSimulationConfig(
                computers,
                value,
                blockSize
        );
    }

    public CudaSimulationConfig withBlockSize(
            int value
    ) {

        return new CudaSimulationConfig(
                computers,
                steps,
                value
        );
    }

    public String getSummary() {

        return String.format(

                "=== CUDA SIMULATION CONFIGURATION ===%n" +
                "Computers: %d%n" +
                "Simulation steps: %d%n" +
                "Threads per block: %d%n",

                computers,

                steps,

                blockSize
        );
    }
}
