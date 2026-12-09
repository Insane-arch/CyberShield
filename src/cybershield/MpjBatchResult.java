package cybershield;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Versioned data exchanged by the MPJ batch command and Java callers. */
public record MpjBatchResult(int ranks, int computers, int steps, boolean roundRobin, int compromisedTotal,
        List<Task> tasks) {
    private static final String HEADER = "CYBERSHIELD_MPJ_BATCH";
    private static final String ROW = "CYBERSHIELD_MPJ_TASK";
    private static final String VERSION = "1";

    public record Task(int id, int rank, int scenario, int localTotal, int workerTotal) {
    }

    public MpjBatchResult {
        tasks = List.copyOf(tasks);
    }

    public List<String> toLines() {
        List<String> lines = new ArrayList<>(tasks.size() + 1);
        lines.add(String.join(",", HEADER, VERSION, Integer.toString(ranks), Integer.toString(computers),
                Integer.toString(steps), roundRobin ? "1" : "0", Integer.toString(compromisedTotal),
                Integer.toString(tasks.size())));
        for (Task task : tasks) {
            lines.add(String.join(",", ROW, VERSION, Integer.toString(task.id()), Integer.toString(task.rank()),
                    Integer.toString(task.scenario()), Integer.toString(task.localTotal()),
                    Integer.toString(task.workerTotal())));
        }
        return List.copyOf(lines);
    }

    /** Reads and verifies a single complete result from mixed machine and console output. */
    public static MpjBatchResult parse(List<String> output) {
        int[] header = null;
        List<Task> tasks = new ArrayList<>();
        for (String line : output) {
            String[] fields;
            if (line.startsWith(HEADER + ",")) {
                if (header != null) {
                    throw new IllegalArgumentException("More than one MPI batch header.");
                }
                fields = line.split(",", -1);
                header = numbers(fields, 8);
            } else if (line.startsWith(ROW + ",")) {
                if (header == null || tasks.size() >= header[5]) {
                    throw new IllegalArgumentException("MPI task row has no matching batch slot.");
                }
                fields = line.split(",", -1);
                var values = numbers(fields, 7);
                tasks.add(new Task(values[0], values[1], values[2], values[3], values[4]));
            }
        }
        if (header == null || header[5] != tasks.size() || header[0] < 1 || header[0] > 12
                || (header[3] != 0 && header[3] != 1)) {
            throw new IllegalArgumentException("MPI output did not contain a complete batch.");
        }
        int ranks = header[0];
        int computers = header[1];
        int steps = header[2];
        boolean roundRobin = header[3] == 1;
        var workload = DistributedBatch.chainWorkload(computers, steps, tasks.size());
        int aggregate = 0;
        for (int index = 0; index < tasks.size(); index++) {
            Task task = tasks.get(index);
            var expected = workload.get(index);
            int owner = roundRobin ? index % ranks : contiguousRank(index, tasks.size(), ranks);
            if (task.id() != index + 1 || task.rank() != owner || task.scenario() != expected.scenario()
                    || task.localTotal() != expected.expectedTotal() || task.workerTotal() != task.localTotal()) {
                throw new IllegalArgumentException("Invalid MPI result for task " + (index + 1) + ".");
            }
            aggregate += task.workerTotal();
        }
        if (header[4] != aggregate) {
            throw new IllegalArgumentException("MPI batch total disagrees with its task rows.");
        }
        return new MpjBatchResult(ranks, computers, steps, roundRobin, aggregate, tasks);
    }

    static boolean requiredOutput(String line) {
        return line.startsWith(HEADER + ",") || line.startsWith(ROW + ",")
                || (line.startsWith("All ") && line.endsWith(" batch results match local and expected totals."));
    }

    private static int[] numbers(String[] fields, int length) {
        if (fields.length != length || !VERSION.equals(fields[1])) {
            throw new IllegalArgumentException("Unsupported MPI result format.");
        }
        return Arrays.stream(fields, 2, length).mapToInt(Integer::parseInt).toArray();
    }

    private static int contiguousRank(int index, int taskCount, int ranks) {
        int base = taskCount / ranks;
        int remainder = taskCount % ranks;
        int upper = (base + 1) * remainder;
        return index < upper ? index / (base + 1) : remainder + (index - upper) / base;
    }
}
