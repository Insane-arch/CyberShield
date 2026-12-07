
package cybershield;

import java.io.IOException;
import java.time.Instant;
import java.util.Objects;

/**
 * CyberShield - CUDA Device Information Service
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 *
 * Integrates live GPU detection and structured
 * device information parsing.
 */
public final class CudaDeviceInfoService {

    public enum Status {
        READY,
        GPU_UNAVAILABLE,
        PARSING_FAILED
    }

    public record Result(
            Status status,
            Instant checkedAt,
            CudaGpuDetector.ProbeResult probe,
            CudaDeviceInfo.Inventory inventory,
            String message
    ) {

        public Result {

            Objects.requireNonNull(status);
            Objects.requireNonNull(checkedAt);
            Objects.requireNonNull(probe);
            Objects.requireNonNull(message);

            if (status == Status.READY) {

                if (inventory == null ||
                        !probe.isReady() ||
                        !inventory.hasDevices() ||
                        inventory.deviceCount() !=
                                probe.deviceCount()) {

                    throw new IllegalArgumentException(
                            "Inconsistent successful GPU result."
                    );
                }

            } else if (inventory != null) {

                throw new IllegalArgumentException(
                        "Failed result cannot contain an inventory."
                );
            }
        }

        public boolean isReady() {
            return status == Status.READY;
        }

        public int deviceCount() {
            return inventory == null
                    ? 0
                    : inventory.deviceCount();
        }

        public String getRawOutput() {
            return probe.getRawOutput();
        }

        public String getRawError() {
            return probe.getRawError();
        }

        public CudaDeviceInfo getDevice(int index) {

            if (!isReady()) {

                throw new IllegalStateException(
                        "GPU information is unavailable."
                );
            }

            return inventory.getDevice(index);
        }

        public String getSummary() {

            StringBuilder summary = new StringBuilder();

            summary.append(
                    "=== CYBERSHIELD GPU INFORMATION SERVICE ===\n"
            );

            summary.append("Status: ")
                    .append(status)
                    .append('\n');

            summary.append("Checked at: ")
                    .append(checkedAt)
                    .append('\n');

            summary.append("Message: ")
                    .append(message)
                    .append('\n');

            if (isReady()) {

                summary.append("CUDA runtime: ")
                        .append(inventory.runtimeVersion())
                        .append('\n');

                summary.append("CUDA driver API: ")
                        .append(inventory.driverApiVersion())
                        .append('\n');

                summary.append("Detected devices: ")
                        .append(deviceCount())
                        .append('\n');

                for (CudaDeviceInfo device :
                        inventory.devices()) {

                    summary.append('\n')
                            .append(device.getSummary());
                }
            }

            return summary.toString();
        }
    }

    private final CudaGpuDetector detector;

    private final CudaDeviceInfoParser parser;

    public CudaDeviceInfoService(ProjectPaths paths) {

        Objects.requireNonNull(paths);

        detector = new CudaGpuDetector(paths);

        parser = new CudaDeviceInfoParser();
    }

    public CudaDeviceInfoService() {

        this(ProjectPaths.discover());
    }

    /**
     * Retrieves current GPU information.
     *
     * Must execute outside the Swing event
     * dispatch thread.
     */
    public Result retrieve()
            throws InterruptedException {

        return evaluate(detector.detect());
    }

    /**
     * Converts an existing GPU probe into
     * a structured service result.
     *
     * Avoids unnecessary repeated native execution
     * when a probe has already been performed.
     */
    public Result evaluate(
            CudaGpuDetector.ProbeResult probe
    ) {

        Objects.requireNonNull(probe);

        if (!probe.isReady()) {

            return new Result(
                    Status.GPU_UNAVAILABLE,
                    Instant.now(),
                    probe,
                    null,
                    probe.message()
            );
        }

        try {

            CudaDeviceInfo.Inventory inventory =
                    parser.parse(probe.getRawOutput());

            if (inventory.deviceCount() !=
                    probe.deviceCount()) {

                throw new IllegalArgumentException(
                        "GPU inventory and probe counts differ."
                );
            }

            return new Result(
                    Status.READY,
                    Instant.now(),
                    probe,
                    inventory,
                    "GPU specifications retrieved successfully."
            );

        } catch (IllegalArgumentException exception) {

            return new Result(
                    Status.PARSING_FAILED,
                    Instant.now(),
                    probe,
                    null,
                    "Unable to parse GPU information: "
                            + exception.getMessage()
            );
        }
    }

    /**
     * Retrieves GPU specifications and throws
     * an exception when information is unavailable.
     */
    public CudaDeviceInfo.Inventory retrieveChecked()
            throws IOException, InterruptedException {

        Result result = retrieve();

        if (!result.isReady()) {

            throw new IOException(result.message());
        }

        return result.inventory();
    }
}
