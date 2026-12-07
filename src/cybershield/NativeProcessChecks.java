
package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * CyberShield - Native Process Regression Checks
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 *
 * Automated verification of native process execution,
 * concurrent output capture, failure handling,
 * timeout management and CUDA integration.
 */
public final class NativeProcessChecks {

    private static final NativeProcessExecutor EXECUTOR =
            new NativeProcessExecutor();

    private static final Duration TEST_TIMEOUT =
            Duration.ofSeconds(30);

    private static final Path ROOT =
            Path.of(".").toAbsolutePath().normalize();

    private static final Path CUDA =
            ROOT.resolve("out/CudaContainment.exe");

    private static final Path DEVICE_INFO =
            ROOT.resolve("out/CudaDeviceInfo.exe");

    private static int total;
    private static int passed;
    private static int failed;

    @FunctionalInterface
    private interface CheckedAction {

        void run() throws Exception;
    }

    public static void main(String[] args)
            throws Exception {

        // Child-process mode provides controlled,
        // repeatable native process test fixtures.
        if (args.length > 0 &&
                args[0].equals("--fixture")) {

            runFixture(args);

            return;
        }

        System.out.println(
                "CyberShield - Native Process Regression Checks"
        );

        System.out.println(
                "Muhammad Hamza Naseer - 247121"
        );

        System.out.println(
                "Sultan Majeed - 247187"
        );

        System.out.println();

        long startedAt = System.nanoTime();

        checkExecution();
        checkConcurrentOutput();
        checkFailures();
        checkTimeouts();
        checkInterruption();
        checkCudaIntegration();

        double duration =
                (System.nanoTime() - startedAt)
                        / 1_000_000.0;

        System.out.println();

        System.out.println(
                "================================================"
        );

        System.out.println(
                "       NATIVE PROCESS REGRESSION SUMMARY"
        );

        System.out.println(
                "================================================"
        );

        System.out.println("Total checks: " + total);
        System.out.println("Passed:       " + passed);
        System.out.println("Failed:       " + failed);

        System.out.printf(
                "Duration:     %.3f ms%n",
                duration
        );

        System.out.println(
                "================================================"
        );

        if (failed > 0) {

            System.out.println(
                    "NATIVE PROCESS REGRESSION CHECKS FAILED"
            );

            System.exit(1);
        }

        System.out.println(
                "ALL NATIVE PROCESS REGRESSION CHECKS PASSED"
        );
    }

    /**
     * Tests process execution and immutable
     * result model behavior.
     */
    private static void checkExecution() {

        heading("PROCESS EXECUTION AND RESULT MODEL");

        run("Successful native execution", () -> {

            NativeProcessResult result =
                    executeFixture("success");

            require(
                    result.isSuccessful(),
                    "Expected successful execution."
            );

            require(
                    result.getStandardOutput()
                            .strip()
                            .equals("SUCCESS_TEST"),
                    "Unexpected standard output."
            );

            require(
                    !result.hasStandardError(),
                    "Unexpected standard error."
            );
        });

        run("Execution metadata and duration", () -> {

            List<String> command =
                    fixtureCommand("success");

            NativeProcessResult result =
                    EXECUTOR.executeChecked(
                            command,
                            ROOT,
                            TEST_TIMEOUT
                    );

            require(
                    result.getCommand().equals(command),
                    "Command metadata mismatch."
            );

            require(
                    result.getExitCode() == 0,
                    "Unexpected exit code."
            );

            require(
                    result.getDurationMilliseconds() > 0,
                    "Invalid process duration."
            );

            require(
                    result.getOutputLines().size() == 1,
                    "Unexpected output line count."
            );
        });

        run("Immutable result command", () -> {

            List<String> command =
                    new ArrayList<>(
                            fixtureCommand("success")
                    );

            NativeProcessResult result =
                    EXECUTOR.executeChecked(
                            command,
                            ROOT,
                            TEST_TIMEOUT
                    );

            String originalExecutable =
                    command.get(0);

            command.set(0, "modified-command");

            require(
                    result.getCommand()
                            .get(0)
                            .equals(originalExecutable),
                    "Result command was modified."
            );

            expect(
                    UnsupportedOperationException.class,
                    () -> result.getCommand()
                            .add("unexpected")
            );
        });

        run("Empty command rejected", () -> {

            expect(
                    IllegalArgumentException.class,
                    () -> EXECUTOR.execute(
                            List.of(),
                            ROOT,
                            TEST_TIMEOUT
                    )
            );
        });

        run("Blank executable rejected", () -> {

            expect(
                    IllegalArgumentException.class,
                    () -> EXECUTOR.execute(
                            List.of(" "),
                            ROOT,
                            TEST_TIMEOUT
                    )
            );
        });
    }

    /**
     * Tests independent and concurrent
     * process stream consumption.
     */
    private static void checkConcurrentOutput() {

        heading("CONCURRENT OUTPUT CAPTURE");

        run("Separate output and error streams", () -> {

            NativeProcessResult result =
                    executeFixture("mixed");

            require(
                    result.getStandardOutput()
                            .strip()
                            .equals("STDOUT_TEST"),
                    "Standard output mismatch."
            );

            require(
                    result.getStandardError()
                            .strip()
                            .equals("STDERR_TEST"),
                    "Standard error mismatch."
            );

            require(
                    result.isSuccessful(),
                    "Unexpected nonzero exit code."
            );
        });

        run("Concurrent 20000-line output stress test", () -> {

            NativeProcessResult result =
                    executeFixture("flood");

            List<String> output =
                    result.getOutputLines();

            List<String> errors =
                    result.getErrorLines();

            require(
                    output.size() == 10000,
                    "Standard output line count mismatch."
            );

            require(
                    errors.size() == 10000,
                    "Standard error line count mismatch."
            );

            for (int index = 0;
                 index < 10000;
                 index++) {

                require(
                        output.get(index).equals(
                                "OUTPUT_" + (index + 1)
                        ),
                        "Standard output integrity failure."
                );

                require(
                        errors.get(index).equals(
                                "ERROR_" + (index + 1)
                        ),
                        "Standard error integrity failure."
                );
            }

            require(
                    result.isSuccessful(),
                    "Stress-test execution failed."
            );
        });

        run("Noninteractive input stream closure", () -> {

            NativeProcessResult result =
                    executeFixture("stdin");

            require(
                    result.getStandardOutput()
                            .strip()
                            .equals("STDIN_CLOSED"),
                    "Expected end of input stream."
            );
        });
    }

    /**
     * Tests execution failures and diagnostic
     * information preservation.
     */
    private static void checkFailures() {

        heading("STRUCTURED FAILURE HANDLING");

        run("Unchecked nonzero exit code", () -> {

            NativeProcessResult result =
                    EXECUTOR.execute(
                            fixtureCommand("failure"),
                            ROOT,
                            TEST_TIMEOUT
                    );

            require(
                    result.getExitCode() == 7,
                    "Expected exit code 7."
            );

            require(
                    !result.isSuccessful(),
                    "Failure incorrectly reported as success."
            );

            require(
                    result.getStandardError()
                            .contains("FAILURE_TEST"),
                    "Missing diagnostic output."
            );
        });

        run("Checked execution exception", () -> {

            NativeProcessExecutor.NativeProcessException
                    exception = expect(
                            NativeProcessExecutor
                                    .NativeProcessException.class,
                            () -> EXECUTOR.executeChecked(
                                    fixtureCommand("failure"),
                                    ROOT,
                                    TEST_TIMEOUT
                            )
                    );

            require(
                    exception.getExitCode() == 7,
                    "Exception exit code mismatch."
            );

            require(
                    exception.getStandardError()
                            .contains("FAILURE_TEST"),
                    "Exception lost diagnostic output."
            );

            require(
                    !exception.getResult().isSuccessful(),
                    "Incorrect exception result status."
            );
        });

        run("Missing executable handling", () -> {

            Path missing = ROOT.resolve(
                    "out/missing-" +
                    UUID.randomUUID() +
                    ".exe"
            );

            IOException exception = expect(
                    IOException.class,
                    () -> EXECUTOR.execute(
                            List.of(missing.toString()),
                            ROOT,
                            TEST_TIMEOUT
                    )
            );

            require(
                    exception.getMessage().contains(
                            "Unable to start native process"
                    ),
                    "Missing startup diagnostic."
            );

            require(
                    exception.getCause() != null,
                    "Missing underlying startup failure."
            );
        });

        run("Invalid working directory handling", () -> {

            Path missingDirectory = ROOT.resolve(
                    "missing-directory-" +
                    UUID.randomUUID()
            );

            IllegalArgumentException exception =
                    expect(
                            IllegalArgumentException.class,
                            () -> EXECUTOR.execute(
                                    fixtureCommand("success"),
                                    missingDirectory,
                                    TEST_TIMEOUT
                            )
                    );

            require(
                    exception.getMessage().contains(
                            "Working directory does not exist"
                    ),
                    "Unexpected directory failure message."
            );
        });

        run("Diagnostic fallback and truncation", () -> {

            NativeProcessExecutor.NativeProcessException
                    exception = expect(
                            NativeProcessExecutor
                                    .NativeProcessException.class,
                            () -> EXECUTOR.executeChecked(
                                    fixtureCommand("stdout-failure"),
                                    ROOT,
                                    TEST_TIMEOUT
                            )
                    );

            require(
                    exception.getExitCode() == 9,
                    "Unexpected exit code."
            );

            require(
                    exception.getStandardError().isBlank(),
                    "Expected empty standard error."
            );

            require(
                    exception.getMessage().contains(
                            "STDOUT_DIAGNOSTIC"
                    ),
                    "Standard output fallback failed."
            );

            require(
                    exception.getMessage().endsWith("..."),
                    "Long diagnostic was not truncated."
            );

            require(
                    exception.getStandardOutput().length()
                            > 1000,
                    "Complete diagnostic output was lost."
            );
        });
    }

    /**
     * Tests timeout configuration, detection
     * and validation.
     */
    private static void checkTimeouts() {

        heading("TIMEOUT MANAGEMENT");

        run("Default and custom timeout execution", () -> {

            require(
                    NativeProcessExecutor.DEFAULT_TIMEOUT
                            .equals(Duration.ofMinutes(5)),
                    "Unexpected default timeout."
            );

            NativeProcessResult defaultResult =
                    EXECUTOR.executeChecked(
                            fixtureCommand("success"),
                            ROOT
                    );

            NativeProcessResult customResult =
                    EXECUTOR.executeChecked(
                            fixtureCommand("success"),
                            ROOT,
                            TEST_TIMEOUT
                    );

            require(
                    defaultResult.isSuccessful() &&
                    customResult.isSuccessful(),
                    "Normal timeout execution failed."
            );
        });

        run("Actual execution timeout", () -> {

            long startedAt = System.nanoTime();

            Duration timeout =
                    Duration.ofSeconds(1);

            NativeProcessExecutor.NativeProcessTimeoutException
                    exception = expect(
                            NativeProcessExecutor
                                    .NativeProcessTimeoutException.class,
                            () -> EXECUTOR.executeChecked(
                                    fixtureCommand("sleep"),
                                    ROOT,
                                    timeout
                            )
                    );

            double elapsed =
                    (System.nanoTime() - startedAt)
                            / 1_000_000.0;

            require(
                    exception.getTimeout().equals(timeout),
                    "Incorrect timeout metadata."
            );

            require(
                    exception.getCommand().contains("sleep"),
                    "Missing timed-out command."
            );

            require(
                    elapsed < 10000,
                    "Timeout handling took too long."
            );

            require(
                    exception.getMessage().contains(
                            "timed out"
                    ),
                    "Missing timeout diagnostic."
            );
        });

        run("Zero timeout rejected", () -> {

            expect(
                    IllegalArgumentException.class,
                    () -> EXECUTOR.execute(
                            fixtureCommand("success"),
                            ROOT,
                            Duration.ZERO
                    )
            );
        });

        run("Negative timeout rejected", () -> {

            expect(
                    IllegalArgumentException.class,
                    () -> EXECUTOR.execute(
                            fixtureCommand("success"),
                            ROOT,
                            Duration.ofSeconds(-1)
                    )
            );
        });

        run("Excessive timeout rejected", () -> {

            expect(
                    IllegalArgumentException.class,
                    () -> EXECUTOR.execute(
                            fixtureCommand("success"),
                            ROOT,
                            Duration.ofHours(25)
                    )
            );
        });
    }

    /**
     * Tests interruption of a running native
     * process and subsequent service recovery.
     */
    private static void checkInterruption() {

        heading("INTERRUPTION AND RECOVERY");

        run("Running process interruption and termination", () -> {

            Path directory =
                    Files.createTempDirectory(
                            "cybershield-interruption-"
                    );

            Path marker =
                    directory.resolve("process.pid");

            AtomicReference<Throwable> outcome =
                    new AtomicReference<>();

            Thread worker = new Thread(() -> {

                try {

                    EXECUTOR.executeChecked(
                            fixtureCommand(
                                    "sleep-marker",
                                    marker.toString()
                            ),
                            ROOT,
                            TEST_TIMEOUT
                    );

                    outcome.set(
                            new AssertionError(
                                    "Interrupted process completed normally."
                            )
                    );

                } catch (Throwable exception) {

                    outcome.set(exception);
                }

            }, "CyberShield-InterruptionCheck");

            worker.setDaemon(true);

            ProcessHandle child = null;

            try {

                worker.start();

                long deadline =
                        System.nanoTime() +
                        Duration.ofSeconds(10).toNanos();

                String pidText = "";

                while (System.nanoTime() < deadline) {

                    if (Files.isRegularFile(marker)) {

                        pidText = Files.readString(marker);

                        if (pidText.endsWith("\n")) {

                            break;
                        }
                    }

                    Thread.sleep(25);
                }

                require(
                        pidText.endsWith("\n"),
                        "Child process did not report startup."
                );

                long pid =
                        Long.parseLong(pidText.strip());

                child = ProcessHandle.of(pid)
                        .orElseThrow(
                                () -> new AssertionError(
                                        "Child process was not found."
                                )
                        );

                require(
                        child.isAlive(),
                        "Child process exited before interruption."
                );

                worker.interrupt();

                worker.join(5000);

                require(
                        !worker.isAlive(),
                        "Interrupted worker did not terminate."
                );

                require(
                        outcome.get()
                                instanceof InterruptedException,
                        "Expected InterruptedException."
                );

                long terminationDeadline =
                        System.nanoTime() +
                        Duration.ofSeconds(5).toNanos();

                while (child.isAlive() &&
                        System.nanoTime()
                                < terminationDeadline) {

                    Thread.sleep(25);
                }

                require(
                        !child.isAlive(),
                        "Native child process remained alive."
                );

            } finally {

                worker.interrupt();

                if (child != null &&
                        child.isAlive()) {

                    child.destroyForcibly();
                }

                worker.join(5000);

                Files.deleteIfExists(marker);
                Files.deleteIfExists(directory);
            }
        });

        run("Recovery after timeout and interruption", () -> {

            NativeProcessResult result =
                    executeFixture("success");

            require(
                    result.isSuccessful(),
                    "Execution service recovery failed."
            );

            require(
                    result.getStandardOutput()
                            .strip()
                            .equals("SUCCESS_TEST"),
                    "Unexpected recovery output."
            );
        });
    }

    /**
     * Verifies actual CyberShield CUDA
     * executable integration.
     */
    private static void checkCudaIntegration() {

        heading("ACTUAL CUDA INTEGRATION");

        run("CUDA simulation through Java execution service",
                () -> {

            require(
                    Files.isRegularFile(CUDA),
                    "CudaContainment.exe is missing."
            );

            NativeProcessResult result =
                    EXECUTOR.executeChecked(
                            List.of(
                                    CUDA.toString(),
                                    "99",
                                    "100",
                                    "128"
                            ),
                            ROOT,
                            TEST_TIMEOUT
                    );

            require(
                    result.getStandardOutput().contains(
                            "All 4 CPU/GPU state comparisons passed."
                    ),
                    "CUDA state verification failed."
            );

            require(
                    !result.hasStandardError(),
                    "Unexpected CUDA diagnostic output."
            );
        });

        run("CUDA device information through Java",
                () -> {

            require(
                    Files.isRegularFile(DEVICE_INFO),
                    "CudaDeviceInfo.exe is missing."
            );

            NativeProcessResult result =
                    EXECUTOR.executeChecked(
                            List.of(DEVICE_INFO.toString()),
                            ROOT,
                            TEST_TIMEOUT
                    );

            require(
                    result.getStandardOutput().contains(
                            "GPU INFORMATION RETRIEVAL PASSED"
                    ),
                    "GPU information retrieval failed."
            );

            require(
                    result.getStandardOutput().contains(
                            "Compute capability:"
                    ),
                    "GPU specifications are missing."
            );
        });
    }

    /**
     * Executes a controlled Java subprocess.
     */
    private static NativeProcessResult executeFixture(
            String mode
    ) throws Exception {

        return EXECUTOR.executeChecked(
                fixtureCommand(mode),
                ROOT,
                TEST_TIMEOUT
        );
    }

    /**
     * Builds a portable child Java command
     * without invoking a command shell.
     */
    private static List<String> fixtureCommand(
            String... arguments
    ) throws Exception {

        boolean windows =
                System.getProperty("os.name")
                        .startsWith("Windows");

        Path javaExecutable = Path.of(
                System.getProperty("java.home"),
                "bin",
                windows ? "java.exe" : "java"
        );

        Path classDirectory = Path.of(
                NativeProcessChecks.class
                        .getProtectionDomain()
                        .getCodeSource()
                        .getLocation()
                        .toURI()
        );

        List<String> command = new ArrayList<>();

        command.add(javaExecutable.toString());

        command.add("-cp");

        command.add(classDirectory.toString());

        command.add(
                NativeProcessChecks.class.getName()
        );

        command.add("--fixture");

        command.addAll(List.of(arguments));

        return List.copyOf(command);
    }

    /**
     * Controlled subprocess behaviors used
     * by the regression suite.
     */
    private static void runFixture(
            String[] args
    ) throws Exception {

        if (args.length < 2) {

            System.err.println(
                    "Missing fixture mode."
            );

            System.exit(2);
        }

        switch (args[1]) {

            case "success" -> {

                System.out.println("SUCCESS_TEST");
            }

            case "mixed" -> {

                System.out.println("STDOUT_TEST");

                System.err.println("STDERR_TEST");
            }

            case "flood" -> {

                for (int index = 1;
                     index <= 10000;
                     index++) {

                    System.out.println(
                            "OUTPUT_" + index
                    );

                    System.err.println(
                            "ERROR_" + index
                    );
                }
            }

            case "stdin" -> {

                int value = System.in.read();

                if (value == -1) {

                    System.out.println("STDIN_CLOSED");

                } else {

                    System.err.println(
                            "Unexpected input received."
                    );

                    System.exit(3);
                }
            }

            case "failure" -> {

                System.err.println("FAILURE_TEST");

                System.exit(7);
            }

            case "stdout-failure" -> {

                System.out.println(
                        "STDOUT_DIAGNOSTIC"
                );

                System.out.println(
                        "X".repeat(1200)
                );

                System.exit(9);
            }

            case "sleep" -> {

                Thread.sleep(15000);
            }

            case "sleep-marker" -> {

                if (args.length != 3) {

                    System.exit(2);
                }

                Files.writeString(
                        Path.of(args[2]),
                        ProcessHandle.current().pid()
                                + "\n"
                );

                Thread.sleep(20000);
            }

            default -> {

                System.err.println(
                        "Unknown fixture mode: " +
                        args[1]
                );

                System.exit(2);
            }
        }
    }

    /**
     * Executes one regression check and records
     * the outcome without stopping the suite.
     */
    private static void run(
            String name,
            CheckedAction action
    ) {

        total++;

        try {

            action.run();

            passed++;

            System.out.printf(
                    "PASS   %s%n",
                    name
            );

        } catch (Exception | AssertionError exception) {

            failed++;

            System.out.printf(
                    "FAIL   %s%n",
                    name
            );

            System.out.println(
                    "       " +
                    exception.getClass().getSimpleName() +
                    ": " +
                    exception.getMessage()
            );
        }
    }

    /**
     * Requires a specific exception type.
     */
    private static <T extends Throwable> T expect(
            Class<T> expected,
            CheckedAction action
    ) throws Exception {

        try {

            action.run();

        } catch (Exception | AssertionError exception) {

            if (expected.isInstance(exception)) {

                return expected.cast(exception);
            }

            throw exception;
        }

        throw new AssertionError(
                "Expected exception: " +
                expected.getSimpleName()
        );
    }

    /**
     * Verifies an expected test condition.
     */
    private static void require(
            boolean condition,
            String message
    ) {

        if (!condition) {

            throw new AssertionError(message);
        }
    }

    private static void heading(String title) {

        System.out.println();

        System.out.println(
                "=== " + title + " ==="
        );
    }
}
