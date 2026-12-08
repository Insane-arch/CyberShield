package cybershield;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

final class CudaBenchmarkTrialCsv {
    private static final List<String> HEADERS = List.of("Configuration", "Computers", "Steps",
            "BlockSize", "Trial", "CpuMs", "GpuSpreadMs", "GpuTotalMs", "Speedup", "Correctness");

    private record TrialKey(int configuration, int trial) {}

    private CudaBenchmarkTrialCsv() {}

    static List<CudaBenchmarkTrial> read(Path path) throws IOException {
        var csv = CsvReader.read(path);
        if (csv.isEmpty() || !csv.get(0).equals(HEADERS)) {
            throw new IOException("The file does not have the CyberShield trial CSV header.");
        }
        var trials = new ArrayList<CudaBenchmarkTrial>();
        var configurations = new HashMap<Integer, CudaSimulationConfig>();
        var seen = new HashSet<TrialKey>();
        for (int index = 1; index < csv.size(); index++) {
            try {
                var row = parseRow(csv.get(index));
                var previous = configurations.putIfAbsent(row.configurationId(), row.workload());
                if (previous != null && !previous.equals(row.workload())) {
                    throw new IllegalArgumentException("Conflicting workloads for the same configuration.");
                }
                if (!seen.add(new TrialKey(row.configurationId(), row.trialNumber()))) {
                    throw new IllegalArgumentException("Duplicate measured trial.");
                }
                trials.add(row);
            } catch (IllegalArgumentException failure) {
                throw new IOException("Invalid benchmark trial CSV record " + (index + 1)
                        + ". " + failure.getMessage(), failure);
            }
        }
        return List.copyOf(trials);
    }

    private static CudaBenchmarkTrial parseRow(List<String> cells) {
        if (cells.size() != HEADERS.size()) {
            throw new IllegalArgumentException("Expected " + HEADERS.size() + " columns.");
        }
        if (!cells.get(9).equals("PASS")) {
            throw new IllegalArgumentException("Expected a verified trial with correctness PASS.");
        }
        var workload = new CudaSimulationConfig(Integer.parseInt(cells.get(1)), Integer.parseInt(cells.get(2)),
                Integer.parseInt(cells.get(3)));
        return new CudaBenchmarkTrial(Integer.parseInt(cells.get(0)), workload,
                Integer.parseInt(cells.get(4)), Double.parseDouble(cells.get(5)),
                Double.parseDouble(cells.get(6)), Double.parseDouble(cells.get(7)),
                Double.parseDouble(cells.get(8)));
    }
}
