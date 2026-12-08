package cybershield;

import java.time.Duration;
import java.util.Objects;

record CudaDiagnosticResult(Check check, Status status, Duration elapsed, String detail, String output) {
    enum Status { PASSED, FAILED, UNAVAILABLE }

    enum Check {
        ENVIRONMENT("Environment prerequisites"),
        GPU_INVENTORY("GPU information"),
        CUDA_SIMULATION("CPU/GPU simulation"),
        CPU_REFERENCE("CPU reference checks"),
        CUDA_UTILITIES("CUDA utility checks");

        private final String label;

        Check(String label) {
            this.label = label;
        }

        @Override public String toString() {
            return label;
        }
    }

    CudaDiagnosticResult {
        Objects.requireNonNull(check);
        Objects.requireNonNull(status);
        Objects.requireNonNull(elapsed);
        Objects.requireNonNull(output);
        if (elapsed.isNegative()) {
            throw new IllegalArgumentException("Diagnostic elapsed time must be nonnegative.");
        }
        if (detail == null || detail.isBlank()) {
            throw new IllegalArgumentException("Diagnostic detail must not be blank.");
        }
    }
}
