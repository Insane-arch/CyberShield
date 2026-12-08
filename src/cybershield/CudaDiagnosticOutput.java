package cybershield;

import java.util.regex.Pattern;

import static cybershield.CudaDiagnosticResult.Check;

final class CudaDiagnosticOutput {
    private static final Pattern CPU_CHECKS = Pattern.compile("All ([1-9][0-9]*) CPU reference checks passed\\.");
    private static final Pattern UTILITY_TOTAL = Pattern.compile("Total checks:\\s+([1-9][0-9]*)");
    private static final Pattern UTILITY_PASSED = Pattern.compile("Passed:\\s+([1-9][0-9]*)");

    private CudaDiagnosticOutput() {}

    static String describe(Check check, String output) {
        return switch (check) {
            case GPU_INVENTORY -> {
                var inventory = new CudaDeviceInfoParser().parse(output);
                if (!inventory.hasDevices()) {
                    throw new IllegalArgumentException("No CUDA GPUs were reported.");
                }
                yield inventory.deviceCount() + " CUDA device(s). Runtime " + inventory.runtimeVersion() + ".";
            }
            case CUDA_SIMULATION -> {
                var simulation = CudaSimulationOutputParser.parse(output);
                yield simulation.scenarios().size() + " CPU/GPU scenario checks passed on "
                        + simulation.geometry().deviceName() + ".";
            }
            case CPU_REFERENCE -> count(output, CPU_CHECKS) + " CPU reference checks passed.";
            case CUDA_UTILITIES -> {
                String total = count(output, UTILITY_TOTAL);
                boolean footer = output.lines().anyMatch("ALL CUDA UTILITY CHECKS PASSED"::equals);
                boolean noFailures = output.lines().map(String::strip).anyMatch(line -> line.matches("Failed:\\s+0"));
                if (!footer || !noFailures || !total.equals(count(output, UTILITY_PASSED))) {
                    throw new IllegalArgumentException("CUDA utility check totals did not report a full pass.");
                }
                yield total + " CUDA utility checks passed.";
            }
            case ENVIRONMENT -> throw new IllegalArgumentException("Environment output is already structured.");
        };
    }

    private static String count(String output, Pattern pattern) {
        for (String line : output.lines().toList()) {
            var match = pattern.matcher(line.strip());
            if (match.matches()) {
                return match.group(1);
            }
        }
        throw new IllegalArgumentException("The native check did not report the expected completion count.");
    }
}
