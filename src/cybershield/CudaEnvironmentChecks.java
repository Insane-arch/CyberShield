
package cybershield;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * CyberShield - CUDA Environment Regression Checks
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 *
 * Verifies project discovery, resource availability,
 * GPU readiness classification, feature isolation
 * and actual CUDA environment integration.
 */
public final class CudaEnvironmentChecks {

    private static int total;
    private static int passed;
    private static int failed;

    @FunctionalInterface
    private interface CheckedAction {

        void run() throws Exception;
    }

    public static void main(String[] args)
            throws Exception {

        System.out.println(
                "CyberShield - CUDA Environment Regression Checks"
        );

        System.out.println(
                "Muhammad Hamza Naseer - 247121"
        );

        System.out.println(
                "Sultan Majeed - 247187"
        );

        long startedAt = System.nanoTime();

        Path workspace = Files.createTempDirectory(
                "cybershield-environment-checks-"
        );

        try {

            Path fixtureRoot = createProjectFixture(
                    workspace.resolve("CyberShield Fixture")
            );

            ProjectPaths fixturePaths =
                    ProjectPaths.discover(fixtureRoot);

            checkProjectDiscovery(
                    workspace,
                    fixturePaths
            );

            checkResourceDetection(
                    workspace,
                    fixturePaths
            );

            checkGpuClassification(fixturePaths);

            checkEnvironmentIsolation(fixturePaths);

            checkLiveEnvironment();

        } finally {

            deleteTree(workspace);
        }

        double duration =
                (System.nanoTime() - startedAt)
                        / 1_000_000.0;

        System.out.println();

        System.out.println(
                "================================================"
        );

        System.out.println(
                "       CUDA ENVIRONMENT REGRESSION SUMMARY"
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
                    "CUDA ENVIRONMENT REGRESSION CHECKS FAILED"
            );

            System.exit(1);
        }

        System.out.println(
                "ALL CUDA ENVIRONMENT REGRESSION CHECKS PASSED"
        );
    }

    /**
     * Creates an isolated project structure.
     *
     * Actual CyberShield files and executables
     * are not modified during fixture tests.
     */
    private static Path createProjectFixture(
            Path root
    ) throws Exception {

        Files.createDirectories(
                root.resolve("src/cybershield")
        );

        Files.createDirectories(
                root.resolve("cuda")
        );

        Files.createDirectories(
                root.resolve("scripts")
        );

        Files.createDirectories(
                root.resolve("docs/screenshots")
        );

        Files.writeString(
                root.resolve(
                        "src/cybershield/CyberShieldGUI.java"
                ),
                "// Test fixture"
        );

        Files.writeString(
                root.resolve(
                        "cuda/CudaContainment.cu"
                ),
                "// Test fixture"
        );

        Files.writeString(
                root.resolve(
                        "scripts/build-cuda.cmd"
                ),
                "REM Test fixture"
        );

        return root.toAbsolutePath().normalize();
    }

    /**
     * Verifies portable project discovery.
     */
    private static void checkProjectDiscovery(
            Path workspace,
            ProjectPaths paths
    ) {

        heading("PROJECT PATH DISCOVERY");

        run("Project root identification", () -> {

            require(
                    ProjectPaths.isProjectRoot(
                            paths.getProjectRoot()
                    ),
                    "Valid project root was not recognized."
            );

            require(
                    ProjectPaths.discover(
                            paths.getProjectRoot()
                    ).getProjectRoot()
                    .equals(paths.getProjectRoot()),
                    "Discovered project root mismatch."
            );
        });

        run("Discovery from nested directories", () -> {

            var directories = List.of(

                    paths.getSourceDirectory(),

                    paths.getSourceDirectory()
                            .resolve("cybershield"),

                    paths.getCudaDirectory(),

                    paths.getScriptsDirectory(),

                    paths.getDocumentationDirectory(),

                    paths.getScreenshotDirectory()
            );

            for (Path directory : directories) {

                require(
                        ProjectPaths.discover(directory)
                                .getProjectRoot()
                                .equals(paths.getProjectRoot()),
                        "Nested discovery failed: " + directory
                );
            }
        });

        run("Discovery from an existing source file", () -> {

            Path source =
                    paths.getCudaDirectory()
                            .resolve("CudaContainment.cu");

            require(
                    ProjectPaths.discover(source)
                            .getProjectRoot()
                            .equals(paths.getProjectRoot()),
                    "Source file discovery failed."
            );
        });

        run("Unrelated directory rejected", () -> {

            Path unrelated = Files.createDirectories(
                    workspace.resolve("unrelated")
            );

            expect(
                    IllegalStateException.class,
                    () -> ProjectPaths.discover(unrelated)
            );
        });

        run("Nonexistent starting path rejected", () -> {

            expect(
                    IllegalArgumentException.class,
                    () -> ProjectPaths.discover(
                            workspace.resolve("missing-location")
                    )
            );
        });

        run("Discovery without compiled executables", () -> {

            require(
                    !Files.exists(
                            paths.getOutputDirectory()
                    ),
                    "Fixture unexpectedly contains an output directory."
            );

            require(
                    ProjectPaths.discover(
                            paths.getProjectRoot()
                    ).getProjectRoot()
                    .equals(paths.getProjectRoot()),
                    "Project discovery depends on compiled output."
            );
        });
    }

    /**
     * Verifies resource availability detection
     * against controlled filesystem fixtures.
     */
    private static void checkResourceDetection(
            Path workspace,
            ProjectPaths paths
    ) {

        heading("EXECUTABLE AND RESOURCE DETECTION");

        CudaExecutableDetector detector =
                new CudaExecutableDetector(paths);

        run("Missing executable classification", () -> {

            var result = detector.inspect(
                    "Missing executable",
                    workspace.resolve("missing.exe"),
                    true
            );

            require(
                    result.status() ==
                    CudaExecutableDetector.Status.MISSING,
                    "Incorrect missing file status."
            );

            require(
                    !result.isAvailable(),
                    "Missing file reported as available."
            );
        });

        run("Directory rejected as executable", () -> {

            var result = detector.inspect(
                    "Invalid executable",
                    workspace,
                    true
            );

            require(
                    result.status() ==
                    CudaExecutableDetector.Status.NOT_REGULAR_FILE,
                    "Directory was not correctly classified."
            );
        });

        run("Empty executable classification", () -> {

            Path empty = Files.createFile(
                    workspace.resolve("empty.exe")
            );

            var result = detector.inspect(
                    "Empty executable",
                    empty,
                    true
            );

            require(
                    result.status() ==
                    CudaExecutableDetector.Status.EMPTY_FILE,
                    "Empty file was not correctly classified."
            );

            require(
                    result.size() == 0,
                    "Empty file size mismatch."
            );
        });

        run("Readable supporting script detection", () -> {

            Path script = Files.writeString(
                    workspace.resolve("fixture.ps1"),
                    "Write-Output 'Fixture'"
            );

            var result = detector.inspect(
                    "Fixture script",
                    script,
                    false
            );

            require(
                    result.isAvailable(),
                    "Readable script reported unavailable."
            );

            require(
                    result.size() == Files.size(script),
                    "Script size mismatch."
            );
        });

        run("Missing native executable inventory", () -> {

            var checks = detector.checkExecutables();

            require(
                    checks.size() == 4,
                    "Incorrect executable inventory size."
            );

            require(
                    checks.stream().allMatch(
                            check ->
                                check.status() ==
                                CudaExecutableDetector.Status.MISSING
                    ),
                    "Unexpected executable availability."
            );

            require(
                    !detector.isSimulationExecutableAvailable(),
                    "Missing simulation reported available."
            );

            require(
                    !detector.areDiagnosticExecutablesAvailable(),
                    "Missing diagnostic files reported available."
            );
        });

        run("Incomplete build and script prerequisites", () -> {

            var build = detector.checkBuildPrerequisites();

            var scripts = detector.checkSupportingScripts();

            require(
                    build.size() == 6,
                    "Incorrect build prerequisite count."
            );

            require(
                    scripts.size() == 5,
                    "Incorrect supporting script count."
            );

            long availableBuildFiles = build.stream()
                    .filter(
                            CudaExecutableDetector.FileCheck
                                    ::isAvailable
                    )
                    .count();

            require(
                    availableBuildFiles == 2,
                    "Unexpected build resource availability."
            );

            require(
                    scripts.stream().noneMatch(
                            CudaExecutableDetector.FileCheck
                                    ::isAvailable
                    ),
                    "Missing supporting script reported available."
            );

            require(
                    !detector.areBuildPrerequisiteFilesAvailable(),
                    "Incomplete build prerequisites reported ready."
            );
        });
    }

    /**
     * Verifies GPU readiness classification
     * using controlled native process results.
     */
    private static void checkGpuClassification(
            ProjectPaths paths
    ) {

        heading("GPU READINESS CLASSIFICATION");

        run("Successful single GPU detection", () -> {

            var result = evaluateGpu(
                    gpuOutput(1),
                    "",
                    0
            );

            require(
                    result.isReady(),
                    "Valid GPU result was rejected."
            );

            require(
                    result.deviceCount() == 1,
                    "Incorrect device count."
            );
        });

        run("Multiple GPU detection", () -> {

            var result = evaluateGpu(
                    gpuOutput(2),
                    "",
                    0
            );

            require(
                    result.isReady() &&
                    result.deviceCount() == 2,
                    "Multiple device detection failed."
            );
        });

        run("No CUDA device classification", () -> {

            var result = evaluateGpu(
                    "CUDA devices detected: 0\n",
                    "",
                    0
            );

            require(
                    result.status() ==
                    CudaGpuDetector.Status.NO_CUDA_DEVICE,
                    "Incorrect no-device classification."
            );

            require(
                    !result.isReady(),
                    "Unavailable GPU reported ready."
            );
        });

        run("CUDA runtime failure classification", () -> {

            var result = evaluateGpu(
                    "",
                    "Simulated CUDA driver failure.",
                    1
            );

            require(
                    result.status() ==
                    CudaGpuDetector.Status.EXECUTION_FAILED,
                    "Runtime failure was misclassified."
            );

            require(
                    result.getRawError().contains(
                            "Simulated CUDA driver failure."
                    ),
                    "Runtime diagnostics were lost."
            );
        });

        run("Nonzero exit code prevents readiness", () -> {

            var result = evaluateGpu(
                    gpuOutput(1),
                    "Simulated execution failure.",
                    1
            );

            require(
                    !result.isReady() &&
                    result.status() ==
                    CudaGpuDetector.Status.EXECUTION_FAILED,
                    "Failed process incorrectly reported ready."
            );
        });

        run("Incomplete and contradictory output", () -> {

            var outputs = List.of(

                    "",

                    "CUDA devices detected: 1\n",

                    "GPU INFORMATION RETRIEVAL PASSED\n",

                    gpuOutput(0)
            );

            for (String output : outputs) {

                var result = evaluateGpu(
                        output,
                        "",
                        0
                );

                require(
                        result.status() ==
                        CudaGpuDetector.Status.INVALID_OUTPUT,
                        "Invalid GPU output was accepted."
                );
            }
        });

        run("Malformed and duplicate device counts", () -> {

            var outputs = List.of(

                    "CUDA devices detected: abc\n" +
                    "GPU INFORMATION RETRIEVAL PASSED\n",

                    "CUDA devices detected: 1\n" +
                    "CUDA devices detected: 2\n" +
                    "GPU INFORMATION RETRIEVAL PASSED\n",

                    "CUDA devices detected: 999999999999999999\n" +
                    "GPU INFORMATION RETRIEVAL PASSED\n"
            );

            for (String output : outputs) {

                var result = evaluateGpu(
                        output,
                        "",
                        0
                );

                require(
                        result.status() ==
                        CudaGpuDetector.Status.INVALID_OUTPUT,
                        "Malformed device count was accepted."
                );
            }
        });

        run("Missing device information utility", () -> {

            CudaGpuDetector detector =
                    new CudaGpuDetector(paths);

            var result = detector.detect();

            require(
                    result.status() ==
                    CudaGpuDetector.Status.DEVICE_INFO_UNAVAILABLE,
                    "Missing GPU utility was misclassified."
            );

            require(
                    !result.isReady() &&
                    !result.hasProcessResult(),
                    "Unexpected missing utility result."
            );
        });
    }

    /**
     * Verifies feature dependencies using
     * simulated environment snapshots.
     */
    private static void checkEnvironmentIsolation(
            ProjectPaths paths
    ) {

        heading("ENVIRONMENT FEATURE ISOLATION");

        CudaEnvironmentStatus baseline =
                createAvailableSnapshot(paths);

        run("All feature prerequisites available", () -> {

            require(
                    baseline.getAvailableFeatureCount() == 6,
                    "Incorrect baseline feature count."
            );

            require(
                    baseline.areAllFeaturePrerequisitesAvailable(),
                    "Complete environment rejected."
            );

            require(
                    baseline.getAllFileChecks().size() == 15,
                    "Incorrect resource inventory size."
            );

            require(
                    baseline.getDiagnosticMessages().isEmpty(),
                    "Unexpected baseline diagnostics."
            );
        });

        run("GPU-unavailable feature isolation", () -> {

            var unavailableGpu =
                    new CudaGpuDetector.ProbeResult(

                            CudaGpuDetector.Status.NO_CUDA_DEVICE,

                            0,

                            "Simulated unavailable GPU.",

                            null
                    );

            var snapshot = new CudaEnvironmentStatus(

                    baseline.paths(),

                    Instant.now(),

                    baseline.executables(),

                    baseline.supportingScripts(),

                    baseline.buildPrerequisites(),

                    unavailableGpu
            );

            require(
                    snapshot.getAvailableFeatureCount() == 2,
                    "Incorrect offline feature count."
            );

            require(
                    !snapshot.isSimulationReady() &&
                    !snapshot.isGpuInformationReady() &&
                    !snapshot.isBenchmarkReady() &&
                    !snapshot.isDiagnosticsReady(),
                    "GPU-dependent feature incorrectly enabled."
            );

            require(
                    snapshot.isOptimizationComparisonReady() &&
                    snapshot.areBuildPrerequisiteFilesReady(),
                    "Independent feature incorrectly disabled."
            );
        });

        run("Missing simulation executable isolation", () -> {

            var snapshot = withMissingFile(
                    baseline,
                    paths.getCudaContainmentExecutable()
            );

            require(
                    snapshot.getAvailableFeatureCount() == 3,
                    "Incorrect missing simulation feature count."
            );

            require(
                    !snapshot.isSimulationReady() &&
                    !snapshot.isBenchmarkReady() &&
                    !snapshot.isDiagnosticsReady(),
                    "Simulation-dependent feature incorrectly enabled."
            );

            require(
                    snapshot.isGpuInformationReady(),
                    "Independent GPU information was disabled."
            );

            require(
                    snapshot.getUnavailableFiles().size() == 1,
                    "Missing executable was not reported."
            );
        });

        run("Missing benchmark script isolation", () -> {

            var snapshot = withMissingFile(
                    baseline,
                    paths.getCudaBenchmarkScript()
            );

            require(
                    snapshot.getAvailableFeatureCount() == 4,
                    "Incorrect missing benchmark feature count."
            );

            require(
                    snapshot.isSimulationReady() &&
                    !snapshot.isBenchmarkReady() &&
                    !snapshot.isDiagnosticsReady(),
                    "Benchmark dependency isolation failed."
            );
        });

        run("Missing comparison script isolation", () -> {

            var snapshot = withMissingFile(
                    baseline,
                    paths.getCudaComparisonScript()
            );

            require(
                    snapshot.getAvailableFeatureCount() == 5,
                    "Incorrect comparison feature count."
            );

            require(
                    !snapshot.isOptimizationComparisonReady() &&
                    snapshot.isSimulationReady() &&
                    snapshot.isBenchmarkReady() &&
                    snapshot.isDiagnosticsReady(),
                    "Comparison dependency isolation failed."
            );
        });

        run("Missing build prerequisite isolation", () -> {

            var snapshot = withMissingFile(
                    baseline,
                    paths.getCudaBuildScript()
            );

            require(
                    snapshot.getAvailableFeatureCount() == 4,
                    "Incorrect missing build feature count."
            );

            require(
                    !snapshot.areBuildPrerequisiteFilesReady() &&
                    !snapshot.isDiagnosticsReady(),
                    "Missing build resources were not detected."
            );

            require(
                    snapshot.isSimulationReady() &&
                    snapshot.isBenchmarkReady(),
                    "Existing executable features were disabled."
            );

            require(
                    !snapshot.getDiagnosticMessages().isEmpty(),
                    "Missing prerequisite diagnostics were lost."
            );
        });

        run("Immutable environment snapshots", () -> {

            var mutable = new ArrayList<>(
                    baseline.executables()
            );

            var snapshot = new CudaEnvironmentStatus(

                    baseline.paths(),

                    Instant.now(),

                    mutable,

                    baseline.supportingScripts(),

                    baseline.buildPrerequisites(),

                    baseline.gpuProbe()
            );

            mutable.clear();

            require(
                    snapshot.executables().size() == 4,
                    "Original collection modified snapshot."
            );

            expect(
                    UnsupportedOperationException.class,
                    () -> snapshot.executables().clear()
            );

            expect(
                    UnsupportedOperationException.class,
                    () -> snapshot.getFeatureStatuses().clear()
            );

            expect(
                    UnsupportedOperationException.class,
                    () -> snapshot.getAllFileChecks().clear()
            );
        });
    }

    /**
     * Verifies actual CyberShield resources
     * and the installed CUDA environment.
     */
    private static void checkLiveEnvironment() {

        heading("LIVE CUDA ENVIRONMENT INTEGRATION");

        run("Actual CyberShield resource inventory", () -> {

            ProjectPaths paths =
                    ProjectPaths.discover();

            CudaExecutableDetector detector =
                    new CudaExecutableDetector(paths);

            require(
                    detector.checkExecutables().size() == 4,
                    "Incorrect actual executable inventory."
            );

            require(
                    detector.areDiagnosticExecutablesAvailable(),
                    "Required native executable unavailable."
            );

            require(
                    detector.checkSupportingScripts()
                            .stream()
                            .allMatch(
                                CudaExecutableDetector.FileCheck
                                        ::isAvailable
                            ),
                    "Required supporting script unavailable."
            );

            require(
                    detector.areBuildPrerequisiteFilesAvailable(),
                    "Required build resource unavailable."
            );
        });

        run("Live CUDA GPU readiness", () -> {

            ProjectPaths paths =
                    ProjectPaths.discover();

            CudaGpuDetector detector =
                    new CudaGpuDetector(paths);

            var result = detector.detect();

            require(
                    result.isReady(),
                    result.message()
            );

            require(
                    result.deviceCount() > 0,
                    "No CUDA devices detected."
            );

            require(
                    result.hasProcessResult() &&
                    result.processResult().isSuccessful(),
                    "Live GPU probe did not complete successfully."
            );

            System.out.println(
                    "       CUDA devices: " +
                    result.deviceCount()
            );
        });

        run("Complete live environment snapshot", () -> {

            CudaEnvironmentStatus environment =
                    CudaEnvironmentStatus.detect();

            require(
                    environment.getAvailableFeatureCount() == 6,
                    "Not all feature prerequisites are available."
            );

            require(
                    environment.getAllFileChecks().size() == 15,
                    "Incorrect live resource inventory."
            );

            require(
                    environment.getUnavailableFiles().isEmpty(),
                    "Unavailable resources detected."
            );

            require(
                    environment.getDiagnosticMessages().isEmpty(),
                    "Unexpected environment diagnostics."
            );

            System.out.println(
                    "       Available features: " +
                    environment.getAvailableFeatureCount() +
                    "/6"
            );

            System.out.println(
                    "       Available resources: " +
                    environment.getAllFileChecks().size() +
                    "/15"
            );
        });
    }

    /**
     * Creates a simulated fully available
     * environment without requiring real hardware.
     */
    private static CudaEnvironmentStatus
            createAvailableSnapshot(ProjectPaths paths) {

        CudaExecutableDetector detector =
                new CudaExecutableDetector(paths);

        return new CudaEnvironmentStatus(

                paths,

                Instant.now(),

                markAvailable(
                        detector.checkExecutables()
                ),

                markAvailable(
                        detector.checkSupportingScripts()
                ),

                markAvailable(
                        detector.checkBuildPrerequisites()
                ),

                evaluateGpu(
                        gpuOutput(1),
                        "",
                        0
                )
        );
    }

    private static List<CudaExecutableDetector.FileCheck>
            markAvailable(
                List<CudaExecutableDetector.FileCheck> checks
    ) {

        return checks.stream()

                .map(check ->
                        new CudaExecutableDetector.FileCheck(

                                check.name(),

                                check.path(),

                                CudaExecutableDetector
                                        .Status.AVAILABLE,

                                128,

                                "Simulated available resource."
                        )
                )

                .toList();
    }

    /**
     * Creates a snapshot containing one
     * simulated missing resource.
     */
    private static CudaEnvironmentStatus withMissingFile(
            CudaEnvironmentStatus original,
            Path missingPath
    ) {

        return new CudaEnvironmentStatus(

                original.paths(),

                Instant.now(),

                markMissing(
                        original.executables(),
                        missingPath
                ),

                markMissing(
                        original.supportingScripts(),
                        missingPath
                ),

                markMissing(
                        original.buildPrerequisites(),
                        missingPath
                ),

                original.gpuProbe()
        );
    }

    private static List<CudaExecutableDetector.FileCheck>
            markMissing(
                List<CudaExecutableDetector.FileCheck> checks,
                Path missingPath
    ) {

        return checks.stream()

                .map(check ->

                        check.path().equals(missingPath)

                        ? new CudaExecutableDetector.FileCheck(

                                check.name(),

                                check.path(),

                                CudaExecutableDetector
                                        .Status.MISSING,

                                0,

                                "Simulated missing resource."
                        )

                        : check
                )

                .toList();
    }

    private static CudaGpuDetector.ProbeResult evaluateGpu(
            String output,
            String error,
            int exitCode
    ) {

        NativeProcessResult process =
                new NativeProcessResult(

                        List.of("simulated-device-info.exe"),

                        output,

                        error,

                        exitCode,

                        Duration.ofMillis(10)
                );

        return CudaGpuDetector.evaluate(process);
    }

    private static String gpuOutput(int deviceCount) {

        return "CUDA devices detected: "
                + deviceCount
                + "\nGPU INFORMATION RETRIEVAL PASSED\n";
    }

    private static void run(
            String name,
            CheckedAction action
    ) {

        total++;

        try {

            action.run();

            passed++;

            System.out.println("PASS   " + name);

        } catch (Exception | AssertionError exception) {

            failed++;

            System.out.println("FAIL   " + name);

            System.out.println(
                    "       " +
                    exception.getClass().getSimpleName() +
                    ": " +
                    exception.getMessage()
            );
        }
    }

    private static void expect(
            Class<? extends Throwable> expected,
            CheckedAction action
    ) throws Exception {

        try {

            action.run();

        } catch (Exception | AssertionError exception) {

            if (expected.isInstance(exception)) {

                return;
            }

            throw exception;
        }

        throw new AssertionError(
                "Expected exception: " +
                expected.getSimpleName()
        );
    }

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

    /**
     * Removes only the temporary test workspace.
     */
    private static void deleteTree(Path root)
            throws Exception {

        if (!Files.exists(root)) {

            return;
        }

        List<Path> entries;

        try (var stream = Files.walk(root)) {

            entries = stream
                    .sorted(Comparator.reverseOrder())
                    .toList();
        }

        for (Path entry : entries) {

            Files.deleteIfExists(entry);
        }
    }
}
