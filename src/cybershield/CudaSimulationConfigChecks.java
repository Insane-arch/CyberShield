package cybershield;

import java.util.List;

public final class CudaSimulationConfigChecks {
    private CudaSimulationConfigChecks() {}

    public static void main(String[] args) {
        checkDefaultsAndUpdates();
        checkInputBoundaries();
        checkGeometry();
        checkHardwareLimits();
        checkCommands();
        System.out.println("CUDA simulation configuration passed all five check groups.");
    }

    private static void checkDefaultsAndUpdates() {
        var defaults = CudaSimulationConfig.defaults();
        require(defaults.equals(new CudaSimulationConfig(100, 99, 128)), "default workload");
        var updated = defaults.withComputers(130).withSteps(0).withBlockSize(64);
        require(updated.equals(new CudaSimulationConfig(130, 0, 64)), "independent updates");
        require(defaults.equals(CudaSimulationConfig.forNetwork(100)), "defaults remain immutable");
        require(!updated.hasFullPropagationBudget(), "partial budget");
        require(updated.withAutomaticSteps().steps() == 129, "automatic steps");
        require(updated.withAutomaticSteps().hasFullPropagationBudget(), "full budget");
        require(updated.withSteps(130).hasFullPropagationBudget(), "surplus budget");
        require(updated.middleComputer() == 66, "upper middle on even chain");
        require(CudaSimulationConfig.forNetwork(129).middleComputer() == 65, "odd chain middle");
    }

    private static void checkInputBoundaries() {
        require(CudaSimulationConfig.forNetwork(3).steps() == 2, "minimum network");
        require(CudaSimulationConfig.forNetwork(10000).steps() == 9999, "maximum network");
        require(new CudaSimulationConfig(10000, 10000, 1024).steps() == 10000, "maximum steps");
        rejects("Computer count", () -> new CudaSimulationConfig(2, 1, 32));
        rejects("Computer count", () -> CudaSimulationConfig.forNetwork(10001));
        rejects("Simulation steps", () -> new CudaSimulationConfig(3, -1, 32));
        rejects("Simulation steps", () -> new CudaSimulationConfig(3, 10001, 32));
        for (int invalid : new int[]{0, 16, 48, 2048}) {
            rejects("Block size", () -> new CudaSimulationConfig(3, 0, invalid));
        }
    }

    private static void checkGeometry() {
        for (int blockSize : List.of(32, 64, 128, 256, 512, 1024)) {
            var exact = new CudaSimulationConfig(blockSize, 0, blockSize);
            require(exact.gpuBlocks() == 1 && exact.unusedThreads() == 0, "exact block");
            require(exact.threadUtilizationPercent() == 100.0, "full utilization");
            var spill = exact.withComputers(blockSize + 1);
            require(spill.gpuBlocks() == 2, "round up to next block");
            require(spill.activeThreads() == blockSize + 1, "active simulation threads");
            require(spill.configuredThreads() == 2 * blockSize, "configured threads");
            require(spill.unusedThreads() == blockSize - 1, "unused threads");
        }
        var largest = new CudaSimulationConfig(10000, 0, 32);
        require(largest.gpuBlocks() == 313 && largest.unusedThreads() == 16, "largest grid");
    }

    private static void checkHardwareLimits() {
        var config = new CudaSimulationConfig(129, 0, 128);
        require(config.isCompatibleWith(device(128, 128, 2, List.of(128))), "hardware boundaries");
        require(!config.isCompatibleWith(device(64, 128, 2, List.of(64))), "device thread limit");
        require(!config.isCompatibleWith(device(128, 64, 2, List.of(128))), "block dimension");
        require(!config.isCompatibleWith(device(128, 128, 1, List.of(128))), "grid dimension");
        rejects("Fixture GPU", () -> config.validateForDevice(device(128, 128, 2, List.of(64))));
    }

    private static void checkCommands() {
        var paths = ProjectPaths.discover();
        var builder = new CudaCommandBuilder(paths);
        var config = new CudaSimulationConfig(129, 7, 64);
        String executable = paths.getCudaContainmentExecutable().toString();
        var command = List.of(executable, "7", "129", "64");
        require(builder.build(config).equals(command), "native positional argument order");
        require(builder.build(config, device(64, 64, 3, List.of(64))).equals(command),
                "hardware-validated command");
        rejects("Fixture GPU", () -> builder.build(config, device(64, 64, 2, List.of(64))));
        require(builder.getDisplayCommand(config).equals("\"" + executable + "\" 7 129 64"),
                "quoted display path");
        require(builder.buildDeviceInfoCommand().equals(
                List.of(paths.getCudaDeviceInfoExecutable().toString())), "device info command");
        require(builder.getWorkingDirectory().equals(paths.getProjectRoot()), "working directory");
    }

    private static CudaDeviceInfo device(int threads, int blockX, int gridX, List<Integer> sizes) {
        return new CudaDeviceInfo(0, "Fixture GPU", "8.6", "sm_86",
                new CudaDeviceInfo.MemorySpecifications(1, 1024, 0, 0, 0, 0, 0, 0),
                new CudaDeviceInfo.ExecutionLimits(1, 32, threads, 1024, 1024, 1,
                        new CudaDeviceInfo.Dimensions(blockX, 1, 1),
                        new CudaDeviceInfo.Dimensions(gridX, 1, 1)),
                new CudaDeviceInfo.Capabilities(false, false, false, 0, false), sizes);
    }

    private static void rejects(String message, Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException failure) {
            require(failure.getMessage().contains(message), "validation message: " + message);
            return;
        }
        throw new AssertionError("Expected validation failure: " + message);
    }

    private static void require(boolean condition, String description) {
        if (!condition) {
            throw new AssertionError(description);
        }
    }
}
