package cybershield;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

record CudaMemoryProfile(Path path, String fingerprint, Map<Case, Set<Integer>> repetitions) {
    private static final List<String> HEADERS = List.of("SourceSha256", "Architecture", "Computers", "Steps",
            "BlockSize", "Warmups", "Trial", "Scenario", "AllocationMs", "UploadMs", "DownloadMs", "ReleaseMs",
            "PropagationMs", "GpuTotalMs", "Correctness");

    record Case(CudaSimulationConfig workload, int warmups, String architecture) {}

    CudaMemoryProfile {
        path = path.toAbsolutePath().normalize();
        var snapshot = new HashMap<Case, Set<Integer>>();
        repetitions.forEach((workload, trials) -> snapshot.put(workload, Set.copyOf(trials)));
        repetitions = Map.copyOf(snapshot);
    }

    static CudaMemoryProfile read(Path path) throws IOException {
        var file = CsvReader.read(path);
        if (file.size() < 2 || !file.get(0).equals(HEADERS) || file.get(1).size() != HEADERS.size()) {
            throw new IOException("Expected a memory-profile CSV with verified scenario rows.");
        }
        String fingerprint = file.get(1).get(0);
        if (!fingerprint.matches("[a-fA-F0-9]{64}")) {
            throw new IOException("Invalid CUDA source fingerprint in the memory profile.");
        }

        var counts = new HashMap<Case, Set<Integer>>();
        for (int index = 1; index < file.size(); index++) {
            var row = file.get(index);
            try {
                if (row.size() != HEADERS.size() || !row.get(0).equals(fingerprint) || !row.get(14).equals("PASS")) {
                    throw new IllegalArgumentException("Expected a verified scenario from the same source.");
                }
                var workload = new CudaSimulationConfig(Integer.parseInt(row.get(2)),
                        Integer.parseInt(row.get(3)), Integer.parseInt(row.get(4)));
                int warmups = Integer.parseInt(row.get(5));
                int trial = Integer.parseInt(row.get(6));
                new CudaMemoryComparison.Workload(workload, warmups, row.get(1), trial);
                var key = new Case(workload, warmups, row.get(1));
                counts.computeIfAbsent(key, ignored -> new HashSet<>()).add(trial);
            } catch (IllegalArgumentException failure) {
                throw new IOException("Invalid memory-profile CSV record " + (index + 1) + ". "
                        + failure.getMessage(), failure);
            }
        }
        return new CudaMemoryProfile(path, fingerprint, counts);
    }
}
