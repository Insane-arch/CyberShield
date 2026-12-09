package cybershieldmpi;

import cybershield.MpjGraphResult.Exchange;
import java.util.List;
import java.util.Locale;
import mpi.MPI;

/** Holds world size and workload fixed while varying the number of owner ranks. */
public final class BoundaryCostExperiment {
    private static final int COMPUTERS = 96;
    private static final int STEPS = 30;

    private BoundaryCostExperiment() {
    }

    public static void main(String[] args) throws Exception {
        args = MPI.Init(args);
        try {
            measure(Integer.parseInt(args[0]));
        } finally {
            MPI.Finalize();
        }
    }

    private static void measure(int owners) throws Exception {
        int rank = MPI.COMM_WORLD.Rank();
        int world = MPI.COMM_WORLD.Size();
        if (owners < 1 || owners > world) {
            throw new IllegalArgumentException("Owner count must fit the communicator.");
        }
        var layout = new ChainPartition(COMPUTERS, owners);
        int[] lengths = new int[world];
        int[] offsets = new int[world];
        for (int index = 0; index < world; index++) {
            lengths[index] = index < owners ? layout.partition(index).size() : 0;
            offsets[index] = index < owners ? layout.partition(index).firstComputer() - 1 : COMPUTERS;
        }
        var partition = rank < owners ? layout.partition(rank)
                : new ChainPartition.Partition(rank, COMPUTERS + 1, 0, List.of());
        var state = new PartitionState(partition, COMPUTERS, 0);
        var exchange = new BoundaryExchange(Exchange.NONBLOCKING, partition, world);
        MPI.COMM_WORLD.Barrier();
        long started = System.nanoTime();
        for (int step = 1; step <= STEPS; step++) {
            exchange.step(step, state);
        }
        long[] timings = {System.nanoTime() - started, exchange.computationNanos(), exchange.exchangeNanos()};
        long[] maxima = new long[timings.length];
        MPI.COMM_WORLD.Reduce(timings, 0, maxima, 0, maxima.length, MPI.LONG, MPI.MAX, 0);
        long[] calls = new long[5];
        long[] totals = new long[calls.length];
        exchange.recordOperations(calls, 0);
        MPI.COMM_WORLD.Reduce(calls, 0, totals, 0, totals.length, MPI.LONG, MPI.SUM, 0);
        int[] global = new int[COMPUTERS];
        MPI.COMM_WORLD.Gatherv(state.snapshot(), 0, partition.size(), MPI.INT, global, 0, lengths, offsets, MPI.INT, 0);
        if (rank == 0) {
            long expectedSends = 2L * (owners - 1) * STEPS;
            var reference = new SequentialStepReference(COMPUTERS, 0);
            reference.advanceTo(STEPS);
            if (reference.firstMismatch(global) != 0 || totals[2] != expectedSends || totals[3] != expectedSends) {
                throw new AssertionError("Unexpected state or boundary call count.");
            }
            System.out.printf(Locale.ROOT, "CS_BOUNDARY_COST,%d,%d,%d,%d,%d,%d,%d,%d,%d,true%n", world,
                    owners, COMPUTERS, STEPS, owners - 1, expectedSends, maxima[0], maxima[1], maxima[2]);
        }
    }
}
