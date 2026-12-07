
package cybershield;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * CyberShield - Unified CUDA Environment Status
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 *
 * Combines project paths, native executable
 * availability, supporting script availability
 * and live CUDA hardware detection.
 */
public record CudaEnvironmentStatus(

        ProjectPaths paths,

        Instant checkedAt,

        List<CudaExecutableDetector.FileCheck> executables,

        List<CudaExecutableDetector.FileCheck> supportingScripts,

        List<CudaExecutableDetector.FileCheck> buildPrerequisites,

        CudaGpuDetector.ProbeResult gpuProbe

) {

    public enum Feature {

        SIMULATION,
        GPU_INFORMATION,
        BENCHMARK,
        OPTIMIZATION_COMPARISON,
        DIAGNOSTICS,
        CUDA_BUILD
    }

    /**
     * Represents the readiness of an individual
     * CyberShield CUDA feature.
     */
    public record FeatureStatus(

            Feature feature,

            boolean available,

            String message

    ) {

        public FeatureStatus {

            Objects.requireNonNull(feature);

            Objects.requireNonNull(message);
        }
    }

    /**
     * Preserves an immutable environment snapshot.
     */
    public CudaEnvironmentStatus {

        Objects.requireNonNull(paths);

        Objects.requireNonNull(checkedAt);

        Objects.requireNonNull(gpuProbe);

        executables = List.copyOf(executables);

        supportingScripts = List.copyOf(
                supportingScripts
        );

        buildPrerequisites = List.copyOf(
                buildPrerequisites
        );
    }

    /**
     * Collects the current CUDA environment status.
     *
     * Performs filesystem inspection and a live
     * CUDA hardware probe.
     *
     * Must not run on the Swing event dispatch thread.
     */
    public static CudaEnvironmentStatus detect()
            throws InterruptedException {

        return detect(ProjectPaths.discover());
    }

    public static CudaEnvironmentStatus detect(
            ProjectPaths paths
    ) throws InterruptedException {

        Objects.requireNonNull(paths);

        CudaExecutableDetector fileDetector =
                new CudaExecutableDetector(paths);

        CudaGpuDetector gpuDetector =
                new CudaGpuDetector(paths);

        var executables =
                fileDetector.checkExecutables();

        var supportingScripts =
                fileDetector.checkSupportingScripts();

        var buildPrerequisites =
                fileDetector.checkBuildPrerequisites();

        var gpuProbe = gpuDetector.detect();

        return new CudaEnvironmentStatus(
                paths,
                Instant.now(),
                executables,
                supportingScripts,
                buildPrerequisites,
                gpuProbe
        );
    }

    /**
     * Returns whether the CUDA simulation
     * prerequisites are currently available.
     */
    public boolean isSimulationReady() {

        return gpuProbe.isReady() &&

                isFileAvailable(
                        executables,
                        paths.getCudaContainmentExecutable()
                );
    }

    public boolean isGpuInformationReady() {

        return gpuProbe.isReady() &&

                isFileAvailable(
                        executables,
                        paths.getCudaDeviceInfoExecutable()
                );
    }

    public boolean isBenchmarkReady() {

        return isSimulationReady() &&

                isFileAvailable(
                        supportingScripts,
                        paths.getCudaBenchmarkScript()
                );
    }

    /**
     * Comparing previously recorded results
     * does not require a functioning GPU.
     */
    public boolean isOptimizationComparisonReady() {

        return isFileAvailable(
                supportingScripts,
                paths.getCudaComparisonScript()
        );
    }

    public boolean isDiagnosticsReady() {

        return isSimulationReady() &&

                isGpuInformationReady() &&

                isFileAvailable(
                        executables,
                        paths.getCpuReferenceExecutable()
                ) &&

                isFileAvailable(
                        executables,
                        paths.getCudaUtilityChecksExecutable()
                ) &&

                isFileAvailable(
                        supportingScripts,
                        paths.getCudaPropagationCheckScript()
                ) &&

                isFileAvailable(
                        supportingScripts,
                        paths.getCudaBenchmarkCheckScript()
                ) &&

                isFileAvailable(
                        supportingScripts,
                        paths.getCudaCsvCheckScript()
                ) &&

                isBenchmarkReady() &&

                areBuildPrerequisiteFilesReady();
    }

    /**
     * Checks known build prerequisite files.
     *
     * This does not establish compiler availability.
     */
    public boolean areBuildPrerequisiteFilesReady() {

        var requiredFiles = List.of(

                paths.getCudaBuildScript(),

                paths.getCudaDeviceInfoBuildScript(),

                paths.getScriptsDirectory()
                        .resolve("setup-cuda-env.cmd"),

                paths.getCudaDirectory()
                        .resolve("CudaContainment.cu"),

                paths.getCudaDirectory()
                        .resolve("CudaDeviceInfo.cu"),

                paths.getCudaDirectory()
                        .resolve("CudaUtils.h")
        );

        return requiredFiles.stream()
                .allMatch(path ->
                        isFileAvailable(
                                buildPrerequisites,
                                path
                        )
                );
    }

    /**
     * Evaluates one GUI feature using
     * the captured environment snapshot.
     */
    public FeatureStatus getFeatureStatus(
            Feature feature
    ) {

        Objects.requireNonNull(feature);

        return switch (feature) {

            case SIMULATION -> featureStatus(
                    feature,
                    isSimulationReady(),
                    "CUDA simulation prerequisites available.",
                    "CUDA simulation executable or GPU probe unavailable."
            );

            case GPU_INFORMATION -> featureStatus(
                    feature,
                    isGpuInformationReady(),
                    "CUDA device information successfully retrieved.",
                    "CUDA device information unavailable: "
                            + gpuProbe.message()
            );

            case BENCHMARK -> featureStatus(
                    feature,
                    isBenchmarkReady(),
                    "CUDA benchmark prerequisites available.",
                    "Simulation or benchmark script unavailable."
            );

            case OPTIMIZATION_COMPARISON -> featureStatus(
                    feature,
                    isOptimizationComparisonReady(),
                    "Performance comparison script available.",
                    "Performance comparison script unavailable."
            );

            case DIAGNOSTICS -> featureStatus(
                    feature,
                    isDiagnosticsReady(),
                    "Known CUDA diagnostic prerequisites available.",
                    "One or more CUDA diagnostic prerequisites unavailable."
            );

            case CUDA_BUILD -> featureStatus(
                    feature,
                    areBuildPrerequisiteFilesReady(),
                    "Known build prerequisite files available. "
                            + "Compiler verification is still required.",
                    "One or more CUDA build prerequisite files unavailable."
            );
        };
    }

    /**
     * Returns all feature statuses in
     * a consistent presentation order.
     */
    public List<FeatureStatus> getFeatureStatuses() {

        List<FeatureStatus> statuses =
                new ArrayList<>();

        for (Feature feature : Feature.values()) {

            statuses.add(
                    getFeatureStatus(feature)
            );
        }

        return List.copyOf(statuses);
    }

    /**
     * Returns the number of features with
     * their known prerequisites available.
     */
    public long getAvailableFeatureCount() {

        return getFeatureStatuses()
                .stream()
                .filter(FeatureStatus::available)
                .count();
    }

    public boolean areAllFeaturePrerequisitesAvailable() {

        return getFeatureStatuses()
                .stream()
                .allMatch(FeatureStatus::available);
    }

    /**
     * Combines the captured file inspection results.
     */
    public List<CudaExecutableDetector.FileCheck>
            getAllFileChecks() {

        List<CudaExecutableDetector.FileCheck> checks =
                new ArrayList<>();

        checks.addAll(executables);

        checks.addAll(supportingScripts);

        checks.addAll(buildPrerequisites);

        return List.copyOf(checks);
    }

    /**
     * Returns all unavailable resources.
     */
    public List<CudaExecutableDetector.FileCheck>
            getUnavailableFiles() {

        return getAllFileChecks()
                .stream()
                .filter(check ->
                        !check.isAvailable()
                )
                .toList();
    }

    /**
     * Collects messages suitable for
     * the future Swing diagnostics panel.
     */
    public List<String> getDiagnosticMessages() {

        List<String> messages =
                new ArrayList<>();

        if (!gpuProbe.isReady()) {

            messages.add(
                    "GPU: " + gpuProbe.message()
            );
        }

        for (var check : getUnavailableFiles()) {

            messages.add(
                    check.name()
                            + ": "
                            + check.message()
                            + " Path: "
                            + check.path()
            );
        }

        for (var feature : getFeatureStatuses()) {

            if (!feature.available()) {

                messages.add(
                        feature.feature()
                                + ": "
                                + feature.message()
                );
            }
        }

        return List.copyOf(messages);
    }

    /**
     * Produces a readable environment report.
     */
    public String getSummary() {

        StringBuilder summary =
                new StringBuilder();

        summary.append(
                "=== CYBERSHIELD CUDA ENVIRONMENT ===\n"
        );

        summary.append("Project root: ")
                .append(paths.getProjectRoot())
                .append('\n');

        summary.append("Checked at: ")
                .append(checkedAt)
                .append('\n');

        summary.append("GPU probe: ")
                .append(gpuProbe.status())
                .append('\n');

        summary.append("CUDA devices: ")
                .append(gpuProbe.deviceCount())
                .append('\n');

        summary.append(
                "\n=== FEATURE PREREQUISITES ===\n"
        );

        for (FeatureStatus feature :
                getFeatureStatuses()) {

            summary.append(
                    String.format(
                            "%-28s %s%n",
                            feature.feature(),
                            feature.available()
                                    ? "AVAILABLE"
                                    : "UNAVAILABLE"
                    )
            );
        }

        summary.append("\nAvailable features: ")
                .append(getAvailableFeatureCount())
                .append("/")
                .append(Feature.values().length)
                .append('\n');

        summary.append("Unavailable files: ")
                .append(getUnavailableFiles().size())
                .append('\n');

        summary.append(
                "\n=== DIAGNOSTIC MESSAGES ===\n"
        );

        var diagnostics = getDiagnosticMessages();

        if (diagnostics.isEmpty()) {

            summary.append(
                    "No detected prerequisite issues.\n"
            );

        } else {

            for (String message : diagnostics) {

                summary.append("- ")
                        .append(message)
                        .append('\n');
            }
        }

        return summary.toString();
    }

    private static boolean isFileAvailable(
            List<CudaExecutableDetector.FileCheck> checks,
            Path requiredPath
    ) {

        return checks.stream()
                .anyMatch(check ->

                        check.path().equals(requiredPath) &&

                        check.isAvailable()
                );
    }

    private static FeatureStatus featureStatus(
            Feature feature,
            boolean available,
            String successMessage,
            String failureMessage
    ) {

        return new FeatureStatus(
                feature,
                available,
                available
                        ? successMessage
                        : failureMessage
        );
    }
}
