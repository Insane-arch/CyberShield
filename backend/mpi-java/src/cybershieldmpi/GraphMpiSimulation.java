package cybershieldmpi;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import mpi.MPI;
import mpi.MPIException;

/** Runs a synthetic arbitrary graph in the local MPI communicator. */
public final class GraphMpiSimulation {
    public enum Exchange { COLLECTIVE, BLOCKING, NONBLOCKING, COMPACT, DELTA }

    private record Options(GraphTopology topology, int steps, Exchange exchange, boolean verifySteps, boolean profile,
            List<Integer> seeds, List<Integer> protectedNodes, List<Integer> isolatedNodes,
            java.util.Map<Integer, List<Integer>> isolationSchedule,
            java.util.Map<Integer, List<Integer>> protectionSchedule, Long scenarioSeed, boolean stepStats,
            boolean containment) {
        static Options parse(String[] args) {
            if (args.length < 4 || args.length > 14) {
                throw new IllegalArgumentException("Use topology dimensions steps exchange with optional flags.");
            }
            var flags = new java.util.HashMap<String, String>();
            for (int index = 4; index < args.length; index++) {
                String[] flag = args[index].split("=", 2);
                boolean switchFlag = java.util.Set.of("--verify-steps", "--profile", "--step-stats", "--containment")
                        .contains(flag[0]);
                if ((!switchFlag && !java.util.Set.of("--seeds", "--protect", "--isolate", "--isolate-at", "--protect-at",
                        "--scenario-seed")
                        .contains(flag[0]))
                        || (switchFlag != (flag.length == 1))
                        || flags.putIfAbsent(flag[0], switchFlag ? "" : flag[1]) != null) {
                    throw new IllegalArgumentException("Unknown, incomplete, or repeated graph option " + flag[0]);
                }
            }
            String[] dimensions = args[1].split("x", -1);
            int size = Integer.parseInt(dimensions[0]);
            int steps = Integer.parseInt(args[2]);
            if (steps < 0 || steps > 1000 || size < 1 || size > 1000) {
                throw new IllegalArgumentException("Use 1 to 1000 vertices and 0 to 1000 steps.");
            }
            GraphTopology topology;
            if (args[0].equals("grid")) {
                if (dimensions.length != 2) {
                    throw new IllegalArgumentException("Grid dimensions must be rowsxcolumns.");
                }
                int columns = Integer.parseInt(dimensions[1]);
                if (columns < 1 || (long) size * columns > 1000) {
                    throw new IllegalArgumentException("Grid must contain 1 to 1000 vertices.");
                }
                topology = GraphTopology.grid(size, columns);
            } else {
                if (dimensions.length != 1) {
                    throw new IllegalArgumentException("This topology expects one size.");
                }
                topology = switch (args[0]) {
                    case "ring" -> GraphTopology.ring(size);
                    case "star" -> GraphTopology.star(size);
                    case "tree" -> GraphTopology.tree(2, size, 1000);
                    case "random" -> GraphTopology.random(size, 0.1, 73);
                    case "clustered" -> {
                        if (size > 250) {
                            throw new IllegalArgumentException("Cluster size exceeds 250 vertices.");
                        }
                        yield GraphTopology.clustered(4, size, 0.6, 4, 73);
                    }
                    default -> throw new IllegalArgumentException("Unsupported topology " + args[0]);
                };
            }
            if (topology.nodes().size() > 1000) {
                throw new IllegalArgumentException("Topology exceeds 1000 vertices.");
            }
            int count = topology.nodes().size();
            Long scenarioSeed = flags.containsKey("--scenario-seed") ? Long.valueOf(flags.get("--scenario-seed")) : null;
            if (scenarioSeed != null && (flags.containsKey("--seeds") || flags.containsKey("--protect")
                    || flags.containsKey("--isolate"))) {
                throw new IllegalArgumentException("Choose a scenario seed or explicit initial vertex sets.");
            }
            GraphScenario scenario = scenarioSeed == null
                    ? new GraphScenario(vertices(flags.getOrDefault("--seeds", "0"), count),
                            vertices(flags.getOrDefault("--isolate", ""), count),
                            vertices(flags.getOrDefault("--protect", ""), count))
                    : GraphScenario.generate(count, scenarioSeed);
            return new Options(topology, steps, Exchange.valueOf(args[3].toUpperCase(Locale.ROOT)),
                    flags.containsKey("--verify-steps"), flags.containsKey("--profile"),
                    scenario.seeds(), scenario.protectedNodes(), scenario.isolated(),
                    schedule(flags.getOrDefault("--isolate-at", ""), steps, count),
                    schedule(flags.getOrDefault("--protect-at", ""), steps, count), scenarioSeed,
                    flags.containsKey("--step-stats"), flags.containsKey("--containment"));
        }
    }

    private static List<Integer> vertices(String value, int size) {
        if (value.isEmpty()) {
            return List.of();
        }
        var vertices = new java.util.LinkedHashSet<Integer>();
        for (String item : value.split(",", -1)) {
            int index = Integer.parseInt(item);
            if (index < 0 || index >= size || !vertices.add(index)) {
                throw new IllegalArgumentException("Vertex indexes must be unique and within the topology.");
            }
        }
        return List.copyOf(vertices);
    }

    private static java.util.Map<Integer, List<Integer>> schedule(String value, int steps, int size) {
        if (value.isEmpty()) {
            return java.util.Map.of();
        }
        var entries = new java.util.HashMap<Integer, java.util.ArrayList<Integer>>();
        var seen = new java.util.HashSet<Integer>();
        for (String item : value.split(",", -1)) {
            String[] parts = item.split(":", -1);
            if (parts.length != 2) {
                throw new IllegalArgumentException("Schedules use step:vertex pairs.");
            }
            int step = Integer.parseInt(parts[0]);
            int vertex = Integer.parseInt(parts[1]);
            if (step < 1 || step > steps || vertex < 0 || vertex >= size || !seen.add(vertex)) {
                throw new IllegalArgumentException("Schedules require valid steps and unique vertex indexes.");
            }
            entries.computeIfAbsent(step, ignored -> new java.util.ArrayList<>()).add(vertex);
        }
        var result = new java.util.HashMap<Integer, List<Integer>>();
        entries.forEach((step, vertices) -> result.put(step, List.copyOf(vertices)));
        return java.util.Map.copyOf(result);
    }

    private GraphMpiSimulation() {}

    public static void main(String[] args) throws Exception {
        args = MPI.Init(args);
        try {
            run(Options.parse(args));
        } finally {
            MPI.Finalize();
        }
    }

    private static void run(Options options) throws MPIException {
        int rank = MPI.COMM_WORLD.Rank();
        int ranks = MPI.COMM_WORLD.Size();
        var topology = options.topology();
        var partition = GraphPartition.roundRobin(topology, ranks);
        int[] initial = new int[partition.vertexCount()];
        for (int seed : options.seeds()) {
            initial[seed] = 1;
        }
        var isolated = new java.util.LinkedHashSet<>(options.isolatedNodes());
        var protectedNodes = new java.util.LinkedHashSet<>(options.protectedNodes());
        var config = new GraphExecutionConfig(topology, partition, initial,
                isolated.stream().mapToInt(Integer::intValue).toArray(),
                protectedNodes.stream().mapToInt(Integer::intValue).toArray());
        int[] local = new int[initial.length];
        for (int seed : options.seeds()) {
            local[seed] = partition.ownerOf(seed) == rank ? 1 : 0;
        }
        int[] global = new int[local.length];
        var profile = options.profile() ? new GraphOperationProfile() : null;
        var exchange = new GraphSparseExchange(new GraphCommunicationPlan(partition), rank,
                options.exchange() == Exchange.COMPACT, profile);
        var reference = new GraphReference(topology, options.seeds(), options.isolatedNodes(), options.protectedNodes());
        if (options.stepStats() && rank == 0) {
            printStep(0, options.seeds().size(), isolated.size(), protectedNodes.size());
        }
        MPI.COMM_WORLD.Barrier();
        long started = System.nanoTime();
        for (int step = 1; step <= options.steps(); step++) {
            var scheduled = options.isolationSchedule().getOrDefault(step, List.of());
            boolean changed = isolated.addAll(scheduled);
            changed |= protectedNodes.addAll(options.protectionSchedule().getOrDefault(step, List.of()));
            if (changed) {
                config = new GraphExecutionConfig(topology, partition, initial,
                        isolated.stream().mapToInt(Integer::intValue).toArray(),
                        protectedNodes.stream().mapToInt(Integer::intValue).toArray());
            }
            switch (options.exchange()) {
                case COLLECTIVE -> {
                    long callStart = profile == null ? 0 : System.nanoTime();
                    collect(local, global);
                    if (profile != null) profile.record(GraphOperationProfile.Operation.ALLREDUCE, callStart);
                }
                case BLOCKING -> exchange.blocking(step, local);
                case NONBLOCKING, COMPACT -> exchange.nonblocking(step, local);
                case DELTA -> exchange.changedOnly(step, local);
            }
            local = GraphMpiEngine.advance(config, rank, options.exchange() == Exchange.COLLECTIVE ? global : local);
            if (options.verifySteps()) {
                collect(local, global);
                advanceReference(options, reference, step);
                verify(global, reference, step);
            }
            if (options.stepStats()) {
                int[] localCount = {GraphStateAggregation.compromisedCount(local)};
                int[] total = new int[1];
                MPI.COMM_WORLD.Reduce(localCount, 0, total, 0, 1, MPI.INT, MPI.SUM, 0);
                if (rank == 0) {
                    printStep(step, total[0], isolated.size(), protectedNodes.size());
                }
            }
        }
        long[] elapsed = {System.nanoTime() - started};
        long[] maximumElapsed = new long[1];
        long[] localWords = {options.exchange() == Exchange.COLLECTIVE
                ? (long) local.length * options.steps() : exchange.sentWords()};
        long[] totalWords = new long[1];
        MPI.COMM_WORLD.Reduce(elapsed, 0, maximumElapsed, 0, 1, MPI.LONG, MPI.MAX, 0);
        MPI.COMM_WORLD.Reduce(localWords, 0, totalWords, 0, 1, MPI.LONG, MPI.SUM, 0);
        long[] applicationCalls = null;
        long[] applicationTimes = null;
        if (profile != null) {
            long[] counts = profile.counts();
            applicationCalls = new long[counts.length];
            applicationTimes = new long[counts.length];
            MPI.COMM_WORLD.Reduce(counts, 0, applicationCalls, 0, counts.length, MPI.LONG, MPI.SUM, 0);
            MPI.COMM_WORLD.Reduce(profile.nanos(), 0, applicationTimes, 0, counts.length, MPI.LONG, MPI.SUM, 0);
        }
        collect(local, global);
        if (!options.verifySteps()) {
            for (int step = 1; step <= options.steps(); step++) {
                advanceReference(options, reference, step);
            }
        }
        verify(global, reference, options.steps());
        if (rank == 0) {
            if (options.scenarioSeed() != null) {
                System.out.printf("ARBITRARY GRAPH SCENARIO: seed=%d seeds=%s isolated=%s protected=%s%n",
                        options.scenarioSeed(), options.seeds(), options.isolatedNodes(), options.protectedNodes());
            }
            int compromised = GraphStateAggregation.compromisedCount(global);
            if (options.containment()) {
                var baseline = new GraphReference(topology, options.seeds(), List.of(), List.of());
                baseline.run(options.steps(), false);
                printContainment(baseline.compromisedCount(), compromised, options.seeds().size());
            }
            System.out.printf("ARBITRARY GRAPH PASS: vertices=%d steps=%d exchange=%s compromised=%d ranks=%d%n",
                    global.length, options.steps(), options.exchange(), compromised, ranks);
            System.out.printf("ARBITRARY GRAPH METRICS: max_rank_loop_ns=%d logical_words=%d verify_steps=%b%n",
                    maximumElapsed[0], totalWords[0], options.verifySteps());
            if (options.profile()) {
                System.out.println(GraphCommunicationMeasurements.localMulticore(totalWords[0]).report());
                System.out.println(GraphOperationProfile.report(applicationCalls));
                System.out.println(GraphOperationProfile.reportTimes(applicationTimes));
            }
        }
    }

    private static void printContainment(int baseline, int defended, int seeded) {
        int prevented = baseline - defended;
        if (prevented < 0 || defended < seeded) {
            throw new IllegalStateException("Containment result violates monotonic graph state.");
        }
        int baselineNew = baseline - seeded;
        String reduction = baselineNew == 0 ? "unavailable"
                : String.format(Locale.ROOT, "%.6f", (double) prevented / baselineNew);
        System.out.printf("ARBITRARY GRAPH CONTAINMENT: baseline=%d defended=%d prevented=%d propagation_reduction=%s%n",
                baseline, defended, prevented, reduction);
    }

    private static void printStep(int step, int compromised, int isolated, int protectedNodes) {
        System.out.printf("ARBITRARY GRAPH STEP: step=%d compromised=%d isolated=%d protected=%d%n",
                step, compromised, isolated, protectedNodes);
    }

    private static void advanceReference(Options options, GraphReference reference, int step) {
        options.isolationSchedule().getOrDefault(step, List.of()).forEach(reference::isolate);
        options.protectionSchedule().getOrDefault(step, List.of()).forEach(reference::protect);
        reference.runStep();
    }

    private static void collect(int[] local, int[] global) throws MPIException {
        MPI.COMM_WORLD.Allreduce(local, 0, global, 0, local.length, MPI.INT, MPI.MAX);
    }

    private static void verify(int[] global, GraphReference reference, int step) {
        if (!Arrays.equals(global, reference.state())) {
            throw new IllegalStateException("Arbitrary graph state differs from reference at step " + step + ".");
        }
    }
}
