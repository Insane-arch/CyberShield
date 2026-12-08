package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

final class CudaMemoryComparisonService {
    private final ProjectPaths paths;

    CudaMemoryComparisonService(ProjectPaths paths) {
        this.paths = paths;
    }

    List<CudaMemoryComparison> compare(CudaMemoryProfilePair profiles) throws IOException, InterruptedException {
        profiles.verifyCompatibility();
        var script = paths.getScriptsDirectory().resolve("compare-cuda-memory.ps1");
        CudaDependencies.require(new CudaExecutableDetector(paths).inspect("Memory comparison script", script, false),
                "Restore the script from the project checkout.");
        var temporary = Files.createTempDirectory("cybershield-memory-comparison-");
        var output = temporary.resolve("comparison.csv");
        try {
            new NativeProcessExecutor().executeChecked(List.of("powershell.exe", "-NoLogo", "-NoProfile",
                    "-NonInteractive", "-File", script.toString(), "-BaselineCsv", profiles.baseline().path().toString(),
                    "-OptimizedCsv", profiles.optimized().path().toString(), "-OutputCsv", output.toString()),
                    paths.getProjectRoot());
            return CudaMemoryComparisonCsv.read(output);
        } finally {
            Files.deleteIfExists(output);
            Files.deleteIfExists(temporary);
        }
    }
}
