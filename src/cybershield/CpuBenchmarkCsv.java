package cybershield;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;

final class CpuBenchmarkCsv {
    private static final List<String> HEADERS = List.of("Kind", "Topology", "Computers", "Steps", "Defence",
            "Mode", "Workers", "Warmups", "Trial", "ElapsedNs", "MedianNs", "Speedup", "EfficiencyPercent");

    private CpuBenchmarkCsv() {}

    static void write(Path destination, CpuBenchmarkResult result) throws IOException {
        Path target = destination.toAbsolutePath().normalize();
        Path parent = target.getParent();
        if (parent == null || !Files.isDirectory(parent)) {
            throw new IOException("Select a CPU benchmark CSV in an existing directory.");
        }
        var rows = new ArrayList<String>();
        rows.add(String.join(",", HEADERS));
        var workload = result.plan().workload();
        for (var row : result.rows()) {
            var series = row.series();
            String defence = series.kind() == CpuTimingSeries.Kind.STEP ? workload.defence().name() : "ALL";
            for (int index = 0; index < series.elapsedNanos().size(); index++) {
                rows.add(String.join(",", series.kind().name(), workload.topology().name(),
                        Integer.toString(workload.computers()), Integer.toString(workload.steps()), defence,
                        series.mode(), Integer.toString(series.workers()), Integer.toString(result.plan().repetitions().warmups()),
                        Integer.toString(index + 1), Long.toString(series.elapsedNanos().get(index)),
                        Double.toString(row.medianNanos()), optional(row.speedup()), optional(row.efficiencyPercent())));
            }
        }
        var pending = Files.createTempFile(parent, ".cybershield-cpu-", ".csv");
        try {
            Files.write(pending, rows, StandardCharsets.UTF_8);
            Files.move(pending, target);
        } finally {
            Files.deleteIfExists(pending);
        }
    }

    private static String optional(OptionalDouble value) {
        return value.isPresent() ? Double.toString(value.getAsDouble()) : "";
    }
}
