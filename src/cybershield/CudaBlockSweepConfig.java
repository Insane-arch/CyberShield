package cybershield;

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
