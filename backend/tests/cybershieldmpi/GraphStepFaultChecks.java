package cybershieldmpi;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class GraphStepFaultChecks {
    public static final class Fixture {
        public static void main(String[] args) throws Exception {
            GraphSimulation.execute(args, (step, rank, snapshot) -> {
                if (rank == 1 && step == 4) {
                    // Alter the observed intermediate snapshot only. The final chain state remains valid.
                    snapshot[0] = 0;
                }
            });
        }
    }

    public static void main(String[] args) throws Exception {
        Path tests = Path.of(args[0]);
        Path classes = Path.of(args[1]);
        String finalOnly = launch(tests, classes, false);
        if (!finalOnly.contains("Compromised computers: 11") || !finalOnly.contains("GRAPH PASS:")) {
            throw new AssertionError("The final state should match the reference.\n" + finalOnly);
        }
        String intermediate = launch(tests, classes, true);
        String expected = "Graph state mismatch at step 4, computer 5 (rank 1): expected 1, observed 0.";
        if (!intermediate.contains(expected) || intermediate.contains("GRAPH PASS:")) {
            throw new AssertionError("Intermediate verification missed the injected mismatch.\n" + intermediate);
        }
        for (int rank = 0; rank < 3; rank++) {
            if (!intermediate.contains("CS_GRAPH_EVENT_V1 " + rank + " FAILED 4")) {
                throw new AssertionError("Missing rank failure after the injected mismatch.\n" + intermediate);
            }
        }
        System.out.println("PASS: Step verification rejected a transient mismatch despite a valid final chain.");
    }

    private static String launch(Path tests, Path classes, boolean verifySteps) throws Exception {
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        Path starter = Path.of(System.getenv("MPJ_HOME"), "lib", "starter.jar");
        String classpath = String.join(File.pathSeparator, tests.toString(), classes.resolve("mpi").toString(),
                classes.toString());
        var command = new ArrayList<>(List.of(java.toString(), "-jar", starter.toString(), "-np", "3",
                "-dev", "multicore", "-cp", classpath, Fixture.class.getName(), "11", "10", "0", "blocking"));
        if (verifySteps) {
            command.add("--verify-steps");
            command.add("--rank-events");
        }
        Path log = Files.createTempFile(classes.getParent(), "graph-step-fault-", ".log");
        Process process = new ProcessBuilder(command).directory(classes.getParent().toFile())
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            if (!process.waitFor(15, TimeUnit.SECONDS)) {
                throw new AssertionError("Fault fixture exceeded its process deadline: " + log);
            }
            return Files.readString(log);
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(3, TimeUnit.SECONDS);
            }
        }
    }
}
