package cybershield;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public final class MpjOutputChecks {
    public static void main(String[] args) throws Exception {
        var observed = new ArrayList<String>();
        var limits = new MpjOutputLimits(2, 6, 256);
        var input = new ByteArrayInputStream(("old\r\n" + "x".repeat(9000) + "\nlast\né")
                .getBytes(StandardCharsets.UTF_8));
        var retained = MpjOutput.collect(input, limits, observed::add);
        check(retained.lines().equals(List.of("last", "é")), "The byte-limited window retained the wrong lines");
        check(retained.stats().equals(new MpjOutputStats(2, 9003, 1)), "Wrong dropped or truncated diagnostic accounting");
        check(observed.equals(List.of("old", "x".repeat(256), "last", "é")),
                "The line reader did not bound a long line or preserve UTF-8 and line edges");
        var required = new ByteArrayInputStream(("CS_GRAPH_RANK_V1 sample\n"
                + MpjGraphResult.CHECKPOINT_SAVED_PREFIX + "1\nignored\n"
                + MpjGraphResult.CHECKPOINT_SAVED_PREFIX + "2\nCaused by: fixture\n")
                .getBytes(StandardCharsets.UTF_8));
        check(MpjOutput.collect(required, new MpjOutputLimits(0, 0, 256), line -> {}).lines()
                .equals(List.of("CS_GRAPH_RANK_V1 sample", MpjGraphResult.CHECKPOINT_SAVED_PREFIX + "2",
                        "Caused by: fixture")), "Required records were evicted or checkpoint records were not coalesced");
        verifyNewlineFormats();
        verifyMultibyteBoundary();
        verifyEmptySubprocess();
        verifySubprocess();
        verifyObserverFailure();
        verifySlowObserver();
        verifyLaunchDiagnostics();
        verifyRankFailureDiagnostics();
        verifyRankBounds();
        verifyTimeoutBounds();
        System.out.println("PASS: MPJ output retention line, byte and single-line limits.");
    }

    private static void verifyRankBounds() {
        var timeout = Duration.ofSeconds(1);
        MpjProcess.validateLimits(1, timeout);
        MpjProcess.validateLimits(12, timeout);
        for (int ranks : new int[] {0, 13}) {
            try {
                MpjProcess.validateLimits(ranks, timeout);
                throw new AssertionError("Accepted out-of-range MPI ranks: " + ranks);
            } catch (IllegalArgumentException expected) {
                check(expected.getMessage().contains("between 1 and 12"), "Wrong MPI rank diagnostic.");
            }
        }
    }

    private static void verifyTimeoutBounds() {
        for (Duration timeout : List.of(Duration.ZERO, Duration.ofNanos(-1))) {
            try {
                MpjProcess.validateLimits(1, timeout);
                throw new AssertionError("Accepted a nonpositive MPI timeout: " + timeout);
            } catch (IllegalArgumentException expected) {
                check(expected.getMessage().contains("positive MPJ timeout"), "Wrong MPI timeout diagnostic.");
            }
        }
    }

    private static void verifyRankFailureDiagnostics() throws Exception {
        String diagnostic = "Exception in thread \"rank-1\" java.lang.IllegalStateException: fixture rank failed";
        var launch = MpjProcess.execute(fixtureProcess("rank-failure"), Duration.ofSeconds(5), "rank-fixture",
                new MpjOutputLimits(0, 0, 256), ignored -> {});
        check(launch.output().equals(List.of(diagnostic)) && MpjProcess.rankFailed(launch.output()),
                "An MPJ rank error was lost when launcher exit status was zero.");
        String event = new MpjRankEvent(1, MpjRankEvent.Phase.FAILED, 4).protocolLine();
        launch = MpjProcess.execute(fixtureProcess("rank-event-failure"), Duration.ofSeconds(5), "rank-event-fixture",
                new MpjOutputLimits(0, 0, 256), ignored -> {});
        check(launch.output().equals(List.of(event)) && MpjProcess.rankFailed(launch.output()),
                "An explicit rank failure event must fail a launch even without a Java exception.");
    }

    private static void verifyLaunchDiagnostics() throws Exception {
        try {
            MpjProcess.execute(fixtureProcess("exit-failure"), Duration.ofSeconds(5), "exit-fixture",
                    MpjOutputLimits.DEFAULT, line -> {});
            throw new AssertionError("An unsuccessful launcher reported success");
        } catch (MpjExecutionException failure) {
            check(failure.reason() == MpjExecutionException.Reason.EXIT_FAILURE
                    && failure.program().equals("exit-fixture") && failure.exitCode().orElseThrow() == 7
                    && failure.output().contains("Fixture exited with an error"), "Incomplete exit diagnostics");
        }
    }

    private static void verifySlowObserver() throws Exception {
        var interrupted = new java.util.concurrent.CountDownLatch(1);
        var calls = new AtomicInteger();
        var run = MpjProcess.execute(fixtureProcess(), Duration.ofSeconds(3), "slow-observer",
                new MpjOutputLimits(0, 0, 256), line -> {
                    calls.incrementAndGet();
                    try {
                        Thread.sleep(10_000);
                    } catch (InterruptedException expected) {
                        interrupted.countDown();
                        Thread.currentThread().interrupt();
                    }
                });
        check(MpjGraphResult.parse(run.output()).compromised() == 1 && run.outputStats().observerStalled()
                && run.outputStats().observerDroppedLines() > 0 && calls.get() == 1,
                "The slow observer blocked verification or did not report backpressure");
        check(interrupted.await(1, java.util.concurrent.TimeUnit.SECONDS), "Slow observer was left waiting");
    }

    private static void verifyObserverFailure() throws Exception {
        var calls = new AtomicInteger();
        var original = new IllegalStateException("fixture observer failure");
        try {
            MpjProcess.execute(fixtureProcess(), Duration.ofSeconds(10), "observer-failure",
                    MpjOutputLimits.DEFAULT, line -> {
                        calls.incrementAndGet();
                        throw original;
                    });
            throw new AssertionError("Observer exception was lost");
        } catch (MpjExecutionException failure) {
            check(failure.reason() == MpjExecutionException.Reason.OBSERVER_FAILURE
                    && failure.getCause() == original && calls.get() == 1,
                    "Launcher did not drain the process after the first observer failure");
        }
    }

    private static void verifyNewlineFormats() throws Exception {
        var observed = new ArrayList<String>();
        var input = new ByteArrayInputStream("first\rsecond\r\n\nthird\rfourth".getBytes(StandardCharsets.UTF_8));
        var capture = MpjOutput.collect(input, new MpjOutputLimits(2, 64, 256), observed::add);
        check(observed.equals(List.of("first", "second", "", "third", "fourth")),
                "Mixed line endings merged lines or invented an empty line.");
        check(capture.lines().equals(List.of("third", "fourth"))
                && capture.stats().equals(new MpjOutputStats(3, 11, 0)),
                "Line endings were charged to the retention budget.");
    }

    private static void verifyMultibyteBoundary() throws Exception {
        String prefix = "x".repeat(254) + "\u00e9";
        var input = new ByteArrayInputStream((prefix + "\u03a9\n").getBytes(StandardCharsets.UTF_8));
        var capture = MpjOutput.collect(input, new MpjOutputLimits(1, 256, 256), ignored -> {});
        check(capture.lines().equals(List.of(prefix)) && capture.stats().equals(new MpjOutputStats(0, 2, 1)),
                "The byte budget altered a complete UTF-8 character at the line boundary.");

        String truncated = "x".repeat(255);
        input = new ByteArrayInputStream((truncated + "\u00e9\n").getBytes(StandardCharsets.UTF_8));
        capture = MpjOutput.collect(input, new MpjOutputLimits(1, 256, 256), ignored -> {});
        check(capture.lines().equals(List.of(truncated)) && capture.stats().equals(new MpjOutputStats(0, 2, 1)),
                "A partial UTF-8 character changed the diagnostic text or byte totals.");
    }

    private static void verifyEmptySubprocess() throws Exception {
        var run = MpjProcess.execute(fixtureProcess("empty"), Duration.ofSeconds(5), "empty-output",
                MpjOutputLimits.DEFAULT, line -> { throw new AssertionError("Unexpected output: " + line); });
        check(run.output().isEmpty() && run.outputStats().equals(MpjOutputStats.NONE),
                "Empty output changed retention statistics.");
    }

    private static void verifySubprocess() throws Exception {
        var run = MpjProcess.execute(fixtureProcess(), Duration.ofSeconds(10), "output-fixture",
                new MpjOutputLimits(3, 64, 256), line -> {});
        check(MpjGraphResult.parse(run.output()).compromised() == 1,
                "High process output evicted the verified graph records");
        check(run.output().size() == 4 && run.output().contains(noise(2047)),
                "Retained more than the latest bounded diagnostic line");
        long expectedBytes = 97_000;
        for (int index = 0; index < 2047; index++) {
            expectedBytes += noise(index).length();
        }
        check(run.outputStats().droppedLines() == 2048 && run.outputStats().droppedBytes() == expectedBytes
                && run.outputStats().truncatedLines() == 1,
                "Subprocess output dropped unexpected lines or bytes");
    }

    static ProcessBuilder fixtureProcess(String... mode) {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        var command = new ArrayList<>(List.of(java, "-cp", System.getProperty("java.class.path"), OutputFixture.class.getName()));
        command.addAll(List.of(mode));
        return new ProcessBuilder(command).redirectErrorStream(true);
    }

    private static String noise(int index) {
        return "noise-" + index + "-" + "x".repeat(30);
    }

    public static final class OutputFixture {
        public static void main(String[] args) {
            if (args.length == 1 && "empty".equals(args[0])) {
                return;
            }
            if (args.length == 1 && "rank-event-failure".equals(args[0])) {
                System.out.println(new MpjRankEvent(1, MpjRankEvent.Phase.FAILED, 4).protocolLine());
                return;
            }
            if (args.length == 1 && "rank-failure".equals(args[0])) {
                System.err.println("Exception in thread \"rank-1\" java.lang.IllegalStateException: fixture rank failed");
                return;
            }
            if (args.length == 1 && "exit-failure".equals(args[0])) {
                System.out.println("Fixture exited with an error");
                System.exit(7);
            }
            var rank = new MpjGraphResult.Rank(0, 3, 0, 0, 0, 0, 0, 0, 0);
            var result = new MpjGraphResult(3, 0, 0, MpjGraphResult.Exchange.BLOCKING, false, 0, 1, 0, 0,
                    List.of(rank));
            System.out.println(result.protocolLine());
            System.out.println("x".repeat(97_000));
            for (int index = 0; index < 2048; index++) {
                System.out.println(noise(index));
                if (index == 1024) {
                    System.out.println(rank.protocolLine());
                }
            }
            System.out.println(MpjGraphResult.VERIFIED);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
