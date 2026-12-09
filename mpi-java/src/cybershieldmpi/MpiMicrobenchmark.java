package cybershieldmpi;

import java.util.Arrays;
import java.util.Locale;
import mpi.MPI;

/** Bounded local communication experiments with per-trial payload verification. */
public final class MpiMicrobenchmark {
    record Latency(long minimumNanos, double medianNanos, long p95Nanos, long maximumNanos, double meanNanos) {
    }
    private enum Operation {
        COPY, PING_PONG, NONBLOCKING_PING_PONG, BANDWIDTH, BROADCAST, SCATTER, GATHER, REDUCE, ALLREDUCE, BARRIER
    }
    private static final int OUTBOUND_TAG = 721;
    private static final int RETURN_TAG = 722;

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
            var operation = Operation.valueOf(args[0].toUpperCase(Locale.ROOT));
            if (operation == Operation.BARRIER && words != 1) {
                throw new IllegalArgumentException("Barrier accepts exactly one control word per rank.");
            }
            return new Configuration(operation, words, warmups, trials);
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
        if (ranks < 1 || ranks > 12) {
            throw new IllegalArgumentException("Use 1 to 12 local ranks.");
        }
        if ((configuration.operation() == Operation.PING_PONG
                || configuration.operation() == Operation.NONBLOCKING_PING_PONG
                || configuration.operation() == Operation.BANDWIDTH)
                && ranks != 2) {
            throw new IllegalArgumentException("Point-to-point experiments require two ranks.");
        }
        int[] send = new int[configuration.words()];
        int[] receive = new int[configuration.words()];
        boolean scatter = configuration.operation() == Operation.SCATTER;
        boolean gather = configuration.operation() == Operation.GATHER;
        int[] collective = new int[scatter || gather ? configuration.words() * ranks : 0];
        long[] elapsed = new long[1];
        long[] maximum = new long[1];
        int count = configuration.warmups() + configuration.trials();
        long[] samples = rank == 0 ? new long[configuration.trials()] : new long[0];
        for (int iteration = 0; iteration < count; iteration++) {
            for (int index = 0; index < send.length; index++) {
                send[index] = pattern(rank, iteration, index);
            }
            Arrays.fill(receive, 0);
            if (configuration.operation() == Operation.BROADCAST && rank == 0) {
                System.arraycopy(send, 0, receive, 0, send.length);
            }
            if (scatter && rank == 0) {
                for (int owner = 0; owner < ranks; owner++) {
                    for (int index = 0; index < send.length; index++) {
                        collective[owner * send.length + index] = pattern(owner, iteration, index);
                    }
                }
            }
            if (gather && rank == 0) {
                Arrays.fill(collective, 0);
            }
            MPI.COMM_WORLD.Barrier();
            long started = System.nanoTime();
            switch (configuration.operation()) {
                case COPY -> System.arraycopy(send, 0, receive, 0, send.length);
                case PING_PONG -> pingPong(send, receive, rank);
                case NONBLOCKING_PING_PONG -> nonblockingPingPong(send, receive, rank);
                case BANDWIDTH -> transfer(send, receive, rank);
                case BROADCAST -> MPI.COMM_WORLD.Bcast(receive, 0, receive.length, MPI.INT, 0);
                case SCATTER -> MPI.COMM_WORLD.Scatter(collective, 0, send.length, MPI.INT,
                        receive, 0, receive.length, MPI.INT, 0);
                case GATHER -> MPI.COMM_WORLD.Gather(send, 0, send.length, MPI.INT,
                        collective, 0, receive.length, MPI.INT, 0);
                case REDUCE -> MPI.COMM_WORLD.Reduce(send, 0, receive, 0, receive.length, MPI.INT, MPI.SUM, 0);
                case ALLREDUCE -> MPI.COMM_WORLD.Allreduce(send, 0, receive, 0, receive.length, MPI.INT, MPI.SUM);
                case BARRIER -> MPI.COMM_WORLD.Barrier();
            }
            elapsed[0] = System.nanoTime() - started;
            if (configuration.operation() == Operation.BARRIER) {
                MPI.COMM_WORLD.Allreduce(send, 0, receive, 0, 1, MPI.INT, MPI.SUM);
                verifyReduction(receive, ranks, iteration);
            } else if (gather) {
                if (rank == 0) {
                    for (int source = 0; source < ranks; source++) {
                        verify(collective, source * send.length, send.length, source, iteration);
                    }
                }
            } else if (configuration.operation() == Operation.REDUCE || configuration.operation() == Operation.ALLREDUCE) {
                if (rank == 0 || configuration.operation() == Operation.ALLREDUCE) {
                    verifyReduction(receive, ranks, iteration);
                }
            } else if (configuration.operation() != Operation.BANDWIDTH || rank == 1) {
                verify(receive, 0, receive.length, configuration.operation() == Operation.COPY || scatter ? rank : 0,
                        iteration);
            }
            MPI.COMM_WORLD.Reduce(elapsed, 0, maximum, 0, 1, MPI.LONG, MPI.MAX, 0);
            if (rank == 0 && iteration >= configuration.warmups()) {
                samples[iteration - configuration.warmups()] = maximum[0];
                System.out.printf(Locale.ROOT, "MPI_MICRO_TRIAL,%s,%d,%d,%d,%d%n", configuration.operation(),
                        ranks, send.length, iteration - configuration.warmups() + 1, maximum[0]);
            }
        }
        if (rank == 0) {
            var latency = summarize(samples);
            String bandwidth = configuration.operation() == Operation.BANDWIDTH
                    ? effectiveMiBPerSecond(configuration.words(), latency.meanNanos()).stream()
                            .mapToObj(Double::toString).findFirst().orElse("unavailable")
                    : "unavailable";
            System.out.printf(Locale.ROOT, "MPI MICROBENCH STATS: min_ns=%d median_ns=%.1f p95_ns=%d max_ns=%d "
                    + "mean_ns=%.1f effective_mib_s=%s%n", latency.minimumNanos(), latency.medianNanos(),
                    latency.p95Nanos(), latency.maximumNanos(), latency.meanNanos(), bandwidth);
            System.out.printf("MPI MICROBENCH PASS: operation=%s ranks=%d words=%d warmups=%d trials=%d%n",
                    configuration.operation(), ranks, configuration.words(), configuration.warmups(),
                    configuration.trials());
        }
    }

    static Latency summarize(long[] samples) {
        if (samples.length == 0 || Arrays.stream(samples).anyMatch(sample -> sample < 0)) {
            throw new IllegalArgumentException("Supply nonnegative benchmark samples.");
        }
        long[] sorted = samples.clone();
        Arrays.sort(sorted);
        double median = sorted[sorted.length / 2];
        if (sorted.length % 2 == 0) {
            median = 0.5 * sorted[sorted.length / 2 - 1] + 0.5 * median;
        }
        int p95Index = (int) Math.ceil(sorted.length * 0.95) - 1;
        return new Latency(sorted[0], median, sorted[p95Index], sorted[sorted.length - 1],
                Arrays.stream(sorted).mapToDouble(value -> value).average().orElseThrow());
    }

    static java.util.OptionalDouble effectiveMiBPerSecond(int words, double elapsedNanos) {
        if (words < 1 || !Double.isFinite(elapsedNanos) || elapsedNanos <= 0) {
            return java.util.OptionalDouble.empty();
        }
        double rate = (double) words * Integer.BYTES * 1e9 / (1024 * 1024 * elapsedNanos);
        return Double.isFinite(rate) ? java.util.OptionalDouble.of(rate) : java.util.OptionalDouble.empty();
    }

    private static void verifyReduction(int[] received, int ranks, int iteration) {
        int rankContribution = 65_537 * ranks * (ranks - 1) / 2;
        for (int index = 0; index < received.length; index++) {
            if (received[index] != ranks * pattern(0, iteration, index) + rankContribution) {
                throw new AssertionError("MPI reduction mismatch at word " + index);
            }
        }
    }

    private static void pingPong(int[] send, int[] receive, int rank) throws mpi.MPIException {
        if (rank == 0) {
            MPI.COMM_WORLD.Send(send, 0, send.length, MPI.INT, 1, OUTBOUND_TAG);
            MPI.COMM_WORLD.Recv(receive, 0, receive.length, MPI.INT, 1, RETURN_TAG);
        } else {
            MPI.COMM_WORLD.Recv(receive, 0, receive.length, MPI.INT, 0, OUTBOUND_TAG);
            MPI.COMM_WORLD.Send(receive, 0, receive.length, MPI.INT, 0, RETURN_TAG);
        }
    }

    private static void transfer(int[] send, int[] receive, int rank) throws mpi.MPIException {
        if (rank == 0) {
            MPI.COMM_WORLD.Send(send, 0, send.length, MPI.INT, 1, OUTBOUND_TAG);
        } else {
            MPI.COMM_WORLD.Recv(receive, 0, receive.length, MPI.INT, 0, OUTBOUND_TAG);
        }
    }

    private static void nonblockingPingPong(int[] send, int[] receive, int rank) throws mpi.MPIException {
        if (rank == 0) {
            var incoming = MPI.COMM_WORLD.Irecv(receive, 0, receive.length, MPI.INT, 1, RETURN_TAG);
            var outgoing = MPI.COMM_WORLD.Isend(send, 0, send.length, MPI.INT, 1, OUTBOUND_TAG);
            mpi.Request.Waitall(new mpi.Request[] {incoming, outgoing});
        } else {
            MPI.COMM_WORLD.Irecv(receive, 0, receive.length, MPI.INT, 0, OUTBOUND_TAG).Wait();
            MPI.COMM_WORLD.Isend(receive, 0, receive.length, MPI.INT, 0, RETURN_TAG).Wait();
        }
    }

    private static int pattern(int rank, int iteration, int index) {
        return 1 + index + rank * 65_537 + iteration * 97;
    }

    private static void verify(int[] received, int offset, int length, int expectedSource, int iteration) {
        for (int index = 0; index < length; index++) {
            if (received[offset + index] != pattern(expectedSource, iteration, index)) {
                throw new AssertionError("MPI benchmark payload mismatch at word " + index);
            }
        }
    }
}
