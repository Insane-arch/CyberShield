
package cybershield;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * CyberShield - CUDA Device Information Parser
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 *
 * Converts native CUDA device information
 * into structured Java device specifications.
 */
public final class CudaDeviceInfoParser {

    private static final Pattern DEVICE_HEADER =
            Pattern.compile("GPU DEVICE (\\d+)");

    private static final Pattern BLOCK_CONFIGURATION =
            Pattern.compile("(\\d+) threads per block:\\s*(.+)");

    private static final List<Integer> BLOCK_SIZES =
            List.of(32, 64, 128, 256, 512, 1024);

    public CudaDeviceInfo.Inventory parse(String output) {

        Objects.requireNonNull(output);

        if (output.isBlank()) {
            throw new IllegalArgumentException(
                    "GPU information output is empty."
            );
        }

        Map<String, String> global = new HashMap<>();

        List<CudaDeviceInfo> devices = new ArrayList<>();

        Map<String, String> fields = null;

        Map<Integer, Boolean> blocks = null;

        int currentIndex = -1;

        boolean success = false;

        for (String rawLine : output.lines().toList()) {

            String line = rawLine.strip();

            if (line.isEmpty()) {
                continue;
            }

            if (line.equals("GPU INFORMATION RETRIEVAL PASSED")) {

                if (success) {
                    throw new IllegalArgumentException(
                            "Duplicate success marker."
                    );
                }

                success = true;
                continue;
            }

            var header = DEVICE_HEADER.matcher(line);

            if (header.matches()) {

                if (success) {
                    throw new IllegalArgumentException(
                            "Unexpected device after success marker."
                    );
                }

                if (fields != null) {

                    devices.add(
                            buildDevice(
                                    currentIndex,
                                    fields,
                                    blocks
                            )
                    );
                }

                currentIndex = integer(header.group(1));

                fields = new HashMap<>();

                blocks = new TreeMap<>();

                continue;
            }

            var block = BLOCK_CONFIGURATION.matcher(line);

            if (block.matches()) {

                if (blocks == null || success) {
                    throw new IllegalArgumentException(
                            "Unexpected block configuration."
                    );
                }

                int size = integer(block.group(1));

                if (!BLOCK_SIZES.contains(size)) {
                    throw new IllegalArgumentException(
                            "Invalid block configuration: " + size
                    );
                }

                String status = block.group(2).strip();

                boolean supported = switch (status) {

                    case "HARDWARE SUPPORTED" -> true;

                    case "HARDWARE NOT SUPPORTED",
                         "NOT HARDWARE SUPPORTED",
                         "HARDWARE UNSUPPORTED",
                         "NOT SUPPORTED" -> false;

                    default -> throw new IllegalArgumentException(
                            "Unknown block status: " + status
                    );
                };

                if (blocks.putIfAbsent(size, supported) != null) {

                    throw new IllegalArgumentException(
                            "Duplicate block configuration: " + size
                    );
                }

                continue;
            }

            int separator = line.indexOf(':');

            if (separator < 0) {
                continue;
            }

            String key = line.substring(0, separator).strip();

            String value = line.substring(separator + 1).strip();

            if (success) {
                throw new IllegalArgumentException(
                        "Unexpected field after success marker: " + key
                );
            }

            Map<String, String> target =
                    fields == null ? global : fields;

            if (target.putIfAbsent(key, value) != null) {

                throw new IllegalArgumentException(
                        "Duplicate GPU information field: " + key
                );
            }
        }

        if (!success) {

            throw new IllegalArgumentException(
                    "GPU retrieval success marker is missing."
            );
        }

        if (fields != null) {

            devices.add(
                    buildDevice(currentIndex, fields, blocks)
            );
        }

        int expectedCount = integer(
                required(global, "CUDA devices detected")
        );

        if (expectedCount < 1 ||
                expectedCount != devices.size()) {

            throw new IllegalArgumentException(
                    "CUDA device count mismatch."
            );
        }

        return new CudaDeviceInfo.Inventory(

                version(required(
                        global,
                        "CUDA runtime version"
                )),

                version(required(
                        global,
                        "CUDA driver API version"
                )),

                devices
        );
    }

    private CudaDeviceInfo buildDevice(
            int index,
            Map<String, String> fields,
            Map<Integer, Boolean> blocks
    ) {

        var memory = new CudaDeviceInfo.MemorySpecifications(

                quantity(fields, "Total global memory", "GiB"),

                quantity(fields, "Available memory", "MiB"),

                quantity(fields, "Used memory", "MiB"),

                quantity(fields, "Memory usage", "%"),

                quantity(fields, "Shared memory per block", "KiB"),

                quantity(fields, "Constant memory", "KiB"),

                integerUnit(
                        fields,
                        "Memory bus width",
                        "bits"
                ),

                quantity(fields, "L2 cache", "MiB")
        );

        var limits = new CudaDeviceInfo.ExecutionLimits(

                integer(required(
                        fields, "Streaming multiprocessors"
                )),

                integer(required(fields, "Warp size")),

                integer(required(
                        fields, "Maximum threads per block"
                )),

                integer(required(
                        fields, "Maximum threads per SM"
                )),

                longInteger(required(
                        fields, "Theoretical resident thread limit"
                )),

                integer(required(fields, "Registers per block")),

                dimensions(required(
                        fields, "Maximum block dimensions"
                )),

                dimensions(required(
                        fields, "Maximum grid dimensions"
                ))
        );

        var capabilities = new CudaDeviceInfo.Capabilities(

                yesNo(fields, "Concurrent kernels"),

                yesNo(fields, "Unified addressing"),

                yesNo(fields, "Managed memory"),

                integer(required(
                        fields, "Asynchronous copy engines"
                )),

                yesNo(fields, "Integrated GPU")
        );

        if (!blocks.keySet().containsAll(BLOCK_SIZES)) {

            throw new IllegalArgumentException(
                    "Incomplete CUDA block configuration data."
            );
        }

        for (var entry : blocks.entrySet()) {

            boolean expected =
                    entry.getKey() <=
                    limits.maximumThreadsPerBlock();

            if (entry.getValue() != expected) {

                throw new IllegalArgumentException(
                        "Inconsistent block support: "
                                + entry.getKey()
                );
            }
        }

        List<Integer> supported = blocks.entrySet()
                .stream()
                .filter(Map.Entry::getValue)
                .map(Map.Entry::getKey)
                .toList();

        return new CudaDeviceInfo(

                index,

                required(fields, "GPU name"),

                version(required(fields, "Compute capability")),

                required(fields, "Compilation architecture"),

                memory,

                limits,

                capabilities,

                supported
        );
    }

    private static String required(
            Map<String, String> fields,
            String key
    ) {

        String value = fields.get(key);

        if (value == null || value.isBlank()) {

            throw new IllegalArgumentException(
                    "Missing GPU information field: " + key
            );
        }

        return value;
    }

    private static double quantity(
            Map<String, String> fields,
            String key,
            String unit
    ) {

        String value = required(fields, key);

        var pattern = Pattern.compile(
                "(\\d+(?:\\.\\d+)?)\\s*"
                        + Pattern.quote(unit)
        );

        var matcher = pattern.matcher(value);

        if (!matcher.matches()) {

            throw new IllegalArgumentException(
                    "Invalid quantity for " + key + ": " + value
            );
        }

        double result =
                Double.parseDouble(matcher.group(1));

        if (!Double.isFinite(result)) {

            throw new IllegalArgumentException(
                    "Nonfinite quantity: " + key
            );
        }

        return result;
    }

    private static int integerUnit(
            Map<String, String> fields,
            String key,
            String unit
    ) {

        String value = required(fields, key);

        var matcher = Pattern.compile(
                "(\\d+)\\s+" + Pattern.quote(unit)
        ).matcher(value);

        if (!matcher.matches()) {

            throw new IllegalArgumentException(
                    "Invalid integer quantity: " + key
            );
        }

        return integer(matcher.group(1));
    }

    private static int integer(String value) {

        if (!value.matches("\\d+")) {

            throw new IllegalArgumentException(
                    "Invalid integer: " + value
            );
        }

        return Integer.parseInt(value);
    }

    private static long longInteger(String value) {

        if (!value.matches("\\d+")) {

            throw new IllegalArgumentException(
                    "Invalid long integer: " + value
            );
        }

        return Long.parseLong(value);
    }

    private static String version(String value) {

        if (!value.matches("\\d+\\.\\d+")) {

            throw new IllegalArgumentException(
                    "Invalid version: " + value
            );
        }

        return value;
    }

    private static boolean yesNo(
            Map<String, String> fields,
            String key
    ) {

        return switch (required(fields, key)) {

            case "YES" -> true;

            case "NO" -> false;

            default -> throw new IllegalArgumentException(
                    "Invalid capability value: " + key
            );
        };
    }

    private static CudaDeviceInfo.Dimensions dimensions(
            String value
    ) {

        String[] parts = value.split("\\s*x\\s*", -1);

        if (parts.length != 3) {

            throw new IllegalArgumentException(
                    "Invalid CUDA dimensions: " + value
            );
        }

        return new CudaDeviceInfo.Dimensions(
                integer(parts[0]),
                integer(parts[1]),
                integer(parts[2])
        );
    }
}
