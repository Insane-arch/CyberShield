package cybershield;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

final class CudaBenchmarkSummaryCsv {
    private static final List<String> HEADERS = List.of("Configuration", "Computers", "Steps", "BlockSize",
            "Warmups", "Trials",
            "CpuMinimumMs", "CpuMaximumMs", "CpuMeanMs", "CpuMedianMs", "CpuStdDevMs",
            "GpuSpreadMinimumMs", "GpuSpreadMaximumMs", "GpuSpreadMeanMs", "GpuSpreadMedianMs", "GpuSpreadStdDevMs",
            "GpuTotalMinimumMs", "GpuTotalMaximumMs", "GpuTotalMeanMs", "GpuTotalMedianMs", "GpuTotalStdDevMs",
            "SpeedupMinimum", "SpeedupMaximum", "SpeedupMean", "SpeedupMedian", "SpeedupStdDev",
            "MedianBasedSpeedup", "PerformanceWinner", "Correctness");

    private CudaBenchmarkSummaryCsv() {}

    static List<CudaBenchmarkSummary> read(Path path) throws IOException {
        var csv = CsvReader.read(path);
        if (csv.isEmpty() || !csv.get(0).equals(HEADERS)) {
            throw new IOException("The file does not have the CyberShield summary CSV header.");
        }
        var summaries = new ArrayList<CudaBenchmarkSummary>();
        var seen = new HashSet<Integer>();
        for (int index = 1; index < csv.size(); index++) {
            try {
                var row = parseRow(csv.get(index));
                if (!seen.add(row.configurationId())) {
                    throw new IllegalArgumentException("Duplicate benchmark configuration.");
                }
                summaries.add(row);
            } catch (IllegalArgumentException failure) {
                throw new IOException("Invalid benchmark summary CSV record " + (index + 1)
                        + ". " + failure.getMessage(), failure);
            }
        }
        return List.copyOf(summaries);
    }

    private static CudaBenchmarkSummary parseRow(List<String> row) {
        if (row.size() != HEADERS.size()) {
            throw new IllegalArgumentException("Expected " + HEADERS.size() + " columns.");
        }
        if (!row.get(28).equals("PASS")) {
            throw new IllegalArgumentException("Expected a verified summary with correctness PASS.");
        }
        var workload = new CudaSimulationConfig(Integer.parseInt(row.get(1)), Integer.parseInt(row.get(2)),
                Integer.parseInt(row.get(3)));
        return new CudaBenchmarkSummary(Integer.parseInt(row.get(0)), workload, Integer.parseInt(row.get(4)),
                Integer.parseInt(row.get(5)), statistics(row, 6), statistics(row, 11), statistics(row, 16),
                statistics(row, 21), Double.parseDouble(row.get(26)),
                CudaBenchmarkSummary.Winner.valueOf(row.get(27)));
    }

    private static CudaBenchmarkSummary.Statistics statistics(List<String> row, int start) {
        return new CudaBenchmarkSummary.Statistics(Double.parseDouble(row.get(start)),
                Double.parseDouble(row.get(start + 1)), Double.parseDouble(row.get(start + 2)),
                Double.parseDouble(row.get(start + 3)), Double.parseDouble(row.get(start + 4)));
    }
}
