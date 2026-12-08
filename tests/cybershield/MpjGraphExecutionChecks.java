package cybershield;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public final class MpjGraphExecutionChecks {
    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) throws Exception {
        var environment = MpjBatchExecution.Environment.discover(Path.of(args[0]));
        var config = new MpjGraphExecution.Configuration(environment, 5, 3, 10, 0,
                MpjGraphResult.Exchange.NONBLOCKING, true, Duration.ofSeconds(30));
        var streamed = new ArrayList<String>();
        var run = MpjGraphExecution.run(config, streamed::add);
        check(streamed.equals(run.output()) && run.processElapsed().toNanos() > 0, "Graph output or timing lost");
        var result = run.result();
        check(result.compromised() == 3 && result.simulatedSteps() == 3 && result.boundaryEdges() == 2,
                "Incorrect graph result or convergence");
        check(result.ranks().stream().map(MpjGraphResult.Rank::computers).toList().equals(List.of(1, 1, 1, 0, 0)),
                "Incorrect rank partitions");
        check(result.ranks().stream().mapToLong(MpjGraphResult.Rank::sentPayloads).sum() == 12
                && result.ranks().stream().mapToLong(MpjGraphResult.Rank::payloadBytes).sum() == 96
                && result.ranks().getLast().exchangeNanos() == 0, "Incorrect neighbour accounting");
        List<String> protocolLines = new ArrayList<>(List.of(result.protocolLine(), MpjGraphResult.VERIFIED));
        result.ranks().forEach(rank -> protocolLines.add(rank.protocolLine()));
        check(MpjGraphResult.parse(protocolLines).equals(result), "Graph contract did not round trip");
        protocolLines.set(protocolLines.size() - 1, result.ranks().getFirst().protocolLine());
        try {
            MpjGraphResult.parse(protocolLines);
            throw new AssertionError("Duplicate graph rank accepted");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains("partition"), "Wrong graph rank validation error");
        }
        var shortDeadline = new MpjGraphExecution.Configuration(environment, 5, 3, 10, 0,
                MpjGraphResult.Exchange.BLOCKING, false, Duration.ofNanos(1));
        try {
            MpjGraphExecution.run(shortDeadline, line -> {});
            throw new AssertionError("MPJ graph did not honor process timeout");
        } catch (IOException expected) {
            check(expected.getMessage().contains("timeout"), "Wrong graph timeout error");
        }
        System.out.println("PASS: Verified MPJ graph adapter, per-rank contract, idle ranks and deadline");
    }
}
