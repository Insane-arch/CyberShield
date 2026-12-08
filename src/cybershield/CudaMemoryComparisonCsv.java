package cybershield;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

final class CudaMemoryComparisonCsv {
    private static final List<String> HEADER = List.of("Computers", "Steps", "BlockSize", "Warmups",
            "Architecture", "Trials", "Metric", "BaselineMinMs", "BaselineMedianMs", "BaselineMaxMs",
            "BaselineStdDevMs", "OptimizedMinMs", "OptimizedMedianMs", "OptimizedMaxMs", "OptimizedStdDevMs",
            "SavedMs", "ReductionPercent");

    private record Key(CudaMemoryComparison.Workload workload, CudaMemoryComparison.Metric metric) {}

    private CudaMemoryComparisonCsv() {}

    static List<CudaMemoryComparison> read(Path csv) throws IOException {
        var rows = CsvReader.read(csv);
        if (rows.size() < 2 || !rows.get(0).equals(HEADER)) {
            throw new IOException("Expected a memory comparison CSV with a header and timing results.");
        }
        var result = new ArrayList<CudaMemoryComparison>();
        var seen = new HashSet<Key>();
        for (int index = 1; index < rows.size(); index++) {
            try {
                var row = parse(rows.get(index));
                if (!seen.add(new Key(row.workload(), row.metric()))) {
                    throw new IllegalArgumentException("The workload metric appears more than once.");
                }
                result.add(row);
            } catch (IllegalArgumentException failure) {
                throw new IOException("Invalid memory comparison CSV record " + (index + 1) + ". "
                        + failure.getMessage(), failure);
            }
        }
        return List.copyOf(result);
    }

    private static CudaMemoryComparison parse(List<String> fields) {
        if (fields.size() != HEADER.size()) {
            throw new IllegalArgumentException("Incorrect column count.");
        }
        var simulation = new CudaSimulationConfig(Integer.parseInt(fields.get(0)),
                Integer.parseInt(fields.get(1)), Integer.parseInt(fields.get(2)));
        var workload = new CudaMemoryComparison.Workload(simulation, Integer.parseInt(fields.get(3)),
                fields.get(4), Integer.parseInt(fields.get(5)));
        var row = new CudaMemoryComparison(workload, CudaMemoryComparison.Metric.fromField(fields.get(6)),
                timing(fields, 7), timing(fields, 11));
        var reduction = row.reductionPercent();
        if (!nearlyEqual(Double.parseDouble(fields.get(15)), row.savedMilliseconds())
                || (reduction.isEmpty() && !fields.get(16).isBlank())
                || (reduction.isPresent() && !nearlyEqual(Double.parseDouble(fields.get(16)), reduction.getAsDouble()))) {
            throw new IllegalArgumentException("Reported savings do not match the measured medians.");
        }
        return row;
    }

    private static boolean nearlyEqual(double left, double right) {
        return Double.isFinite(left) && Double.isFinite(right)
                && Math.abs(left - right) <= 8 * Math.ulp(Math.max(Math.abs(left), Math.abs(right)));
    }

    private static CudaMemoryComparison.Timing timing(List<String> fields, int start) {
        return new CudaMemoryComparison.Timing(Double.parseDouble(fields.get(start)),
                Double.parseDouble(fields.get(start + 1)), Double.parseDouble(fields.get(start + 2)),
                Double.parseDouble(fields.get(start + 3)));
    }
}
