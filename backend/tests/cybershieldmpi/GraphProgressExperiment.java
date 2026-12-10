package cybershieldmpi;

import mpi.MPI;

/** Compares the first completion query with and without intervening computation. */
public final class GraphProgressExperiment {
    private static final int WORDS = 32_768;
    private static final int WORK = 750_000;
    private static final int TAG = 712;

    private GraphProgressExperiment() {}

    public static void main(String[] args) throws Exception {
        MPI.Init(args);
        try {
            if (MPI.COMM_WORLD.Size() != 2) {
                throw new IllegalArgumentException("Progress experiment requires two local ranks.");
            }
            int rank = MPI.COMM_WORLD.Rank();
            int[] buffer = new int[WORDS];
            if (rank == 1) {
                for (int index = 0; index < WORDS; index++) {
                    buffer[index] = index + 73;
                }
            }
            for (int trial = 0; trial <= 6; trial++) {
                measure(rank, buffer, trial, false);
                measure(rank, buffer, trial, true);
            }
            if (rank == 0) {
                System.out.println("PROGRESS MPI PASS");
            }
        } finally {
            MPI.Finalize();
        }
    }

    private static void measure(int rank, int[] buffer, int trial, boolean computeFirst) throws Exception {
        var receive = rank == 0 ? MPI.COMM_WORLD.Irecv(buffer, 0, WORDS, MPI.INT, 1, TAG) : null;
        MPI.COMM_WORLD.Barrier();
        if (rank == 1) {
            MPI.COMM_WORLD.Isend(buffer, 0, WORDS, MPI.INT, 0, TAG).Wait();
        } else {
            long checksum = 0;
            long computingNanos = 0;
            if (computeFirst) {
                long started = System.nanoTime();
                for (int index = 0; index < WORK; index++) {
                    checksum = Long.rotateLeft(checksum ^ index, 7) + 73;
                }
                computingNanos = System.nanoTime() - started;
            }
            long started = System.nanoTime();
            var status = receive.Test();
            long testingNanos = System.nanoTime() - started;
            boolean complete = status != null;
            long waitingNanos = 0;
            if (!complete) {
                started = System.nanoTime();
                status = receive.Wait();
                waitingNanos = System.nanoTime() - started;
            }
            if (status.Get_count(MPI.INT) != WORDS) {
                throw new AssertionError("Progress experiment received the wrong element count.");
            }
            for (int index = 0; index < WORDS; index++) {
                if (buffer[index] != index + 73) {
                    throw new AssertionError("Progress experiment received corrupted data.");
                }
            }
            java.util.Arrays.fill(buffer, 0);
            if (trial > 0) {
                System.out.printf("PROGRESS_TRIAL,%d,%s,%d,%d,%d,%d,%b,%d%n", trial,
                        computeFirst ? "compute-first" : "immediate", WORDS, computingNanos, testingNanos,
                        waitingNanos, complete, checksum);
            }
        }
        MPI.COMM_WORLD.Barrier();
    }
}
