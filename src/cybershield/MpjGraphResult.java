package cybershield;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/** Verified graph result and per-rank measurement contract. */
public record MpjGraphResult(int computers, int requestedSteps, int scenario, Exchange exchange,
        boolean converge, int simulatedSteps, int compromised, long sequentialNanos,
        long maxRankPropagationNanos, List<Rank> ranks, int startingStep) {
    private static final String GRAPH = "CS_GRAPH_V1";
    private static final String RESUMED_GRAPH = "CS_GRAPH_V2";
    private static final String RANK = "CS_GRAPH_RANK_V1";
    private static final String TIMED_RANK = "CS_GRAPH_RANK_V2";
    private static final String COUNTED_RANK = "CS_GRAPH_RANK_V3";
    static final String VERIFIED = "GRAPH PASS: Distributed state matches the sequential chain.";
    public static final String STEP_VERIFICATION_PREFIX = "Verified graph snapshots: ";
    public static final String CHECKPOINT_SAVED_PREFIX = "GRAPH CHECKPOINT SAVED at step ";
    public static final String CHECKPOINT_RESTORED_PREFIX = "GRAPH CHECKPOINT RESTORED at step ";
    public static final String CHECKPOINT_STOPPED_PREFIX = "GRAPH STOPPED AFTER CHECKPOINT at step ";

    public enum Exchange { COLLECTIVE, BLOCKING, NONBLOCKING }

    public record Operations(int allgather, int sendrecv, int irecv, int isend, int waitall, int convergence) {
        public Operations {
            if (allgather < 0 || sendrecv < 0 || irecv < 0 || isend < 0 || waitall < 0 || convergence < 0) {
                throw new IllegalArgumentException("Invalid MPI operation counts.");
            }
        }

        String format(String delimiter) {
            return String.join(delimiter, Integer.toString(allgather), Integer.toString(sendrecv), Integer.toString(irecv),
                    Integer.toString(isend), Integer.toString(waitall), Integer.toString(convergence));
        }
    }

    public MpjGraphResult(int computers, int requestedSteps, int scenario, Exchange exchange, boolean converge,
            int simulatedSteps, int compromised, long sequentialNanos, long maxRankPropagationNanos, List<Rank> ranks) {
        this(computers, requestedSteps, scenario, exchange, converge, simulatedSteps, compromised, sequentialNanos,
                maxRankPropagationNanos, ranks, 0);
    }

    /** Payload bytes count application integers contributed by this rank to its exchange API calls. */
    public record Rank(int index, int computers, int neighbours, long propagationNanos, long computationNanos,
            long exchangeNanos, long convergenceNanos, long sentPayloads, long payloadBytes, long postingNanos,
            long waitingNanos, Optional<Operations> operations) {
        public Rank(int index, int computers, int neighbours, long propagationNanos, long computationNanos,
                long exchangeNanos, long convergenceNanos, long sentPayloads, long payloadBytes, long postingNanos,
                long waitingNanos) {
            this(index, computers, neighbours, propagationNanos, computationNanos, exchangeNanos, convergenceNanos,
                    sentPayloads, payloadBytes, postingNanos, waitingNanos, Optional.empty());
        }

        public Rank(int index, int computers, int neighbours, long propagationNanos, long computationNanos,
                long exchangeNanos, long convergenceNanos, long sentPayloads, long payloadBytes) {
            this(index, computers, neighbours, propagationNanos, computationNanos, exchangeNanos, convergenceNanos,
                    sentPayloads, payloadBytes, 0, 0);
        }

        public Rank {
            Objects.requireNonNull(operations, "operations");
            if (index < 0 || computers < 0 || neighbours < 0 || neighbours > 2 || propagationNanos < 0
                    || computationNanos < 0 || exchangeNanos < 0 || convergenceNanos < 0
                    || computationNanos > propagationNanos || exchangeNanos > propagationNanos - computationNanos
                    || convergenceNanos > propagationNanos - computationNanos - exchangeNanos
                    || sentPayloads < 0 || payloadBytes < 0
                    || postingNanos < 0 || postingNanos > exchangeNanos || waitingNanos < 0
                    || waitingNanos > exchangeNanos - postingNanos) {
                throw new IllegalArgumentException("Invalid graph rank measurement.");
            }
        }

        public String protocolLine() {
            String line = String.format(Locale.ROOT, "%s %d %d %d %d %d %d %d %d %d %d %d",
                    operations.isPresent() ? COUNTED_RANK : TIMED_RANK, index, computers,
                    neighbours, propagationNanos, computationNanos, exchangeNanos, convergenceNanos, sentPayloads,
                    payloadBytes, postingNanos, waitingNanos);
            return operations.map(counts -> line + " " + counts.format(" ")).orElse(line);
        }

        public OptionalDouble computationFraction() {
            return propagationNanos == 0 ? OptionalDouble.empty()
                    : OptionalDouble.of((double) computationNanos / propagationNanos);
        }
    }

    public MpjGraphResult {
        var task = new DistributedBatch.Task(computers, requestedSteps, scenario);
        ranks = List.copyOf(ranks);
        if (exchange == null || ranks.isEmpty() || ranks.size() > 12 || startingStep < 0 || simulatedSteps < startingStep
                || simulatedSteps > requestedSteps || (requestedSteps > 0 && simulatedSteps == 0)
                || (!converge && simulatedSteps != requestedSteps) || compromised != task.expectedTotal()
                || sequentialNanos < 0 || maxRankPropagationNanos < 0) {
            throw new IllegalArgumentException("Invalid graph execution summary.");
        }
        int active = Math.min(ranks.size(), computers);
        long maximum = 0;
        for (int index = 0; index < ranks.size(); index++) {
            Rank rank = ranks.get(index);
            int size = computers / ranks.size() + (index < computers % ranks.size() ? 1 : 0);
            int neighbours = index >= active ? 0 : (index > 0 ? 1 : 0) + (index + 1 < active ? 1 : 0);
            long payloads = (exchange == Exchange.COLLECTIVE ? 1L : neighbours) * (simulatedSteps - startingStep);
            long bytes = payloads * (exchange == Exchange.COLLECTIVE ? 3 : 2) * Integer.BYTES;
            if (rank.index() != index || rank.computers() != size || rank.neighbours() != neighbours
                    || rank.sentPayloads() != payloads || rank.payloadBytes() != bytes
                    || (!converge && rank.convergenceNanos() != 0)) {
                throw new IllegalArgumentException("Graph partition or payload accounting mismatch at rank " + index);
            }
            if (rank.operations().isPresent()) {
                int steps = simulatedSteps - startingStep;
                int messages = steps * neighbours;
                int reductions = converge ? steps : 0;
                var expected = switch (exchange) {
                    case COLLECTIVE -> new Operations(steps, 0, 0, 0, 0, reductions);
                    case BLOCKING -> new Operations(0, messages, 0, 0, 0, reductions);
                    case NONBLOCKING -> new Operations(0, 0, messages, messages, neighbours == 0 ? 0 : steps, reductions);
                };
                if (!rank.operations().orElseThrow().equals(expected)) {
                    throw new IllegalArgumentException("Unexpected MPI operation counts at rank " + index + ".");
                }
            }
            maximum = Math.max(maximum, rank.propagationNanos());
        }
        if (maximum != maxRankPropagationNanos) {
            throw new IllegalArgumentException("Graph propagation summary disagrees with rank measurements.");
        }
    }

    public String protocolLine() {
        String line = String.format(Locale.ROOT, "%s %d %d %d %s %d %d %d %d %d %d",
                startingStep == 0 ? GRAPH : RESUMED_GRAPH, computers, requestedSteps,
                scenario, exchange, converge ? 1 : 0, simulatedSteps, compromised, sequentialNanos,
                maxRankPropagationNanos, ranks.size());
        return startingStep == 0 ? line : line + " " + startingStep;
    }

    public int executedSteps() {
        return simulatedSteps - startingStep;
    }

    public int boundaryEdges() {
        return Math.min(ranks.size(), computers) - 1;
    }

    public double activePartitionFraction() {
        return (double) Math.min(ranks.size(), computers) / ranks.size();
    }

    public OptionalDouble computationOccupancy() {
        return maxRankPropagationNanos == 0 ? OptionalDouble.empty()
                : OptionalDouble.of(ranks.stream().mapToDouble(Rank::computationNanos).sum()
                        / ((double) ranks.size() * maxRankPropagationNanos));
    }

    public static MpjGraphResult parse(List<String> output) {
        String[] graph = null;
        String rankVersion = null;
        boolean verified = false;
        List<Rank> rankRows = new ArrayList<>();
        for (String line : output) {
            if (VERIFIED.equals(line)) {
                if (verified) {
                    throw new IllegalArgumentException("Duplicate graph verification marker.");
                }
                verified = true;
            }
            String[] fields = line.split(" ", -1);
            if (GRAPH.equals(fields[0]) || RESUMED_GRAPH.equals(fields[0])) {
                int length = RESUMED_GRAPH.equals(fields[0]) ? 12 : 11;
                if (graph != null || fields.length != length) {
                    throw new IllegalArgumentException("Invalid or duplicate graph summary.");
                }
                graph = fields;
            } else if (RANK.equals(fields[0]) || TIMED_RANK.equals(fields[0]) || COUNTED_RANK.equals(fields[0])) {
                boolean counted = COUNTED_RANK.equals(fields[0]);
                boolean splitTimings = counted || TIMED_RANK.equals(fields[0]);
                if (fields.length != (counted ? 18 : splitTimings ? 12 : 10) || rankRows.size() == 12
                        || (rankVersion != null && !rankVersion.equals(fields[0]))) {
                    throw new IllegalArgumentException("Invalid graph rank rows.");
                }
                rankVersion = fields[0];
                Optional<Operations> operations = counted
                        ? Optional.of(new Operations(integer(fields[12]), integer(fields[13]), integer(fields[14]),
                                integer(fields[15]), integer(fields[16]), integer(fields[17])))
                        : Optional.empty();
                rankRows.add(new Rank(integer(fields[1]), integer(fields[2]), integer(fields[3]),
                        number(fields[4]), number(fields[5]), number(fields[6]), number(fields[7]),
                        number(fields[8]), number(fields[9]), splitTimings ? number(fields[10]) : 0,
                        splitTimings ? number(fields[11]) : 0, operations));
            } else if (isGraphRecord(fields[0])) {
                throw new IllegalArgumentException("Unsupported graph record version.");
            }
        }
        if (graph == null || integer(graph[10]) != rankRows.size() || !verified
                || (!"0".equals(graph[5]) && !"1".equals(graph[5]))) {
            throw new IllegalArgumentException("Incomplete or unverified graph result.");
        }
        rankRows.sort(Comparator.comparingInt(Rank::index));
        int startingStep = RESUMED_GRAPH.equals(graph[0]) ? integer(graph[11]) : 0;
        if (RESUMED_GRAPH.equals(graph[0]) && startingStep == 0) {
            throw new IllegalArgumentException("Resumed graph results require a positive starting step.");
        }
        return new MpjGraphResult(integer(graph[1]), integer(graph[2]), integer(graph[3]), Exchange.valueOf(graph[4]),
                "1".equals(graph[5]), integer(graph[6]), integer(graph[7]), number(graph[8]), number(graph[9]),
                rankRows, startingStep);
    }

    static boolean requiredOutput(String line) {
        return isGraphRecord(line) || line.equals(VERIFIED) || line.startsWith(STEP_VERIFICATION_PREFIX)
                || line.startsWith(CHECKPOINT_RESTORED_PREFIX) || line.startsWith(CHECKPOINT_STOPPED_PREFIX)
                || MpjRankEvent.isEvent(line);
    }

    private static boolean isGraphRecord(String line) {
        return line.startsWith("CS_GRAPH_V") || line.startsWith("CS_GRAPH_RANK_V");
    }

    private static int integer(String field) {
        return Integer.parseInt(unsigned(field));
    }

    private static long number(String field) {
        return Long.parseLong(unsigned(field));
    }

    private static String unsigned(String field) {
        if (!field.matches("0|[1-9][0-9]{0,18}")) {
            throw new IllegalArgumentException("Noncanonical number in graph record.");
        }
        return field;
    }
}
