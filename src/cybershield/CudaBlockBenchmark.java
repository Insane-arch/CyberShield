package cybershield;

import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

public final class CudaBlockBenchmark {
    private CudaBlockBenchmark() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 5) {
            throw new IllegalArgumentException("Usage: CudaBlockBenchmark <computer-counts> <block-sizes|all>"
                    + " <warm-ups> <trials> <new-output-directory>. Use commas to separate sizes.");
        }
        Path output = Path.of(args[4]).toAbsolutePath().normalize();
        if (Files.exists(output)) {
            throw new FileAlreadyExistsException(output.toString());
        }
        if (output.getParent() == null || !Files.isDirectory(output.getParent())) {
            throw new IllegalArgumentException("Use an output directory with an existing parent.");
        }

        var paths = ProjectPaths.discover();
        var device = CudaBlockHardware.activeDevice(paths);
        var blockSizes = args[1].equalsIgnoreCase("all") ? CudaBlockHardware.supportedBlockSizes(device)
                : parseSizes(args[1]);
        var input = new CudaBlockSweepConfig(parseSizes(args[0]), blockSizes,
                Integer.parseInt(args[2]), Integer.parseInt(args[3]));
        var plan = CudaBlockSweepPlan.create(input, device);
        System.out.println("CUDA device: " + device.name());
        System.out.printf("%d cases, %d native runs, %d measured trials%n",
                plan.workloads().size(), plan.totalExecutions(), plan.measuredExecutions());

        var result = new CudaBlockSweepService(paths).run(plan);
        CudaBlockSweepCsv.writeBundle(output, result);
        for (var comparison : result.timingComparisons()) {
            System.out.printf("%d computers, %d steps: lowest GPU total %s, lowest propagation %s%n",
                    comparison.chain().computers(), comparison.chain().steps(),
                    comparison.fastestGpuTotalBlocks(), comparison.fastestGpuPropagationBlocks());
        }
        System.out.println("Measured trials and summaries: " + output);
    }

    private static List<Integer> parseSizes(String input) {
        return Arrays.stream(input.split(",", -1)).map(String::strip).map(Integer::parseInt).toList();
    }
}
