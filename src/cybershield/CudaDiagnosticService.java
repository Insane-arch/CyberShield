package cybershield;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static cybershield.CudaDiagnosticResult.Check;
import static cybershield.CudaDiagnosticResult.Status;

final class CudaDiagnosticService {
    private final ProjectPaths paths;
    private final NativeProcessExecutor executor = new NativeProcessExecutor();

    CudaDiagnosticService(ProjectPaths paths) {
        this.paths = paths;
    }

    CudaDiagnosticResult run(Check check) throws InterruptedException {
        long started = System.nanoTime();
        if (check == Check.ENVIRONMENT) {
            if (Distribution.BUNDLED) {
                try {
                    String verified = DependencyDiagnostics.integrity(Distribution.RESOURCES.getParent());
                    return new CudaDiagnosticResult(check, verified.endsWith(" application files verified") ? Status.PASSED : Status.FAILED,
                            elapsed(started), verified, "Run GPU information and CPU/GPU simulation to verify the driver.");
                } catch (Exception e) {
                    return new CudaDiagnosticResult(check, Status.UNAVAILABLE, elapsed(started),
                            "Cannot check bundled files. Restore the complete package.", e.toString());
                }
            }
            var environment = CudaEnvironmentStatus.detect(paths);
            var status = environment.areAllFeaturePrerequisitesAvailable() ? Status.PASSED : Status.UNAVAILABLE;
            return new CudaDiagnosticResult(check, status, elapsed(started),
                    environment.getAvailableFeatureCount() + " of " + environment.getFeatureStatuses().size()
                            + " features have their required components.",
                    environment.getSummary());
        }

        List<String> command = command(check);
        var resource = new CudaExecutableDetector(paths).inspect(check.toString(), Path.of(command.get(0)), true);
        if (!resource.isAvailable()) {
            String buildScript = check == Check.GPU_INVENTORY ? "build-cuda-device-info.cmd" : "build-cuda.cmd";
            String problem = CudaDependencies.problem(resource, "Build it with scripts\\" + buildScript + ".");
            return new CudaDiagnosticResult(check, Status.UNAVAILABLE, elapsed(started),
                    problem.lines().findFirst().orElseThrow(), problem);
        }
        try {
            var result = executor.executeChecked(command, paths.getProjectRoot(), Duration.ofSeconds(30));
            try {
                String detail = CudaDiagnosticOutput.describe(check, result.getStandardOutput());
                return new CudaDiagnosticResult(check, Status.PASSED, result.getDuration(), detail, output(result));
            } catch (IllegalArgumentException failure) {
                return new CudaDiagnosticResult(check, Status.FAILED, result.getDuration(),
                        "Could not verify native output. " + failure.getMessage(), output(result));
            }
        } catch (NativeProcessExecutor.NativeProcessException failure) {
            return new CudaDiagnosticResult(check, Status.FAILED, failure.getResult().getDuration(),
                    "Native check exited with code " + failure.getExitCode() + ".", output(failure.getResult()));
        } catch (IOException failure) {
            return new CudaDiagnosticResult(check, Status.FAILED, elapsed(started),
                    failure.getMessage(), "");
        }
    }

    private List<String> command(Check check) {
        return switch (check) {
            case GPU_INVENTORY -> List.of(paths.getCudaDeviceInfoExecutable().toString());
            case CUDA_SIMULATION -> new CudaCommandBuilder(paths).build(new CudaSimulationConfig(3, 0, 32));
            case CPU_REFERENCE -> List.of(paths.getCpuReferenceExecutable().toString());
            case CUDA_UTILITIES -> List.of(paths.getCudaUtilityChecksExecutable().toString());
            case ENVIRONMENT -> throw new IllegalArgumentException("Environment check does not use a single command.");
        };
    }

    private static Duration elapsed(long started) {
        return Duration.ofNanos(System.nanoTime() - started);
    }

    private static String output(NativeProcessResult result) {
        if (!result.hasStandardError()) {
            return result.getStandardOutput();
        }
        return result.getStandardOutput() + System.lineSeparator() + "Standard error"
                + System.lineSeparator() + result.getStandardError();
    }
}
