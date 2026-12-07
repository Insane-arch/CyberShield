
package cybershield;

import java.util.List;
import java.util.Objects;

/**
 * CyberShield - Structured CUDA Device Information
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 *
 * Immutable model representing CUDA device
 * specifications, memory, parallel execution
 * limits and supported hardware capabilities.
 */
public record CudaDeviceInfo(

        int deviceIndex,
        String name,
        String computeCapability,
        String compilationArchitecture,
        MemorySpecifications memory,
        ExecutionLimits executionLimits,
        Capabilities capabilities,
        List<Integer> supportedBlockSizes

) {

    public CudaDeviceInfo {

        if (deviceIndex < 0) {

            throw new IllegalArgumentException(
                    "Device index must not be negative."
            );
        }

        name = requireText(name, "GPU name");

        computeCapability = requireText(
                computeCapability,
                "Compute capability"
        );

        compilationArchitecture = requireText(
                compilationArchitecture,
                "Compilation architecture"
        );

        Objects.requireNonNull(memory);

        Objects.requireNonNull(executionLimits);

        Objects.requireNonNull(capabilities);

        supportedBlockSizes =
                List.copyOf(supportedBlockSizes);

        int previous = 0;

        for (int blockSize : supportedBlockSizes) {

            if (blockSize < 32 ||
                    blockSize > 1024 ||
                    Integer.bitCount(blockSize) != 1) {

                throw new IllegalArgumentException(
                        "Invalid supported block size: "
                                + blockSize
                );
            }

            if (blockSize >
                    executionLimits.maximumThreadsPerBlock()) {

                throw new IllegalArgumentException(
                        "Block size exceeds device limit."
                );
            }

            if (blockSize <= previous) {

                throw new IllegalArgumentException(
                        "Block sizes must be unique and ascending."
                );
            }

            previous = blockSize;
        }
    }

    /**
     * GPU memory specifications.
     *
     * Values retain the units reported by the
     * native CUDA device information utility.
     */
    public record MemorySpecifications(

            double totalGlobalMemoryGiB,
            double availableMemoryMiB,
            double usedMemoryMiB,
            double memoryUsagePercent,
            double sharedMemoryPerBlockKiB,
            double constantMemoryKiB,
            int memoryBusWidthBits,
            double l2CacheMiB

    ) {

        public MemorySpecifications {

            requirePositive(
                    totalGlobalMemoryGiB,
                    "Total global memory"
            );

            requireNonNegative(
                    availableMemoryMiB,
                    "Available memory"
            );

            requireNonNegative(
                    usedMemoryMiB,
                    "Used memory"
            );

            requireNonNegative(
                    memoryUsagePercent,
                    "Memory usage percentage"
            );

            if (memoryUsagePercent > 100) {

                throw new IllegalArgumentException(
                        "Memory usage cannot exceed 100 percent."
                );
            }

            requireNonNegative(
                    sharedMemoryPerBlockKiB,
                    "Shared memory"
            );

            requireNonNegative(
                    constantMemoryKiB,
                    "Constant memory"
            );

            requireNonNegative(
                    memoryBusWidthBits,
                    "Memory bus width"
            );

            requireNonNegative(
                    l2CacheMiB,
                    "L2 cache"
            );
        }

        public double totalGlobalMemoryMiB() {

            return totalGlobalMemoryGiB * 1024.0;
        }

        public double freeMemoryPercent() {

            return 100.0 - memoryUsagePercent;
        }
    }

    /**
     * Represents three-dimensional CUDA
     * block or grid configuration limits.
     */
    public record Dimensions(

            int x,
            int y,
            int z

    ) {

        public Dimensions {

            requirePositive(x, "X dimension");

            requirePositive(y, "Y dimension");

            requirePositive(z, "Z dimension");
        }

        @Override
        public String toString() {

            return x + " x " + y + " x " + z;
        }
    }

    /**
     * Hardware-reported CUDA execution limits.
     */
    public record ExecutionLimits(

            int streamingMultiprocessors,
            int warpSize,
            int maximumThreadsPerBlock,
            int maximumThreadsPerSm,
            long theoreticalResidentThreadLimit,
            int registersPerBlock,
            Dimensions maximumBlockDimensions,
            Dimensions maximumGridDimensions

    ) {

        public ExecutionLimits {

            requirePositive(
                    streamingMultiprocessors,
                    "Streaming multiprocessors"
            );

            requirePositive(
                    warpSize,
                    "Warp size"
            );

            requirePositive(
                    maximumThreadsPerBlock,
                    "Maximum threads per block"
            );

            requirePositive(
                    maximumThreadsPerSm,
                    "Maximum threads per SM"
            );

            requirePositive(
                    theoreticalResidentThreadLimit,
                    "Theoretical resident thread limit"
            );

            requirePositive(
                    registersPerBlock,
                    "Registers per block"
            );

            Objects.requireNonNull(
                    maximumBlockDimensions
            );

            Objects.requireNonNull(
                    maximumGridDimensions
            );

            if (maximumThreadsPerBlock >
                    maximumThreadsPerSm) {

                throw new IllegalArgumentException(
                        "Threads per block exceed SM thread limit."
                );
            }

            long expected =
                    (long) streamingMultiprocessors *
                    maximumThreadsPerSm;

            if (theoreticalResidentThreadLimit != expected) {

                throw new IllegalArgumentException(
                        "Inconsistent theoretical resident thread limit."
                );
            }
        }

        public int maximumWarpsPerSm() {

            return maximumThreadsPerSm / warpSize;
        }
    }

    /**
     * Supported CUDA hardware capabilities.
     */
    public record Capabilities(

            boolean concurrentKernels,
            boolean unifiedAddressing,
            boolean managedMemory,
            int asynchronousCopyEngines,
            boolean integratedGpu

    ) {

        public Capabilities {

            requireNonNegative(
                    asynchronousCopyEngines,
                    "Asynchronous copy engines"
            );
        }
    }

    /**
     * Represents the complete device inventory
     * returned by the CUDA information utility.
     */
    public record Inventory(

            String runtimeVersion,
            String driverApiVersion,
            List<CudaDeviceInfo> devices

    ) {

        public Inventory {

            runtimeVersion = requireText(
                    runtimeVersion,
                    "CUDA runtime version"
            );

            driverApiVersion = requireText(
                    driverApiVersion,
                    "CUDA driver API version"
            );

            devices = List.copyOf(devices);

            for (int index = 0;
                    index < devices.size();
                    index++) {

                if (devices.get(index).deviceIndex()
                        != index) {

                    throw new IllegalArgumentException(
                            "Device indices must be sequential."
                    );
                }
            }
        }

        public int deviceCount() {

            return devices.size();
        }

        public boolean hasDevices() {

            return !devices.isEmpty();
        }

        public CudaDeviceInfo getDevice(int index) {

            return devices.get(index);
        }
    }

    public boolean supportsBlockSize(int blockSize) {

        return supportedBlockSizes.contains(blockSize);
    }

    public String getDisplayName() {

        return "GPU " + deviceIndex + " - " + name;
    }

    public String getSummary() {

        return String.format(
                java.util.Locale.ROOT,

                "Device: %s%n" +
                "Compute capability: %s%n" +
                "Compilation architecture: %s%n" +
                "Global memory: %.2f GiB%n" +
                "Available memory: %.2f MiB%n" +
                "Used memory: %.2f MiB%n" +
                "Memory usage: %.2f%%%n" +
                "Streaming multiprocessors: %d%n" +
                "Warp size: %d%n" +
                "Maximum threads per block: %d%n" +
                "Maximum threads per SM: %d%n" +
                "Theoretical resident thread limit: %d%n" +
                "Supported block sizes: %s%n",

                getDisplayName(),

                computeCapability,

                compilationArchitecture,

                memory.totalGlobalMemoryGiB(),

                memory.availableMemoryMiB(),

                memory.usedMemoryMiB(),

                memory.memoryUsagePercent(),

                executionLimits.streamingMultiprocessors(),

                executionLimits.warpSize(),

                executionLimits.maximumThreadsPerBlock(),

                executionLimits.maximumThreadsPerSm(),

                executionLimits.theoreticalResidentThreadLimit(),

                supportedBlockSizes
        );
    }

    private static String requireText(
            String value,
            String field
    ) {

        Objects.requireNonNull(value, field);

        if (value.isBlank()) {

            throw new IllegalArgumentException(
                    field + " must not be blank."
            );
        }

        return value.strip();
    }

    private static void requirePositive(
            double value,
            String field
    ) {

        if (!Double.isFinite(value) || value <= 0) {

            throw new IllegalArgumentException(
                    field + " must be finite and positive."
            );
        }
    }

    private static void requireNonNegative(
            double value,
            String field
    ) {

        if (!Double.isFinite(value) || value < 0) {

            throw new IllegalArgumentException(
                    field + " must be finite and nonnegative."
            );
        }
    }
}
