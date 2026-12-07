
package cybershield;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * CyberShield - CUDA Device Information Regression Checks
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 */
public final class CudaDeviceInfoChecks {

    private static int passed;
    private static int failed;

    private static final CudaDeviceInfoParser PARSER =
            new CudaDeviceInfoParser();

    private static final String FIXTURE = """
            CUDA devices detected: 1
            CUDA runtime version: 12.8
            CUDA driver API version: 13.5

            GPU DEVICE 0

            GPU name: NVIDIA GeForce RTX 3060 Laptop GPU
            Compute capability: 8.6
            Compilation architecture: sm_86

            Total global memory: 6.00 GiB
            Available memory: 5130.00 MiB
            Used memory: 1013.50 MiB
            Memory usage: 16.50%
            Shared memory per block: 48.00 KiB
            Constant memory: 64.00 KiB
            Memory bus width: 192 bits
            L2 cache: 3.00 MiB

            Streaming multiprocessors: 30
            Warp size: 32
            Maximum threads per block: 1024
            Maximum threads per SM: 1536
            Theoretical resident thread limit: 46080
            Registers per block: 65536
            Maximum block dimensions: 1024 x 1024 x 64
            Maximum grid dimensions: 2147483647 x 65535 x 65535

            Concurrent kernels: YES
            Unified addressing: YES
            Managed memory: YES
            Asynchronous copy engines: 1
            Integrated GPU: NO

            32 threads per block: HARDWARE SUPPORTED
            64 threads per block: HARDWARE SUPPORTED
            128 threads per block: HARDWARE SUPPORTED
            256 threads per block: HARDWARE SUPPORTED
            512 threads per block: HARDWARE SUPPORTED
            1024 threads per block: HARDWARE SUPPORTED

            GPU INFORMATION RETRIEVAL PASSED
            """;

    @FunctionalInterface
    private interface Check {
        void execute() throws Exception;
    }

    public static void main(String[] args) {

        long start = System.nanoTime();

        System.out.println(
                "CyberShield - GPU Information Regression Checks"
        );

        System.out.println("Muhammad Hamza Naseer - 247121");
        System.out.println("Sultan Majeed - 247187");

        checkModel();
        checkParser();
        checkService();
        checkLiveIntegration();

        System.out.println(
                "\n=== GPU INFORMATION REGRESSION SUMMARY ==="
        );

        System.out.println("Total checks: " + (passed + failed));
        System.out.println("Passed:       " + passed);
        System.out.println("Failed:       " + failed);

        System.out.printf(
                "Duration:     %.3f ms%n",
                (System.nanoTime() - start) / 1_000_000.0
        );

        if (failed > 0) {

            System.out.println("GPU INFORMATION CHECKS FAILED");

            System.exit(1);
        }

        System.out.println(
                "ALL GPU INFORMATION REGRESSION CHECKS PASSED"
        );
    }

    private static void checkModel() {

        heading("GPU SPECIFICATION MODEL");

        run("GPU memory calculations", () -> {

            var memory = gpu().memory();

            require(memory.totalGlobalMemoryMiB() == 6144);

            require(memory.freeMemoryPercent() == 83.5);
        });

        run("Parallel execution calculations", () -> {

            var limits = gpu().executionLimits();

            require(limits.maximumWarpsPerSm() == 48);

            require(
                    limits.theoreticalResidentThreadLimit()
                            == 46080
            );
        });

        run("Supported CUDA block sizes", () -> {

            var device = gpu();

            for (int size :
                    List.of(32, 64, 128, 256, 512, 1024)) {

                require(device.supportsBlockSize(size));
            }

            require(!device.supportsBlockSize(16));
            require(!device.supportsBlockSize(100));
            require(!device.supportsBlockSize(2048));
        });

        run("Immutable device block configurations", () -> {

            var original = gpu();

            var sizes = new ArrayList<>(
                    original.supportedBlockSizes()
            );

            var copy = new CudaDeviceInfo(
                    original.deviceIndex(),
                    original.name(),
                    original.computeCapability(),
                    original.compilationArchitecture(),
                    original.memory(),
                    original.executionLimits(),
                    original.capabilities(),
                    sizes
            );

            sizes.clear();

            require(copy.supportedBlockSizes().size() == 6);

            expect(
                    UnsupportedOperationException.class,
                    () -> copy.supportedBlockSizes().clear()
            );
        });

        run("Immutable GPU inventory", () -> {

            var devices = new ArrayList<>(List.of(gpu()));

            var inventory = new CudaDeviceInfo.Inventory(
                    "12.8", "13.5", devices
            );

            devices.clear();

            require(inventory.deviceCount() == 1);

            expect(
                    UnsupportedOperationException.class,
                    () -> inventory.devices().clear()
            );
        });

        run("Invalid memory specifications rejected", () -> {

            expect(
                    IllegalArgumentException.class,
                    () -> new CudaDeviceInfo.MemorySpecifications(
                            -1, 100, 50, 20, 48, 64, 192, 3
                    )
            );

            expect(
                    IllegalArgumentException.class,
                    () -> new CudaDeviceInfo.MemorySpecifications(
                            6, 100, 50, 101, 48, 64, 192, 3
                    )
            );

            expect(
                    IllegalArgumentException.class,
                    () -> new CudaDeviceInfo.MemorySpecifications(
                            Double.NaN, 100, 50, 20, 48, 64, 192, 3
                    )
            );
        });

        run("Invalid execution dimensions rejected", () -> {

            expect(
                    IllegalArgumentException.class,
                    () -> new CudaDeviceInfo.Dimensions(
                            0, 1024, 64
                    )
            );
        });

        run("Invalid capability values rejected", () -> {

            expect(
                    IllegalArgumentException.class,
                    () -> new CudaDeviceInfo.Capabilities(
                            true, true, true, -1, false
                    )
            );
        });
    }

    private static void checkParser() {

        heading("CUDA INFORMATION PARSER");

        run("Complete GPU fixture parsing", () -> {

            var inventory = PARSER.parse(FIXTURE);

            require(inventory.deviceCount() == 1);
            require(inventory.runtimeVersion().equals("12.8"));
            require(inventory.driverApiVersion().equals("13.5"));

            require(
                    inventory.getDevice(0).name().contains("RTX 3060")
            );
        });

        run("Windows CRLF output parsing", () -> {

            require(
                    PARSER.parse(
                            FIXTURE.replace("\n", "\r\n")
                    ).equals(PARSER.parse(FIXTURE))
            );
        });

        run("Multiple GPU inventory parsing", () -> {

            int begin = FIXTURE.indexOf("GPU DEVICE 0");

            int end = FIXTURE.indexOf(
                    "GPU INFORMATION RETRIEVAL PASSED"
            );

            String secondDevice = FIXTURE.substring(begin, end)
                    .replace("GPU DEVICE 0", "GPU DEVICE 1");

            String multiple = FIXTURE
                    .replace(
                            "CUDA devices detected: 1",
                            "CUDA devices detected: 2"
                    )
                    .replace(
                            "GPU INFORMATION RETRIEVAL PASSED",
                            secondDevice +
                            "GPU INFORMATION RETRIEVAL PASSED"
                    );

            var inventory = PARSER.parse(multiple);

            require(inventory.deviceCount() == 2);

            require(inventory.getDevice(1).deviceIndex() == 1);
        });

        run("Empty output rejected", () -> reject(""));

        run("Missing success marker rejected", () -> reject(
                FIXTURE.replace(
                        "GPU INFORMATION RETRIEVAL PASSED", ""
                )
        ));

        run("Missing GPU field rejected", () -> reject(
                FIXTURE.replace("GPU name:", "Unknown name:")
        ));

        run("Invalid measurement units rejected", () -> reject(
                FIXTURE.replace("6.00 GiB", "6.00 INVALID")
        ));

        run("Invalid device count rejected", () -> reject(
                FIXTURE.replace(
                        "CUDA devices detected: 1",
                        "CUDA devices detected: 2"
                )
        ));

        run("Nonsequential device index rejected", () -> reject(
                FIXTURE.replace("GPU DEVICE 0", "GPU DEVICE 5")
        ));

        run("Duplicate GPU field rejected", () -> reject(
                FIXTURE.replace(
                        "Warp size: 32",
                        "Warp size: 32\nWarp size: 32"
                )
        ));

        run("Invalid capability text rejected", () -> reject(
                FIXTURE.replace(
                        "Concurrent kernels: YES",
                        "Concurrent kernels: UNKNOWN"
                )
        ));

        run("Invalid block configuration rejected", () -> reject(
                FIXTURE.replace(
                        "128 threads per block:",
                        "100 threads per block:"
                )
        ));

        run("Contradictory block support rejected", () -> reject(
                FIXTURE.replace(
                        "1024 threads per block: HARDWARE SUPPORTED",
                        "1024 threads per block: NOT SUPPORTED"
                )
        ));

        run("Invalid resident thread limit rejected", () -> reject(
                FIXTURE.replace(
                        "Theoretical resident thread limit: 46080",
                        "Theoretical resident thread limit: 100"
                )
        ));
    }

    private static void checkService() {

        heading("GPU INFORMATION SERVICE");

        run("Successful structured service result", () -> {

            var service = new CudaDeviceInfoService();

            var result = service.evaluate(probe(FIXTURE));

            require(result.isReady());

            require(result.deviceCount() == 1);

            require(result.getDevice(0).equals(gpu()));
        });

        run("Unavailable GPU handling", () -> {

            var service = new CudaDeviceInfoService();

            var result = service.evaluate(
                    new CudaGpuDetector.ProbeResult(
                            CudaGpuDetector.Status.NO_CUDA_DEVICE,
                            0,
                            "Simulated unavailable GPU",
                            null
                    )
            );

            require(
                    result.status() ==
                    CudaDeviceInfoService.Status.GPU_UNAVAILABLE
            );

            require(result.inventory() == null);
        });

        run("GPU parsing failure handling", () -> {

            var service = new CudaDeviceInfoService();

            var result = service.evaluate(probe(
                    "CUDA devices detected: 1\n" +
                    "GPU INFORMATION RETRIEVAL PASSED\n"
            ));

            require(
                    result.status() ==
                    CudaDeviceInfoService.Status.PARSING_FAILED
            );

            require(!result.isReady());
        });

        run("Raw native output preservation", () -> {

            var service = new CudaDeviceInfoService();

            var result = service.evaluate(probe(FIXTURE));

            require(result.getRawOutput().equals(FIXTURE));
        });

        run("Existing probe reuse", () -> {

            var service = new CudaDeviceInfoService();

            var probe = probe(FIXTURE);

            var first = service.evaluate(probe);

            var second = service.evaluate(probe);

            require(first.inventory().equals(second.inventory()));

            require(first.probe() == second.probe());
        });
    }

    private static void checkLiveIntegration() {

        heading("LIVE GPU INTEGRATION");

        run("Live CUDA device retrieval", () -> {

            var result = new CudaDeviceInfoService().retrieve();

            require(result.isReady());

            require(result.deviceCount() > 0);

            System.out.println(
                    "       GPU: " + result.getDevice(0).name()
            );
        });

        run("Checked live inventory retrieval", () -> {

            var inventory =
                    new CudaDeviceInfoService().retrieveChecked();

            require(inventory.hasDevices());
        });

        run("Live GPU hardware specifications", () -> {

            var inventory =
                    new CudaDeviceInfoService().retrieveChecked();

            for (var device : inventory.devices()) {

                require(device.memory().totalGlobalMemoryGiB() > 0);

                require(
                        device.executionLimits()
                                .maximumThreadsPerBlock() > 0
                );

                require(!device.supportedBlockSizes().isEmpty());
            }
        });
    }

    private static CudaGpuDetector.ProbeResult probe(String output) {

        return CudaGpuDetector.evaluate(
                new NativeProcessResult(
                        List.of("fixture.exe"),
                        output,
                        "",
                        0,
                        Duration.ofMillis(10)
                )
        );
    }

    private static CudaDeviceInfo gpu() {

        return PARSER.parse(FIXTURE).getDevice(0);
    }

    private static void reject(String output) throws Exception {

        expect(
                IllegalArgumentException.class,
                () -> PARSER.parse(output)
        );
    }

    private static void expect(
            Class<? extends Throwable> type,
            Check check
    ) throws Exception {

        try {

            check.execute();

        } catch (Exception | AssertionError e) {

            if (type.isInstance(e)) {
                return;
            }

            throw e;
        }

        throw new AssertionError(
                "Expected " + type.getSimpleName()
        );
    }

    private static void require(boolean condition) {

        if (!condition) {

            throw new AssertionError("Verification failed.");
        }
    }

    private static void heading(String title) {

        System.out.println("\n=== " + title + " ===");
    }

    private static void run(String name, Check check) {

        try {

            check.execute();

            passed++;

            System.out.println("PASS   " + name);

        } catch (Exception | AssertionError e) {

            failed++;

            System.out.println("FAIL   " + name);

            System.out.println("       " + e.getMessage());
        }
    }
}
