package cybershield;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

/** Selections for a benchmark sweep across CUDA block sizes. */
record CudaBlockSweepConfig(List<Integer> computerCounts, List<Integer> blockSizes, int warmups, int trials) {
    CudaBlockSweepConfig {
        computerCounts = checkedSelections(computerCounts, "computer count");
        blockSizes = checkedSelections(blockSizes, "block size");
        CudaBenchmarkConfig.validateRunCounts(warmups, trials);
        computerCounts.forEach(CudaSimulationConfig::validateComputers);
        blockSizes.forEach(CudaSimulationConfig::validateBlockSize);
    }

    static List<Integer> parseSelections(String input) {
        try {
            return Arrays.stream(input.split(",", -1)).map(String::strip).map(Integer::parseInt).toList();
        } catch (NumberFormatException failure) {
            throw new IllegalArgumentException("Enter whole numbers separated by commas.", failure);
        }
    }

    List<CudaSimulationConfig> workloads() {
        var workloads = new ArrayList<CudaSimulationConfig>(computerCounts.size() * blockSizes.size());
        for (int computers : computerCounts) {
            int steps = CudaSimulationConfig.recommendedSteps(computers);
            for (int blockSize : blockSizes) {
                workloads.add(new CudaSimulationConfig(computers, steps, blockSize));
            }
        }
        return List.copyOf(workloads);
    }

    private static List<Integer> checkedSelections(List<Integer> values, String label) {
        var snapshot = List.copyOf(values);
        if (snapshot.isEmpty()) {
            throw new IllegalArgumentException("Select at least one " + label + ".");
        }
        if (new HashSet<>(snapshot).size() != snapshot.size()) {
            throw new IllegalArgumentException("Each " + label + " must be selected only once.");
        }
        return snapshot;
    }
}
