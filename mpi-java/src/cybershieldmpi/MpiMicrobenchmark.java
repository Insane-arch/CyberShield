package cybershieldmpi;

import java.util.Arrays;
import java.util.Locale;
import mpi.MPI;

/** Bounded local communication experiments with per-trial payload verification. */
public final class MpiMicrobenchmark {
    private enum Operation { COPY }

    private record Configuration(Operation operation, int words, int warmups, int trials) {
        static Configuration parse(String[] args) {
            if (args.length != 4) {
                throw new IllegalArgumentException("Use operation words warmups trials.");
            }
            int words = Integer.parseInt(args[1]);
            int warmups = Integer.parseInt(args[2]);
            int trials = Integer.parseInt(args[3]);
            if (words < 1 || words > 65_536 || warmups < 0 || warmups > 10 || trials < 1 || trials > 100) {
                throw new IllegalArgumentException("Use 1 to 65536 words, 0 to 10 warmups and 1 to 100 trials.");
            }
            return new Configuration(Operation.valueOf(args[0].toUpperCase(Locale.ROOT)), words, warmups, trials);
        }
    }

    private MpiMicrobenchmark() {}

    public static void main(String[] args) throws Exception {
        args = MPI.Init(args);
        try {
            run(Configuration.parse(args));
        } finally {
            MPI.Finalize();
        }
    }

    private static void run(Configuration configuration) throws Exception {
        int rank = MPI.COMM_WORLD.Rank();
        int ranks = MPI.COMM_WORLD.Size();
        int[] send = new int[configuration.words()];
        int[] receive = new int[configuration.words()];
        long[] elapsed = new long[1];
        long[] maximum = new long[1];
        int count = configuration.warmups() + configuration.trials();
        for (int iteration = 0; iteration < count; iteration++) {
            for (int index = 0; index < send.length; index++) {
                send[index] = pattern(rank, iteration, index);
            }
            Arrays.fill(receive, 0);
            MPI.COMM_WORLD.Barrier();
            long started = System.nanoTime();
            switch (configuration.operation()) {
                case COPY -> System.arraycopy(send, 0, receive, 0, send.length);
            }
            elapsed[0] = System.nanoTime() - started;
            verify(receive, rank, iteration);
            MPI.COMM_WORLD.Reduce(elapsed, 0, maximum, 0, 1, MPI.LONG, MPI.MAX, 0);
            if (rank == 0 && iteration >= configuration.warmups()) {
                System.out.printf(Locale.ROOT, "MPI_MICRO_TRIAL,%s,%d,%d,%d,%d%n", configuration.operation(),
                        ranks, send.length, iteration - configuration.warmups() + 1, maximum[0]);
            }
        }
        if (rank == 0) {
            System.out.printf("MPI MICROBENCH PASS: operation=%s ranks=%d words=%d warmups=%d trials=%d%n",
                    configuration.operation(), ranks, configuration.words(), configuration.warmups(),
                    configuration.trials());
        }
    }

    private static int pattern(int rank, int iteration, int index) {
        return 1 + index + rank * 65_537 + iteration * 97;
    }

    private static void verify(int[] received, int expectedSource, int iteration) {
        for (int index = 0; index < received.length; index++) {
            if (received[index] != pattern(expectedSource, iteration, index)) {
                throw new AssertionError("MPI benchmark payload mismatch at word " + index);
            }
        }
    }
}
