package cybershieldmpi;

import java.util.Locale;

/** Rank-local counts of successful MPI calls in the graph propagation loop. */
final class GraphOperationProfile {
    enum Operation { ALLREDUCE, SENDRECV, IRECV, ISEND, WAITALL }

    private final long[] counts = new long[Operation.values().length];

    void record(Operation operation) {
        counts[operation.ordinal()]++;
    }

    long[] counts() {
        return counts.clone();
    }

    static String report(long[] totals) {
        var result = new StringBuilder("MPI APPLICATION CALLS:");
        for (Operation operation : Operation.values()) {
            result.append(' ').append(operation.name().toLowerCase(Locale.ROOT))
                    .append('=').append(totals[operation.ordinal()]);
        }
        return result.toString();
    }
}
