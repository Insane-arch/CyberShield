
package cybershield;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CyberShield - CUDA GPU Availability Detector
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 *
 * Performs live CUDA hardware detection using
 * the existing native device information utility.
 */
public final class CudaGpuDetector {

    public static final Duration PROBE_TIMEOUT =
            Duration.ofSeconds(30);

    private static final Pattern DEVICE_COUNT_PATTERN =
            Pattern.compile(
                    "(?m)^[\\t ]*CUDA devices detected:"
                    + "[\\t ]*(\\d+)[\\t ]*\\r?$"
            );

    private static final Pattern SUCCESS_PATTERN =
            Pattern.compile(
                    "(?m)^[\\t ]*GPU INFORMATION "
                    + "RETRIEVAL PASSED[\\t ]*\\r?$"
            );

    public enum Status {

        READY,
        DEVICE_INFO_UNAVAILABLE,
        NO_CUDA_DEVICE,
        EXECUTION_FAILED,
        INVALID_OUTPUT,
        TIMEOUT
    }

    /**
     * Structured result of a live GPU probe.
     *
     * Device count -1 indicates an unknown count.
     *
     * Process result may be null when execution
     * could not start or did not complete.
     */
    public record ProbeResult(
            Status status,
            int deviceCount,
            String message,
            NativeProcessResult processResult
    ) {

        public ProbeResult {

            Objects.requireNonNull(status);
            Objects.requireNonNull(message);

            if (deviceCount < -1) {

                throw new IllegalArgumentException(
                        "Invalid CUDA device count."
                );
            }
        }

        public boolean isReady() {

            return status == Status.READY;
        }

        public boolean hasDetectedDevices() {

            return deviceCount > 0;
        }

        public boolean hasProcessResult() {

            return processResult != null;
        }

        public String getRawOutput() {

            return processResult == null
                    ? ""
                    : processResult.getStandardOutput();
        }

        public String getRawError() {

            return processResult == null
                    ? ""
                    : processResult.getStandardError();
        }
    }

    private final ProjectPaths paths;

    private final NativeProcessExecutor executor;

    private final CudaExecutableDetector fileDetector;

    public CudaGpuDetector(ProjectPaths paths) {

        this.paths = Objects.requireNonNull(
                paths,
                "Project paths must not be null."
        );

        this.executor = new NativeProcessExecutor();

        this.fileDetector =
                new CudaExecutableDetector(paths);
    }

    /**
     * Performs a live CUDA device probe.
     *
     * This method must not execute on the
     * Swing event dispatch thread.
     */
    public ProbeResult detect()
            throws InterruptedException {

        var executable =
                fileDetector.checkDeviceInfoExecutable();

        if (!executable.isAvailable()) {

            return new ProbeResult(
                    Status.DEVICE_INFO_UNAVAILABLE,
                    -1,
                    executable.message()
                            + " Path: "
                            + executable.path(),
                    null
            );
        }

        try {

            NativeProcessResult result =
                    executor.execute(
                            List.of(
                                    paths
                                        .getCudaDeviceInfoExecutable()
                                        .toString()
                            ),
                            paths.getProjectRoot(),
                            PROBE_TIMEOUT
                    );

            return evaluate(result);

        } catch (
                NativeProcessExecutor
                        .NativeProcessTimeoutException e
        ) {

            return new ProbeResult(
                    Status.TIMEOUT,
                    -1,
                    e.getMessage(),
                    null
            );

        } catch (IOException e) {

            return new ProbeResult(
                    Status.EXECUTION_FAILED,
                    -1,
                    e.getMessage(),
                    null
            );
        }
    }

    /**
     * Evaluates a completed device information
     * process using exit status and output markers.
     *
     * Exposed separately to support deterministic
     * regression testing with simulated results.
     */
    public static ProbeResult evaluate(
            NativeProcessResult result
    ) {

        Objects.requireNonNull(
                result,
                "Process result must not be null."
        );

        String output = result.getStandardOutput();

        int deviceCount = parseDeviceCount(output);

        boolean successMarker =
                SUCCESS_PATTERN.matcher(output).find();

        if (deviceCount == 0 && !successMarker) {

            return new ProbeResult(
                    Status.NO_CUDA_DEVICE,
                    0,
                    "No CUDA-capable device was reported.",
                    result
            );
        }

        if (!result.isSuccessful()) {

            return new ProbeResult(
                    Status.EXECUTION_FAILED,
                    deviceCount,
                    buildFailureMessage(result),
                    result
            );
        }

        if (deviceCount < 1 || !successMarker) {

            return new ProbeResult(
                    Status.INVALID_OUTPUT,
                    deviceCount,
                    "CUDA device information output "
                            + "is incomplete or inconsistent.",
                    result
            );
        }

        return new ProbeResult(
                Status.READY,
                deviceCount,
                "CUDA device information successfully "
                        + "retrieved for "
                        + deviceCount
                        + " device(s).",
                result
        );
    }

    /**
     * Extracts the reported CUDA device count.
     *
     * Missing, malformed and duplicate count
     * records are treated as unknown.
     */
    private static int parseDeviceCount(
            String output
    ) {

        Matcher matcher =
                DEVICE_COUNT_PATTERN.matcher(output);

        if (!matcher.find()) {

            return -1;
        }

        String value = matcher.group(1);

        if (matcher.find()) {

            return -1;
        }

        try {

            return Integer.parseInt(value);

        } catch (NumberFormatException e) {

            return -1;
        }
    }

    /**
     * Produces a concise diagnostic message
     * while preserving complete process output.
     */
    private static String buildFailureMessage(
            NativeProcessResult result
    ) {

        String details =
                result.getStandardError().strip();

        if (details.isBlank()) {

            details =
                    result.getStandardOutput().strip();
        }

        if (details.isBlank()) {

            details =
                    "No diagnostic output was provided.";
        }

        if (details.length() > 500) {

            details =
                    details.substring(0, 500) + "...";
        }

        return "CUDA hardware probe failed "
                + "with exit code "
                + result.getExitCode()
                + "."
                + System.lineSeparator()
                + details;
    }
}
