
package cybershield;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * CyberShield - Project Path Discovery
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 *
 * Automatically discovers the CyberShield
 * project directory and resolves paths to
 * native executables and supporting scripts.
 */
public final class ProjectPaths {

    private final Path projectRoot;

    private ProjectPaths(Path projectRoot) {

        this.projectRoot = projectRoot
                .toAbsolutePath()
                .normalize();
    }

    /**
     * Discovers the project root starting
     * from the current working directory.
     */
    public static ProjectPaths discover() {

        if (Distribution.BUNDLED) return new ProjectPaths(Distribution.RESOURCES);
        if (Boolean.getBoolean("cybershield.packaged")) {
            String configured=DesktopPreferences.project();
            if (!configured.isBlank() && isProjectRoot(Path.of(configured))) return new ProjectPaths(Path.of(configured));
            return new ProjectPaths(HistoryStore.forUser().directory().getParent());
        }
        return discover(Path.of("."));
    }

    /**
     * Searches upward from the supplied
     * directory until the CyberShield
     * project root is located.
     */
    public static ProjectPaths discover(
            Path startingPath
    ) {

        Objects.requireNonNull(
                startingPath,
                "Starting path must not be null."
        );

        Path current = startingPath
                .toAbsolutePath()
                .normalize();

        if (!Files.exists(current)) {

            throw new IllegalArgumentException(
                    "Starting path does not exist: "
                            + current
            );
        }

        if (!Files.isDirectory(current)) {

            current = current.getParent();
        }

        while (current != null) {

            if (isProjectRoot(current)) {

                return new ProjectPaths(current);
            }

            current = current.getParent();
        }

        throw new IllegalStateException(
                "Unable to locate the CyberShield project root."
                        + System.lineSeparator()
                        + "Search started from: "
                        + startingPath
                                .toAbsolutePath()
                                .normalize()
        );
    }

    /**
     * Identifies the project root using
     * existing source files and build scripts.
     *
     * Git metadata and compiled executables
     * are not required for root discovery.
     */
    public static boolean isProjectRoot(
            Path directory
    ) {

        Objects.requireNonNull(
                directory,
                "Directory must not be null."
        );

        return Files.isDirectory(directory) &&

                Files.isRegularFile(
                        directory.resolve(
                                "src/cybershield/CyberShieldGUI.java"
                        )
                ) &&

                Files.isRegularFile(
                        directory.resolve(
                                "cuda/CudaContainment.cu"
                        )
                ) &&

                Files.isRegularFile(
                        directory.resolve(
                                "scripts/build-cuda.cmd"
                        )
                );
    }

    public Path getProjectRoot() {

        return projectRoot;
    }

    public Path getSourceDirectory() {

        return projectRoot.resolve("src");
    }

    public Path getCudaDirectory() {

        return projectRoot.resolve("cuda");
    }

    public Path getOutputDirectory() {

        return (Distribution.BUNDLED ? Distribution.DATA : projectRoot).resolve("out");
    }

    public Path getScriptsDirectory() {

        return projectRoot.resolve("scripts");
    }

    public Path getDocumentationDirectory() {

        return projectRoot.resolve("docs");
    }

    public Path getScreenshotDirectory() {

        return getDocumentationDirectory()
                .resolve("screenshots");
    }

    public Path getCudaContainmentExecutable() {

        return projectRoot.resolve("out")
                .resolve("CudaContainment.exe");
    }

    public Path getCudaDeviceInfoExecutable() {

        return projectRoot.resolve("out")
                .resolve("CudaDeviceInfo.exe");
    }

    public Path getCpuReferenceExecutable() {

        return projectRoot.resolve("out")
                .resolve("CpuReferenceChecks.exe");
    }

    public Path getCudaUtilityChecksExecutable() {

        return projectRoot.resolve("out")
                .resolve("CudaUtilsChecks.exe");
    }

    public Path getCudaBuildScript() {

        return getScriptsDirectory()
                .resolve("build-cuda.cmd");
    }

    public Path getCudaDeviceInfoBuildScript() {

        return getScriptsDirectory()
                .resolve("build-cuda-device-info.cmd");
    }

    public Path getCudaBenchmarkScript() {

        return getScriptsDirectory()
                .resolve("benchmark-cuda.ps1");
    }

    public Path getCudaComparisonScript() {

        return getScriptsDirectory()
                .resolve("compare-cuda-performance.ps1");
    }

    public Path getCudaPropagationCheckScript() {

        return getScriptsDirectory()
                .resolve("check-cuda-propagation.ps1");
    }

    public Path getCudaBenchmarkCheckScript() {

        return getScriptsDirectory()
                .resolve("check-cuda-benchmark.ps1");
    }

    public Path getCudaCsvCheckScript() {

        return getScriptsDirectory()
                .resolve("check-cuda-csv.ps1");
    }

    @Override
    public String toString() {

        return "ProjectPaths{" +
                "projectRoot=" + projectRoot +
                '}';
    }
}
