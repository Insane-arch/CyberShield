
package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * CyberShield - CUDA Executable Detector
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 *
 * Checks native executables and supporting
 * scripts before CUDA functionality is used.
 */
public final class CudaExecutableDetector {

    public enum Status {

        AVAILABLE,
        MISSING,
        NOT_REGULAR_FILE,
        EMPTY_FILE,
        NOT_READABLE,
        NOT_EXECUTABLE,
        ACCESS_ERROR
    }

    /**
     * Immutable result of an individual
     * file availability inspection.
     */
    public record FileCheck(
            String name,
            Path path,
            Status status,
            long size,
            String message
    ) {

        public boolean isAvailable() {

            return status == Status.AVAILABLE;
        }
    }

    private final ProjectPaths paths;

    public CudaExecutableDetector(
            ProjectPaths paths
    ) {

        this.paths = Objects.requireNonNull(
                paths,
                "Project paths must not be null."
        );
    }

    /**
     * Inspects an executable or supporting
     * file without launching it.
     */
    public FileCheck inspect(
            String name,
            Path path,
            boolean executableRequired
    ) {

        Objects.requireNonNull(name);
        Objects.requireNonNull(path);

        Path resolved = path
                .toAbsolutePath()
                .normalize();

        try {

            if (Files.notExists(resolved)) {

                return new FileCheck(
                        name,
                        resolved,
                        Status.MISSING,
                        0,
                        "Required file is missing."
                );
            }

            if (!Files.exists(resolved)) {

                return new FileCheck(
                        name,
                        resolved,
                        Status.ACCESS_ERROR,
                        0,
                        "File existence could not be determined."
                );
            }

            if (!Files.isRegularFile(resolved)) {

                return new FileCheck(
                        name,
                        resolved,
                        Status.NOT_REGULAR_FILE,
                        0,
                        "Path is not a regular file."
                );
            }

            long size = Files.size(resolved);

            if (size == 0) {

                return new FileCheck(
                        name,
                        resolved,
                        Status.EMPTY_FILE,
                        size,
                        "File is empty."
                );
            }

            if (!Files.isReadable(resolved)) {

                return new FileCheck(
                        name,
                        resolved,
                        Status.NOT_READABLE,
                        size,
                        "File is not readable."
                );
            }

            if (executableRequired &&
                    !Files.isExecutable(resolved)) {

                return new FileCheck(
                        name,
                        resolved,
                        Status.NOT_EXECUTABLE,
                        size,
                        "File does not have execution access."
                );
            }

            return new FileCheck(
                    name,
                    resolved,
                    Status.AVAILABLE,
                    size,
                    "File is available."
            );

        } catch (IOException | SecurityException e) {

            return new FileCheck(
                    name,
                    resolved,
                    Status.ACCESS_ERROR,
                    0,
                    "Unable to inspect file: " +
                            e.getMessage()
            );
        }
    }

    public FileCheck checkContainmentExecutable() {

        return inspect(
                "CUDA Containment",
                paths.getCudaContainmentExecutable(),
                true
        );
    }

    public FileCheck checkDeviceInfoExecutable() {

        return inspect(
                "CUDA Device Information",
                paths.getCudaDeviceInfoExecutable(),
                true
        );
    }

    public FileCheck checkCpuReferenceExecutable() {

        return inspect(
                "CPU Reference Checks",
                paths.getCpuReferenceExecutable(),
                true
        );
    }

    public FileCheck checkCudaUtilityExecutable() {

        return inspect(
                "CUDA Utility Checks",
                paths.getCudaUtilityChecksExecutable(),
                true
        );
    }

    /**
     * Inspects all currently required
     * native CUDA executables.
     */
    public List<FileCheck> checkExecutables() {

        return List.of(
                checkContainmentExecutable(),
                checkDeviceInfoExecutable(),
                checkCpuReferenceExecutable(),
                checkCudaUtilityExecutable()
        );
    }

    /**
     * Inspects supporting PowerShell scripts.
     *
     * Execution permission is not required
     * because PowerShell reads these scripts.
     */
    public List<FileCheck> checkSupportingScripts() {

        return List.of(
                inspect(
                        "CUDA Benchmark",
                        paths.getCudaBenchmarkScript(),
                        false
                ),

                inspect(
                        "CUDA Performance Comparison",
                        paths.getCudaComparisonScript(),
                        false
                ),

                inspect(
                        "CUDA Propagation Checks",
                        paths.getCudaPropagationCheckScript(),
                        false
                ),

                inspect(
                        "CUDA Benchmark Checks",
                        paths.getCudaBenchmarkCheckScript(),
                        false
                ),

                inspect(
                        "CUDA CSV Checks",
                        paths.getCudaCsvCheckScript(),
                        false
                )
        );
    }

    /**
     * Checks the source files and scripts
     * required for initiating CUDA builds.
     *
     * Compiler availability is checked
     * separately by the build scripts.
     */
    public List<FileCheck> checkBuildPrerequisites() {

        return List.of(
                inspect(
                        "CUDA Build Script",
                        paths.getCudaBuildScript(),
                        false
                ),

                inspect(
                        "Device Information Build Script",
                        paths.getCudaDeviceInfoBuildScript(),
                        false
                ),

                inspect(
                        "CUDA Environment Setup",
                        paths.getScriptsDirectory()
                                .resolve("setup-cuda-env.cmd"),
                        false
                ),

                inspect(
                        "CUDA Containment Source",
                        paths.getCudaDirectory()
                                .resolve("CudaContainment.cu"),
                        false
                ),

                inspect(
                        "CUDA Device Information Source",
                        paths.getCudaDirectory()
                                .resolve("CudaDeviceInfo.cu"),
                        false
                ),

                inspect(
                        "Shared CUDA Utilities",
                        paths.getCudaDirectory()
                                .resolve("CudaUtils.h"),
                        false
                )
        );
    }

    public boolean isSimulationExecutableAvailable() {

        return checkContainmentExecutable()
                .isAvailable();
    }

    public boolean isDeviceInfoExecutableAvailable() {

        return checkDeviceInfoExecutable()
                .isAvailable();
    }

    public boolean areDiagnosticExecutablesAvailable() {

        return checkExecutables()
                .stream()
                .allMatch(FileCheck::isAvailable);
    }

    public boolean isBenchmarkAvailable() {

        return isSimulationExecutableAvailable() &&

                inspect(
                        "CUDA Benchmark",
                        paths.getCudaBenchmarkScript(),
                        false
                ).isAvailable();
    }

    public boolean isComparisonScriptAvailable() {

        return inspect(
                "CUDA Performance Comparison",
                paths.getCudaComparisonScript(),
                false
        ).isAvailable();
    }

    public boolean areBuildPrerequisiteFilesAvailable() {

        return checkBuildPrerequisites()
                .stream()
                .allMatch(FileCheck::isAvailable);
    }
}
