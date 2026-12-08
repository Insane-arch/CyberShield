package cybershield;

import java.nio.file.Files;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class HistoryReportingChecks {
    private static final Instant NOW = Instant.parse("2026-12-08T12:34:56Z");

    private HistoryReportingChecks() {}

    public static void main(String[] args) throws Exception {
        storage();
        System.out.println("History and reporting checks passed.");
    }

    private static HistoryRecord simulation() {
        var settings = new LinkedHashMap<>(Map.of("Topology", "Chain", "Note", "Value | quote \" and\nnewline <text>"));
        var result = new RecordedSimulation(List.of(new RecordedSimulation.Row("Chain", 0, 8, 0, 1, "Completed"),
                new RecordedSimulation.Row("Chain", 1, 8, 1, 2, "Completed")));
        var run = HistoryRecord.completed(Clock.fixed(NOW, ZoneOffset.UTC), "CPU parallelism", "Sequential", settings, result, null);
        settings.put("Topology", "Star");
        require(run.settings().get("Topology").equals("Chain"), "Settings snapshot is immutable");
        return run;
    }

    private static HistoryRecord benchmark(boolean comparison) {
        var settings = Map.of("Topology", "Chain", "Computers", "100", "Steps", "99", "Repetitions", "4", "Tasks", "12");
        var row = new RecordedBenchmark.Row("Sequential CPU", "Computation", "", 1, 1_250_000L, 1, 1.0, 1.0, "Verified");
        return HistoryRecord.completed(Clock.fixed(NOW.plusSeconds(1), ZoneOffset.UTC), "Benchmarks", "Timing", settings,
                null, new RecordedBenchmark(comparison, List.of(row)));
    }

    private static void storage() throws Exception {
        var folder = Files.createTempDirectory("cybershield-history-checks-");
        var first = new HistoryStore(folder);
        var simulation = simulation();
        var benchmark = benchmark(false);
        var comparison = benchmark(true);
        first.save(simulation);
        first.save(benchmark);
        first.save(comparison);
        var second = new HistoryStore(folder);
        var load = second.load();
        require(load.records().containsAll(List.of(simulation, benchmark, comparison)), "Round trip every result kind");
        require(!load.records().getFirst().id().equals(simulation.id()) && load.problems().isEmpty(), "Completion timing order");
        try {
            second.save(simulation);
            throw new AssertionError("Duplicate run id was accepted.");
        } catch (java.nio.file.FileAlreadyExistsException expected) {
            require(second.load().records().size() == 3, "Duplicate attempt preserves prior records");
        }
        Files.writeString(folder.resolve("invalid.run.csv"), "invalid");
        var mixed = second.load();
        require(mixed.problems().size() == 1 && mixed.records().size() == 3, "Unreadable archive isolation");
        require(second.delete(benchmark.id()), "Selected history record deleted");
        require(second.load().records().containsAll(List.of(simulation, comparison)) && second.load().records().size() == 2,
                "Delete leaves unrelated runs intact");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
