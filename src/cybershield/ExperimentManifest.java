package cybershield;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/** Versioned description of ordered local benchmark cases. */
public record ExperimentManifest(UUID id, UUID replayOf, String sourceRevision, Environment environment,
        List<Case> cases) {
    private static final String SCHEMA = "CYBERSHIELD_EXPERIMENT_V1";
    private static final int MAX_BYTES = 65_536;
    private static final int MAX_CASES = 32;

    public record Environment(String javaVersion, String os, String architecture, int logicalProcessors,
            long physicalMemoryBytes) {
        public Environment {
            field(javaVersion);
            field(os);
            field(architecture);
            if (logicalProcessors < 1 || physicalMemoryBytes < 0) {
                throw new IllegalArgumentException("Invalid experiment environment.");
            }
        }

        static Environment capture() {
            var platform = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
            long memory = platform instanceof com.sun.management.OperatingSystemMXBean osBean
                    ? Math.max(0, osBean.getTotalMemorySize()) : 0;
            return new Environment(System.getProperty("java.version"), platform.getName(), platform.getArch(),
                    Runtime.getRuntime().availableProcessors(), memory);
        }
    }

    public sealed interface Case permits Graph, Socket {
        String name();
        int computers();
        int steps();
        int warmups();
        int trials();
        String line();
    }

    public record Graph(String name, int computers, int steps, int scenario, int ranks, MpjGraphResult.Exchange exchange,
            int warmups, int trials) implements Case {
        public Graph {
            validateCase(name, warmups, trials);
            new DistributedBatch.Task(computers, steps, scenario);
            Objects.requireNonNull(exchange, "exchange");
            if (ranks < 1 || ranks > 12) {
                throw new IllegalArgumentException("Use 1 to 12 ranks.");
            }
        }

        @Override
        public String line() {
            return row("graph", name, computers, steps, scenario, ranks, exchange, warmups, trials);
        }
    }

    /** Socket experiments use explicit IPv4 loopback worker ports. */
    public record Socket(String name, int computers, int steps, int tasks, DistributedBatch.Scheduling scheduling,
            List<Integer> workerPorts, int connectionBatchSize, WorkerProtocol protocol, int warmups, int trials)
            implements Case {
        public Socket {
            validateCase(name, warmups, trials);
            new DistributedBatch.Task(computers, steps, 0);
            if (tasks < 1 || tasks > 100 || connectionBatchSize < 1 || connectionBatchSize > WorkerProtocol.MAX_TASKS) {
                throw new IllegalArgumentException("Use 1 to 100 tasks and tasks per connection.");
            }
            workerPorts = List.copyOf(workerPorts);
            if (workerPorts.isEmpty() || workerPorts.size() > 64
                    || new HashSet<>(workerPorts).size() != workerPorts.size()
                    || workerPorts.stream().anyMatch(port -> port < 1 || port > 65535)) {
                throw new IllegalArgumentException("Use 1 to 64 unique loopback worker ports.");
            }
            Objects.requireNonNull(scheduling, "scheduling");
            Objects.requireNonNull(protocol, "protocol");
        }

        @Override
        public String line() {
            String ports = workerPorts.stream().map(String::valueOf).collect(Collectors.joining(","));
            return row("socket", name, computers, steps, tasks, scheduling, ports, connectionBatchSize, protocol,
                    warmups, trials);
        }
    }

    public ExperimentManifest {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(environment, "environment");
        if (id.equals(replayOf) || sourceRevision == null || !sourceRevision.matches("unknown|[a-f0-9]{40}|[a-f0-9]{64}")) {
            throw new IllegalArgumentException("Invalid experiment lineage or Git revision.");
        }
        cases = List.copyOf(cases);
        if (cases.isEmpty() || cases.size() > MAX_CASES) {
            throw new IllegalArgumentException("Supply 1 to 32 ordered cases.");
        }
        var names = new HashSet<String>();
        for (var entry : cases) {
            if (!names.add(entry.name().toLowerCase(java.util.Locale.ROOT))) {
                throw new IllegalArgumentException("Duplicate experiment case name.");
            }
        }
    }

    public static ExperimentManifest capture(String sourceRevision, List<Case> cases) {
        return new ExperimentManifest(UUID.randomUUID(), null, sourceRevision, Environment.capture(), cases);
    }

    public ExperimentManifest replay(String revision) {
        return new ExperimentManifest(UUID.randomUUID(), id, revision, Environment.capture(), cases);
    }

    public Path write(Path file) throws IOException {
        return Files.writeString(file, serialize(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
    }

    public String serialize() {
        var result = new StringBuilder(row(SCHEMA, id, replayOf == null ? "-" : replayOf, sourceRevision)).append('\n')
                .append(row("environment", environment.javaVersion(), environment.os(), environment.architecture(),
                        environment.logicalProcessors(), environment.physicalMemoryBytes())).append('\n');
        for (var entry : cases) {
            result.append(entry.line()).append('\n');
        }
        return result.toString();
    }

    public static ExperimentManifest read(Path file) throws IOException {
        if (!Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Select a regular manifest file.");
        }
        try (var input = Files.newInputStream(file, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) {
                throw new IOException("Experiment manifest exceeds the file size limit.");
            }
            return parse(StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString());
        }
    }

    public static ExperimentManifest parse(String text) {
        if (text.length() > MAX_BYTES || text.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new IllegalArgumentException("Experiment manifest exceeds the size limit.");
        }
        List<String> lines = text.lines().toList();
        if (lines.size() < 3 || lines.size() > MAX_CASES + 2) {
            throw new IllegalArgumentException("Invalid experiment row count.");
        }
        String[] header = fields(lines.getFirst(), SCHEMA, 4);
        String[] env = fields(lines.get(1), "environment", 6);
        var environment = new Environment(env[1], env[2], env[3], number(env[4]), Long.parseLong(unsigned(env[5])));
        List<Case> cases = new ArrayList<>();
        for (String line : lines.subList(2, lines.size())) {
            if (line.startsWith("graph\t")) {
                String[] row = fields(line, "graph", 9);
                cases.add(new Graph(row[1], number(row[2]), number(row[3]), number(row[4]), number(row[5]),
                        MpjGraphResult.Exchange.valueOf(row[6]), number(row[7]), number(row[8])));
            } else {
                String[] row = fields(line, "socket", 11);
                var ports = java.util.Arrays.stream(row[6].split(",", -1)).map(ExperimentManifest::number).toList();
                cases.add(new Socket(row[1], number(row[2]), number(row[3]), number(row[4]),
                        DistributedBatch.Scheduling.valueOf(row[5]), ports, number(row[7]),
                        WorkerProtocol.valueOf(row[8]), number(row[9]), number(row[10])));
            }
        }
        UUID parent = "-".equals(header[2]) ? null : uuid(header[2]);
        return new ExperimentManifest(uuid(header[1]), parent, header[3], environment, cases);
    }

    private static void validateCase(String name, int warmups, int trials) {
        if (name == null || !name.matches("[A-Za-z][A-Za-z0-9_-]{0,39}")
                || warmups < 0 || warmups > 10 || trials < 1 || trials > 20) {
            throw new IllegalArgumentException("Invalid experiment case name or trial count.");
        }
    }

    private static void field(String value) {
        if (value == null || value.isBlank() || value.length() > 100
                || value.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Invalid experiment environment field.");
        }
    }

    private static String[] fields(String line, String first, int count) {
        String[] fields = line.split("\t", -1);
        if (fields.length != count || !first.equals(fields[0])) {
            throw new IllegalArgumentException("Invalid " + first + " row.");
        }
        return fields;
    }

    private static int number(String value) {
        return Integer.parseInt(unsigned(value));
    }

    private static String unsigned(String value) {
        if (!value.matches("0|[1-9][0-9]{0,18}")) {
            throw new IllegalArgumentException("Experiment integers must use unsigned decimal notation.");
        }
        return value;
    }

    private static UUID uuid(String value) {
        UUID id = UUID.fromString(value);
        if (!id.toString().equals(value)) {
            throw new IllegalArgumentException("Experiment UUIDs must use canonical form.");
        }
        return id;
    }

    private static String row(Object... values) {
        return java.util.Arrays.stream(values).map(String::valueOf).collect(Collectors.joining("\t"));
    }
}
