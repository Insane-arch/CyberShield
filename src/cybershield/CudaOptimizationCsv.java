package cybershield;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

final class CudaOptimizationCsv {
    private static final List<String> HEADERS = List.of("Configuration", "Computers", "Steps", "BlockSize",
            "Warmups", "Trials", "BaselineCpuMedianMs", "OptimizedCpuMedianMs", "BaselineGpuSpreadMedianMs",
            "OptimizedGpuSpreadMedianMs", "GpuSpreadReductionPercent", "BaselineGpuTotalMedianMs",
            "OptimizedGpuTotalMedianMs", "GpuTotalTimeSavedMs", "GpuTotalReductionPercent", "GpuAccelerationFactor",
            "BaselineGpuTotalStdDevMs", "OptimizedGpuTotalStdDevMs", "BaselineMedianBasedSpeedup",
            "OptimizedMedianBasedSpeedup", "BaselineWinner", "OptimizedWinner", "PerformanceStatus", "Correctness");

    private CudaOptimizationCsv() {}

    static List<CudaOptimizationComparison> read(Path path) throws IOException {
        var csv = CsvReader.read(path);
        if (csv.isEmpty() || !csv.get(0).equals(HEADERS)) {
            throw new IOException("The file does not have the CyberShield comparison CSV header.");
        }
        var results = new ArrayList<CudaOptimizationComparison>();
        var seen = new HashSet<Integer>();
        for (int index = 1; index < csv.size(); index++) {
            try {
                var row = parseRow(csv.get(index));
                if (!seen.add(row.configurationId())) {
                    throw new IllegalArgumentException("Duplicate benchmark configuration.");
                }
                results.add(row);
            } catch (IllegalArgumentException failure) {
                throw new IOException("Invalid optimization CSV record " + (index + 1)
                        + ". " + failure.getMessage(), failure);
            }
        }
        return List.copyOf(results);
    }

    private static CudaOptimizationComparison parseRow(List<String> row) {
        if (row.size() != HEADERS.size()) {
            throw new IllegalArgumentException("Expected " + HEADERS.size() + " columns.");
        }
        if (!row.get(23).equals("PASS")) {
            throw new IllegalArgumentException("Expected a verified comparison with correctness PASS.");
        }
        var config = new CudaSimulationConfig(Integer.parseInt(row.get(1)), Integer.parseInt(row.get(2)),
                Integer.parseInt(row.get(3)));
        var baseline = new CudaOptimizationComparison.Measurement(number(row, 6), number(row, 8),
                number(row, 11), number(row, 16), number(row, 18),
                CudaBenchmarkSummary.Winner.valueOf(row.get(20)));
        var optimized = new CudaOptimizationComparison.Measurement(number(row, 7), number(row, 9),
                number(row, 12), number(row, 17), number(row, 19),
                CudaBenchmarkSummary.Winner.valueOf(row.get(21)));
        // The legacy exporter rounds measurements and derived values independently.
        return new CudaOptimizationComparison(Integer.parseInt(row.get(0)), config, Integer.parseInt(row.get(4)),
                Integer.parseInt(row.get(5)), baseline, optimized, number(row, 10), number(row, 13),
                number(row, 14), number(row, 15), CudaOptimizationComparison.Status.valueOf(row.get(22)));
    }

    private static double number(List<String> row, int index) {
        return Double.parseDouble(row.get(index));
    }
}
