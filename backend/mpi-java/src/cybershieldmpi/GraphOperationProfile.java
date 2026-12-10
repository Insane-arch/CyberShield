package cybershieldmpi;

import java.util.Locale;

/** Rank-local counts of successful MPI calls in the graph propagation loop. */
final class GraphOperationProfile {
    enum Operation { ALLREDUCE, SENDRECV, IRECV, ISEND, WAITALL }

    private final long[] counts = new long[Operation.values().length];
    private final long[] nanos = new long[Operation.values().length];

    void record(Operation operation, long start) {
        counts[operation.ordinal()]++;
        nanos[operation.ordinal()] += System.nanoTime() - start;
    }

    long[] counts() {
        return counts.clone();
    }

    long[] nanos() {
        return nanos.clone();
    }

    static String report(long[] totals) {
        return format("MPI APPLICATION CALLS:", totals);
    }

    static String reportTimes(long[] totals) {
        return format("MPI APPLICATION SUM_RANK_NS:", totals);
    }

    private static String format(String label, long[] totals) {
        var result = new StringBuilder(label);
        for (Operation operation : Operation.values()) {
            result.append(' ').append(operation.name().toLowerCase(Locale.ROOT))
                    .append('=').append(totals[operation.ordinal()]);
        }
        return result.toString();
    }
}
