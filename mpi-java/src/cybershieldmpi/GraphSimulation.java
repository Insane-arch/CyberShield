package cybershieldmpi;

import cybershield.DistributedBatch;
import cybershield.GraphCheckpoint;
import cybershield.MpjGraphResult;
import cybershield.MpjGraphResult.Exchange;
import cybershield.MpjRankEvent;
import cybershield.MpjRankEvent.Phase;
import cybershield.NetworkFactory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import mpi.MPI;

/** Executes one synthetic chain simulation across MPI ranks. */
public final class GraphSimulation {
    private record Launch(int[] settings, Path checkpoint, Path resume) {
    }

    private static final class RankEvents {
        private static final long PROGRESS_NANOS = TimeUnit.MILLISECONDS.toNanos(100);
        private final int rank;
        private final boolean enabled;
        private int step;
        private int lastProgressStep;
        private long lastProgressNanos;

        RankEvents(int rank, boolean enabled) {
            this.rank = rank;
            this.enabled = enabled;
            if (enabled) {
                resetProgress();
            }
        }

        void atStep(int completedSteps) {
            step = completedSteps;
        }

        void resetProgress() {
            if (enabled) {
                lastProgressStep = step;
                lastProgressNanos = System.nanoTime();
            }
        }

        void progress() {
            if (!enabled || step - lastProgressStep < MpjRankEvent.PROGRESS_STEP_GAP) {
                return;
            }
            long now = System.nanoTime();
            if (now - lastProgressNanos >= PROGRESS_NANOS) {
                emit(Phase.PROGRESS);
                lastProgressStep = step;
                lastProgressNanos = now;
            }
        }

        void emit(Phase phase) {
            if (enabled) {
                System.out.println(new MpjRankEvent(rank, phase, step).protocolLine());
            }
        }
    }

    @FunctionalInterface
    interface SnapshotHook {
        void update(int step, int rank, int[] snapshot);
    }

    private GraphSimulation() {
    }

    public static void main(String[] arguments) throws Exception {
        execute(arguments, null);
    }

    static void execute(String[] arguments, SnapshotHook hook) throws Exception {
        String[] args = MPI.Init(arguments);
        try {
            int rank = MPI.COMM_WORLD.Rank();
            int ranks = MPI.COMM_WORLD.Size();
            int[] settings = new int[12];
            Path checkpoint = null;
            Path resume = null;
            if (rank == 0) {
                try {
                    var launch = launch(args, ranks);
                    settings = launch.settings();
                    checkpoint = launch.checkpoint();
                    resume = launch.resume();
                } catch (IllegalArgumentException failure) {
                    System.err.println("Graph configuration error: " + failure.getMessage());
                }
            }
            MPI.COMM_WORLD.Bcast(settings, 0, settings.length, MPI.INT, 0);
            if (settings[0] == 0) {
                return;
            }
            var events = new RankEvents(rank, settings[10] == 1);
            events.emit(Phase.STARTED);
            try {
                boolean stopped = run(rank, ranks, settings, checkpoint, resume, hook, events);
                events.emit(stopped ? Phase.CHECKPOINTED : Phase.COMPLETED);
            } catch (Exception | Error failure) {
                events.emit(Phase.FAILED);
                throw failure;
            }
        } finally {
            MPI.Finalize();
        }
    }

    private static Launch launch(String[] args, int ranks) {
        if (args.length != 0 && args.length < 3) {
            throw new IllegalArgumentException(
                    "Use computers steps scenario [exchange] [--converge] [--verify-steps]"
                            + " [--checkpoint directory interval] [--stop-after-checkpoint] [--resume directory].");
        }
        int computers = args.length == 0 ? 100 : Integer.parseInt(args[0]);
        int steps = args.length == 0 ? 99 : Integer.parseInt(args[1]);
        int scenario = args.length == 0 ? NetworkFactory.NO_DEFENCE : Integer.parseInt(args[2]);
        new DistributedBatch.Task(computers, steps, scenario);
        new ChainPartition(computers, ranks);
        var strategy = Exchange.COLLECTIVE;
        int firstOption = 3;
        if (args.length > firstOption && !args[firstOption].startsWith("--")) {
            strategy = Exchange.valueOf(args[firstOption++].toUpperCase(Locale.ROOT));
        }
        var flags = new HashSet<String>();
        Path checkpoint = null;
        Path resume = null;
        int interval = 0;
        for (int index = firstOption; index < args.length; index++) {
            String option = args[index];
            if (!flags.add(option)) {
                throw new IllegalArgumentException("Unknown or duplicate graph option: " + option);
            }
            switch (option) {
                case "--converge", "--verify-steps", "--stop-after-checkpoint", "--rank-events",
                        "--wait-before-compute" -> { }
                case "--resume" -> {
                    if (index + 1 >= args.length) {
                        throw new IllegalArgumentException("Supply the directory containing the graph checkpoint.");
                    }
                    resume = Path.of(args[++index]).toAbsolutePath().normalize().resolve(GraphCheckpoint.FILE_NAME);
                }
                case "--checkpoint" -> {
                    if (index + 2 >= args.length) {
                        throw new IllegalArgumentException("Supply a checkpoint directory and step interval.");
                    }
                    Path directory = Path.of(args[++index]).toAbsolutePath().normalize();
                    interval = Integer.parseInt(args[++index]);
                    if (interval < 1 || interval > 1000
                            || !Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
                        throw new IllegalArgumentException("Use an existing checkpoint directory and interval of 1 to 1000 steps.");
                    }
                    checkpoint = directory.resolve(GraphCheckpoint.FILE_NAME);
                }
                default -> throw new IllegalArgumentException("Unknown graph option: " + option);
            }
        }
        boolean stop = flags.contains("--stop-after-checkpoint");
        boolean waitBeforeCompute = flags.contains("--wait-before-compute");
        if (waitBeforeCompute && strategy != Exchange.NONBLOCKING) {
            throw new IllegalArgumentException("--wait-before-compute requires nonblocking exchange.");
        }
        if (stop && checkpoint == null) {
            throw new IllegalArgumentException("--stop-after-checkpoint requires --checkpoint.");
        }
        return new Launch(new int[] {1, computers, steps, scenario, strategy.ordinal(),
                flags.contains("--converge") ? 1 : 0, flags.contains("--verify-steps") ? 1 : 0,
                interval, stop ? 1 : 0, resume == null ? 0 : 1, flags.contains("--rank-events") ? 1 : 0,
                waitBeforeCompute ? 1 : 0}, checkpoint, resume);
    }

    private static boolean run(int rank, int ranks, int[] settings, Path checkpoint, Path resume, SnapshotHook hook,
            RankEvents events)
            throws Exception {
        int computers = settings[1];
        int steps = settings[2];
        int scenario = settings[3];
        var workload = new GraphCheckpoint.Workload(computers, steps, scenario);
        var strategy = Exchange.values()[settings[4]];
        boolean converge = settings[5] == 1;
        boolean verifySteps = settings[6] == 1;
        int interval = settings[7];
        boolean stopAfterCheckpoint = settings[8] == 1;
        var graph = new ChainPartition(computers, ranks);
        var partition = graph.partition(rank);
        var state = new PartitionState(partition, computers, scenario);
        var exchange = new BoundaryExchange(strategy, partition, ranks, settings[11] == 1);
        var collection = new GraphStateCollection(graph, computers, ranks);
        int[] changedHere = new int[1];
        int[] changedAnywhere = new int[1];
        int startingStep = 0;
        boolean converged = false;
        if (settings[9] == 1) {
            var restoration = collection.restore(rank, resume, workload, state);
            startingStep = restoration.completedSteps();
            events.atStep(startingStep);
            events.emit(Phase.RESTORED);
            events.resetProgress();
            converged = converge && restoration.converged();
            if (rank == 0) {
                System.out.println(MpjGraphResult.CHECKPOINT_RESTORED_PREFIX + startingStep);
            }
        }
        int simulatedSteps = startingStep;
        long convergenceNanos = 0;
        int convergenceCalls = 0;
        var reference = verifySteps && rank == 0 ? new SequentialStepReference(computers, scenario) : null;
        int[] stepMismatch = verifySteps ? new int[1] : null;
        long propagationStarted = System.nanoTime();
        if (verifySteps) {
            verifyStep(startingStep, rank, graph, state, collection, reference, stepMismatch, hook);
        }
        if (interval > 0 && (startingStep == steps || converged)
                && publishCheckpoint(rank, state, collection, workload, startingStep, converged,
                        checkpoint, stopAfterCheckpoint)) {
            return true;
        }
        for (int step = startingStep; step < steps && !converged; step++) {
            changedHere[0] = exchange.step(step, state) ? 1 : 0;
            simulatedSteps++;
            events.atStep(simulatedSteps);
            if (verifySteps) {
                verifyStep(simulatedSteps, rank, graph, state, collection, reference, stepMismatch, hook);
            }
            if (converge) {
                long started = System.nanoTime();
                MPI.COMM_WORLD.Allreduce(changedHere, 0, changedAnywhere, 0, 1, MPI.INT, MPI.MAX);
                convergenceCalls++;
                convergenceNanos += System.nanoTime() - started;
                converged = changedAnywhere[0] == 0;
            }
            events.progress();
            if (interval > 0 && (simulatedSteps % interval == 0 || simulatedSteps == steps || converged)
                    && publishCheckpoint(rank, state, collection, workload, simulatedSteps, converged,
                            checkpoint, stopAfterCheckpoint)) {
                return true;
            }
            if (converged) {
                break;
            }
        }
        long[] localMetrics = {System.nanoTime() - propagationStarted, exchange.computationNanos(),
                exchange.exchangeNanos(), convergenceNanos, exchange.postingNanos(), exchange.waitingNanos(),
                0, 0, 0, 0, 0, convergenceCalls};
        exchange.recordOperations(localMetrics, 6);
        long[] metrics = new long[localMetrics.length * ranks];
        MPI.COMM_WORLD.Gather(localMetrics, 0, localMetrics.length, MPI.LONG, metrics, 0, localMetrics.length,
                MPI.LONG, 0);

        int[] local = state.snapshot();
        int[] count = {Arrays.stream(local).sum()};
        int[] total = new int[1];
        MPI.COMM_WORLD.Reduce(count, 0, total, 0, 1, MPI.INT, MPI.SUM, 0);
        var snapshot = collection.checkpoint(local, rank, workload, simulatedSteps, converged);
        if (rank == 0) {
            int[] global = snapshot.state().stream().mapToInt(Integer::intValue).toArray();
            long sequentialNanos = verify(graph, global, total[0], steps, scenario);
            var rankMetrics = new ArrayList<MpjGraphResult.Rank>(ranks);
            long maximumNanos = 0;
            for (int owner = 0; owner < ranks; owner++) {
                int index = owner * localMetrics.length;
                int neighbours = graph.partition(owner).boundaries().size();
                long payloads = (strategy == Exchange.COLLECTIVE ? 1L : neighbours) * (simulatedSteps - startingStep);
                long bytes = payloads * (strategy == Exchange.COLLECTIVE ? 3 : 2) * Integer.BYTES;
                var calls = new MpjGraphResult.Operations((int) metrics[index + 6], (int) metrics[index + 7],
                        (int) metrics[index + 8], (int) metrics[index + 9], (int) metrics[index + 10],
                        (int) metrics[index + 11]);
                rankMetrics.add(new MpjGraphResult.Rank(owner, collection.partitionSize(owner), neighbours, metrics[index],
                        metrics[index + 1], metrics[index + 2], metrics[index + 3], payloads, bytes,
                        metrics[index + 4], metrics[index + 5], Optional.of(calls)));
                maximumNanos = Math.max(maximumNanos, metrics[index]);
            }
            var result = new MpjGraphResult(computers, steps, scenario, strategy, converge, simulatedSteps,
                    total[0], sequentialNanos, maximumNanos, rankMetrics, startingStep);
            System.out.printf("Graph ranks: %d, computers: %d, steps: %d, scenario: %d%n",
                    ranks, computers, steps, scenario);
            System.out.println("Partition sizes: " + Arrays.toString(collection.partitionSizes()));
            System.out.println("Boundary exchange: " + strategy.name().toLowerCase(Locale.ROOT));
            if (strategy == Exchange.NONBLOCKING) {
                System.out.println("Non-blocking interior order: " + (settings[11] == 1 ? "after-wait" : "before-wait"));
            }
            System.out.println("Simulated steps: " + simulatedSteps);
            if (verifySteps) {
                System.out.println(MpjGraphResult.STEP_VERIFICATION_PREFIX + (result.executedSteps() + 1));
            }
            System.out.println("Max rank propagation ns: " + result.maxRankPropagationNanos());
            System.out.println("Compromised computers: " + total[0]);
            System.out.println(result.protocolLine());
            result.ranks().forEach(row -> System.out.println(row.protocolLine()));
            System.out.println("GRAPH PASS: Distributed state matches the sequential chain.");
        }
        return false;
    }

    private static boolean publishCheckpoint(int rank, PartitionState state, GraphStateCollection collection,
            GraphCheckpoint.Workload workload, int step, boolean converged, Path file, boolean stop) throws Exception {
        int[] failed = new int[1];
        try {
            var snapshot = collection.checkpoint(state.snapshot(), rank, workload, step, converged);
            if (rank == 0) {
                GraphCheckpoint.write(file, snapshot);
            }
        } catch (IOException | IllegalArgumentException failure) {
            if (rank != 0) {
                throw failure;
            }
            System.err.println("Graph checkpoint save at step " + step + " failed: " + failure.getMessage());
            failed[0] = 1;
        }
        MPI.COMM_WORLD.Bcast(failed, 0, failed.length, MPI.INT, 0);
        if (failed[0] != 0) {
            throw new IOException("Graph checkpoint publication failed at step " + step + ".");
        }
        if (rank == 0) {
            System.out.println(MpjGraphResult.CHECKPOINT_SAVED_PREFIX + step);
            if (stop) {
                System.out.println(MpjGraphResult.CHECKPOINT_STOPPED_PREFIX + step);
            }
        }
        return stop;
    }

    private static void verifyStep(int step, int rank, ChainPartition graph, PartitionState local, GraphStateCollection collection,
            SequentialStepReference reference, int[] mismatch, SnapshotHook hook) throws Exception {
        int[] snapshot = local.snapshot();
        if (hook != null) {
            hook.update(step, rank, snapshot);
        }
        int[] global = collection.collect(snapshot);
        if (rank == 0) {
            reference.advanceTo(step);
            int computer = reference.firstMismatch(global);
            mismatch[0] = computer;
            if (computer != 0) {
                System.err.println(mismatchMessage(step, graph, computer, reference.expectedState(computer),
                        global[computer - 1]));
            }
        }
        MPI.COMM_WORLD.Bcast(mismatch, 0, 1, MPI.INT, 0);
        if (mismatch[0] != 0) {
            throw new AssertionError("Graph step verification failed at step " + step + ".");
        }
    }

    static String mismatchMessage(int step, ChainPartition graph, int computer, int expected, int actual) {
        return "Graph state mismatch at step " + step + ", computer " + computer + " (rank "
                + graph.ownerOf(computer) + "): expected " + expected + ", observed " + actual + ".";
    }

    private static long verify(ChainPartition graph, int[] global, int total, int steps, int scenario) {
        var reference = new SequentialStepReference(global.length, scenario);
        long started = System.nanoTime();
        reference.advanceTo(steps);
        long elapsed = System.nanoTime() - started;
        int mismatch = reference.firstMismatch(global);
        if (mismatch != 0) {
            throw new AssertionError(mismatchMessage(steps, graph, mismatch, reference.expectedState(mismatch),
                    global[mismatch - 1]));
        }
        if (total != reference.compromisedCount()) {
            throw new AssertionError("Reduced count at step " + steps + ": expected "
                    + reference.compromisedCount() + ", observed " + total + ".");
        }
        return elapsed;
    }
}
