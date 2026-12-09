package cybershield;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Verified graph result and per-rank measurement contract. */
public record MpjGraphResult(int computers, int requestedSteps, int scenario, Exchange exchange,
        boolean converge, int simulatedSteps, int compromised, long sequentialNanos,
        long maxRankPropagationNanos, List<Rank> ranks, int startingStep) {
    private static final String GRAPH = "CS_GRAPH_V1";
    private static final String RESUMED_GRAPH = "CS_GRAPH_V2";
    private static final String RANK = "CS_GRAPH_RANK_V1";
    private static final String TIMED_RANK = "CS_GRAPH_RANK_V2";
    static final String VERIFIED = "GRAPH PASS: Distributed state matches the sequential chain.";
    public static final String STEP_VERIFICATION_PREFIX = "Verified graph snapshots: ";
    public static final String CHECKPOINT_SAVED_PREFIX = "GRAPH CHECKPOINT SAVED at step ";
    public static final String CHECKPOINT_RESTORED_PREFIX = "GRAPH CHECKPOINT RESTORED at step ";
    public static final String CHECKPOINT_STOPPED_PREFIX = "GRAPH STOPPED AFTER CHECKPOINT at step ";

    public enum Exchange { COLLECTIVE, BLOCKING, NONBLOCKING }

    public MpjGraphResult(int computers, int requestedSteps, int scenario, Exchange exchange, boolean converge,
            int simulatedSteps, int compromised, long sequentialNanos, long maxRankPropagationNanos, List<Rank> ranks) {
        this(computers, requestedSteps, scenario, exchange, converge, simulatedSteps, compromised, sequentialNanos,
                maxRankPropagationNanos, ranks, 0);
    }

    public record Rank(int index, int computers, int neighbours, long propagationNanos, long computationNanos,
            long exchangeNanos, long convergenceNanos, long sentPayloads, long payloadBytes, long postingNanos,
            long waitingNanos) {
        public Rank(int index, int computers, int neighbours, long propagationNanos, long computationNanos,
                long exchangeNanos, long convergenceNanos, long sentPayloads, long payloadBytes) {
            this(index, computers, neighbours, propagationNanos, computationNanos, exchangeNanos, convergenceNanos,
                    sentPayloads, payloadBytes, 0, 0);
        }

        public Rank {
            if (index < 0 || computers < 0 || neighbours < 0 || neighbours > 2 || propagationNanos < 0
                    || computationNanos < 0 || exchangeNanos < 0 || convergenceNanos < 0
                    || computationNanos > propagationNanos || exchangeNanos > propagationNanos
                    || convergenceNanos > propagationNanos || sentPayloads < 0 || payloadBytes < 0
                    || postingNanos < 0 || postingNanos > exchangeNanos || waitingNanos < 0
                    || waitingNanos > exchangeNanos - postingNanos) {
                throw new IllegalArgumentException("Invalid graph rank measurement.");
            }
        }

        public String protocolLine() {
            return String.format(Locale.ROOT, "%s %d %d %d %d %d %d %d %d %d %d %d", TIMED_RANK, index, computers,
                    neighbours, propagationNanos, computationNanos, exchangeNanos, convergenceNanos, sentPayloads,
                    payloadBytes, postingNanos, waitingNanos);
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

    public static MpjGraphResult parse(List<String> output) {
        String[] graph = null;
        List<Rank> rankRows = new ArrayList<>();
        for (String line : output) {
            String[] fields = line.split(" ", -1);
            if (GRAPH.equals(fields[0]) || RESUMED_GRAPH.equals(fields[0])) {
                int length = RESUMED_GRAPH.equals(fields[0]) ? 12 : 11;
                if (graph != null || fields.length != length) {
                    throw new IllegalArgumentException("Invalid or duplicate graph summary.");
                }
                graph = fields;
            } else if (RANK.equals(fields[0]) || TIMED_RANK.equals(fields[0])) {
                boolean splitTimings = TIMED_RANK.equals(fields[0]);
                if (fields.length != (splitTimings ? 12 : 10) || rankRows.size() == 12) {
                    throw new IllegalArgumentException("Invalid graph rank rows.");
                }
                rankRows.add(new Rank(integer(fields[1]), integer(fields[2]), integer(fields[3]),
                        number(fields[4]), number(fields[5]), number(fields[6]), number(fields[7]),
                        number(fields[8]), number(fields[9]), splitTimings ? number(fields[10]) : 0,
                        splitTimings ? number(fields[11]) : 0));
            }
        }
        if (graph == null || integer(graph[10]) != rankRows.size() || !output.contains(VERIFIED)
                || (!"0".equals(graph[5]) && !"1".equals(graph[5]))) {
            throw new IllegalArgumentException("Incomplete or unverified graph result.");
        }
        rankRows.sort(Comparator.comparingInt(Rank::index));
        int startingStep = RESUMED_GRAPH.equals(graph[0]) ? integer(graph[11]) : 0;
        return new MpjGraphResult(integer(graph[1]), integer(graph[2]), integer(graph[3]), Exchange.valueOf(graph[4]),
                "1".equals(graph[5]), integer(graph[6]), integer(graph[7]), number(graph[8]), number(graph[9]),
                rankRows, startingStep);
    }

    static boolean requiredOutput(String line) {
        return line.startsWith(GRAPH + " ") || line.startsWith(RESUMED_GRAPH + " ") || line.startsWith(RANK + " ")
                || line.startsWith(TIMED_RANK + " ") || line.equals(VERIFIED) || line.startsWith(STEP_VERIFICATION_PREFIX)
                || line.startsWith(CHECKPOINT_RESTORED_PREFIX) || line.startsWith(CHECKPOINT_STOPPED_PREFIX)
                || MpjRankEvent.isEvent(line);
    }

    private static int integer(String field) {
        return Integer.parseInt(field);
    }

    private static long number(String field) {
        return Long.parseLong(field);
    }
}
