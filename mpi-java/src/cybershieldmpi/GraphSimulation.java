package cybershieldmpi;

import cybershield.DistributedBatch;
import cybershield.NetworkFactory;
import cybershield.SequentialSimulator;
import java.util.Arrays;
import java.util.Locale;
import mpi.MPI;

/** Executes one synthetic chain simulation across MPI ranks. */
public final class GraphSimulation {
    private GraphSimulation() {
    }

    public static void main(String[] arguments) throws Exception {
        String[] args = MPI.Init(arguments);
        try {
            int rank = MPI.COMM_WORLD.Rank();
            int ranks = MPI.COMM_WORLD.Size();
            int[] settings = new int[6];
            if (rank == 0) {
                try {
                    settings = settings(args, ranks);
                } catch (IllegalArgumentException failure) {
                    System.err.println("Graph configuration error: " + failure.getMessage());
                }
            }
            MPI.COMM_WORLD.Bcast(settings, 0, settings.length, MPI.INT, 0);
            if (settings[0] == 0) {
                return;
            }
            run(rank, ranks, settings[1], settings[2], settings[3],
                    BoundaryExchange.Strategy.values()[settings[4]], settings[5] == 1);
        } finally {
            MPI.Finalize();
        }
    }

    private static int[] settings(String[] args, int ranks) {
        if (args.length != 0 && (args.length < 3 || args.length > 5)) {
            throw new IllegalArgumentException("Use computers steps scenario [collective|blocking|nonblocking] [--converge].");
        }
        int computers = args.length == 0 ? 100 : Integer.parseInt(args[0]);
        int steps = args.length == 0 ? 99 : Integer.parseInt(args[1]);
        int scenario = args.length == 0 ? NetworkFactory.NO_DEFENCE : Integer.parseInt(args[2]);
        new DistributedBatch.Task(computers, steps, scenario);
        new ChainPartition(computers, ranks);
        var strategy = args.length < 4 ? BoundaryExchange.Strategy.COLLECTIVE
                : BoundaryExchange.Strategy.valueOf(args[3].toUpperCase(Locale.ROOT));
        boolean converge = args.length == 5 && "--converge".equals(args[4]);
        if (args.length == 5 && !converge) {
            throw new IllegalArgumentException("Unknown graph option: " + args[4]);
        }
        return new int[] {1, computers, steps, scenario, strategy.ordinal(), converge ? 1 : 0};
    }

    private static void run(int rank, int ranks, int computers, int steps, int scenario,
            BoundaryExchange.Strategy strategy, boolean converge) throws Exception {
        var graph = new ChainPartition(computers, ranks);
        var partition = graph.partition(rank);
        var state = new PartitionState(partition, computers, scenario);
        var exchange = new BoundaryExchange(strategy, partition, ranks);
        int[] changedHere = new int[1];
        int[] changedAnywhere = new int[1];
        int simulatedSteps = 0;
        long propagationStarted = System.nanoTime();
        for (int step = 0; step < steps; step++) {
            changedHere[0] = exchange.step(step, state) ? 1 : 0;
            simulatedSteps++;
            if (converge) {
                MPI.COMM_WORLD.Allreduce(changedHere, 0, changedAnywhere, 0, 1, MPI.INT, MPI.MAX);
                if (changedAnywhere[0] == 0) {
                    break;
                }
            }
        }
        long[] localNanos = {System.nanoTime() - propagationStarted};
        long[] maxNanos = new long[1];
        MPI.COMM_WORLD.Reduce(localNanos, 0, maxNanos, 0, 1, MPI.LONG, MPI.MAX, 0);

        int[] local = state.snapshot();
        int[] count = {Arrays.stream(local).sum()};
        int[] total = new int[1];
        MPI.COMM_WORLD.Reduce(count, 0, total, 0, 1, MPI.INT, MPI.SUM, 0);
        int[] counts = new int[ranks];
        int[] offsets = new int[ranks];
        for (int owner = 0; owner < ranks; owner++) {
            var block = graph.partition(owner);
            counts[owner] = block.size();
            offsets[owner] = block.firstComputer() - 1;
        }
        int[] global = new int[computers];
        MPI.COMM_WORLD.Gatherv(local, 0, local.length, MPI.INT, global, 0, counts, offsets, MPI.INT, 0);
        if (rank == 0) {
            verify(global, total[0], steps, scenario);
            System.out.printf("Graph ranks: %d, computers: %d, steps: %d, scenario: %d%n",
                    ranks, computers, steps, scenario);
            System.out.println("Partition sizes: " + Arrays.toString(counts));
            System.out.println("Boundary exchange: " + strategy.name().toLowerCase(Locale.ROOT));
            System.out.println("Simulated steps: " + simulatedSteps);
            System.out.println("Max rank propagation ns: " + maxNanos[0]);
            System.out.println("Compromised computers: " + total[0]);
            System.out.println("GRAPH PASS: Distributed state matches the sequential chain.");
        }
    }

    private static void verify(int[] global, int total, int steps, int scenario) {
        var reference = NetworkFactory.createChainScenario(global.length, scenario);
        var simulator = new SequentialSimulator(reference);
        for (int step = 0; step < steps; step++) {
            simulator.runStep();
        }
        for (int index = 0; index < global.length; index++) {
            int expected = reference.getComputer(index + 1).isCompromised() ? 1 : 0;
            if (global[index] != expected) {
                throw new AssertionError("Different compromised state at computer " + (index + 1));
            }
        }
        if (total != simulator.getCompromisedCount()) {
            throw new AssertionError("Reduced count disagrees with the sequential reference.");
        }
    }
}
