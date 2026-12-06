
#include <cuda_runtime.h>
#include <cstdio>
#include <cstdlib>

// CyberShield - GPU Hardware Information
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187

void checkCuda(cudaError_t result, const char* operation) {
    if (result != cudaSuccess) {
        std::fprintf(
            stderr,
            "ERROR: %s failed: %s\n",
            operation,
            cudaGetErrorString(result)
        );

        std::exit(EXIT_FAILURE);
    }
}

double toMegabytes(size_t bytes) {
    return static_cast<double>(bytes) / (1024.0 * 1024.0);
}

double toGigabytes(size_t bytes) {
    return static_cast<double>(bytes) /
           (1024.0 * 1024.0 * 1024.0);
}

void printVersion(const char* label, int version) {
    int major = version / 1000;
    int minor = (version % 1000) / 10;

    std::printf("%-35s %d.%d\n", label, major, minor);
}

void printDeviceInformation(int device) {

    cudaDeviceProp properties{};

    checkCuda(
        cudaGetDeviceProperties(&properties, device),
        "Read GPU properties"
    );

    checkCuda(
        cudaSetDevice(device),
        "Select CUDA device"
    );

    size_t freeMemory = 0;
    size_t totalMemory = 0;

    checkCuda(
        cudaMemGetInfo(&freeMemory, &totalMemory),
        "Read GPU memory information"
    );

    size_t usedMemory = totalMemory - freeMemory;

    double memoryUsage =
        totalMemory > 0
            ? static_cast<double>(usedMemory) /
              static_cast<double>(totalMemory) * 100.0
            : 0.0;

    std::printf("\n");
    std::printf("==============================================\n");
    std::printf(" GPU DEVICE %d\n", device);
    std::printf("==============================================\n");

    std::printf(
        "%-35s %s\n",
        "GPU name:",
        properties.name
    );

    std::printf(
        "%-35s %d.%d\n",
        "Compute capability:",
        properties.major,
        properties.minor
    );

    std::printf(
        "%-35s sm_%d%d\n",
        "Compilation architecture:",
        properties.major,
        properties.minor
    );

    std::printf("\n=== MEMORY SPECIFICATIONS ===\n");

    std::printf(
        "%-35s %.2f GiB\n",
        "Total global memory:",
        toGigabytes(properties.totalGlobalMem)
    );

    std::printf(
        "%-35s %.2f MiB\n",
        "Available memory:",
        toMegabytes(freeMemory)
    );

    std::printf(
        "%-35s %.2f MiB\n",
        "Used memory:",
        toMegabytes(usedMemory)
    );

    std::printf(
        "%-35s %.2f%%\n",
        "Memory usage:",
        memoryUsage
    );

    std::printf(
        "%-35s %.2f KiB\n",
        "Shared memory per block:",
        properties.sharedMemPerBlock / 1024.0
    );

    std::printf(
        "%-35s %.2f KiB\n",
        "Constant memory:",
        properties.totalConstMem / 1024.0
    );

    std::printf(
        "%-35s %d bits\n",
        "Memory bus width:",
        properties.memoryBusWidth
    );

    std::printf(
        "%-35s %.2f MiB\n",
        "L2 cache:",
        toMegabytes(properties.l2CacheSize)
    );

    std::printf("\n=== PARALLEL EXECUTION LIMITS ===\n");

    std::printf(
        "%-35s %d\n",
        "Streaming multiprocessors:",
        properties.multiProcessorCount
    );

    std::printf(
        "%-35s %d\n",
        "Warp size:",
        properties.warpSize
    );

    std::printf(
        "%-35s %d\n",
        "Maximum threads per block:",
        properties.maxThreadsPerBlock
    );

    std::printf(
        "%-35s %d\n",
        "Maximum threads per SM:",
        properties.maxThreadsPerMultiProcessor
    );

    long long maximumResidentThreads =
        static_cast<long long>(
            properties.multiProcessorCount
        ) * properties.maxThreadsPerMultiProcessor;

    std::printf(
        "%-35s %lld\n",
        "Theoretical resident thread limit:",
        maximumResidentThreads
    );

    std::printf(
        "%-35s %d\n",
        "Registers per block:",
        properties.regsPerBlock
    );

    std::printf(
        "%-35s %d x %d x %d\n",
        "Maximum block dimensions:",
        properties.maxThreadsDim[0],
        properties.maxThreadsDim[1],
        properties.maxThreadsDim[2]
    );

    std::printf(
        "%-35s %d x %d x %d\n",
        "Maximum grid dimensions:",
        properties.maxGridSize[0],
        properties.maxGridSize[1],
        properties.maxGridSize[2]
    );

    std::printf("\n=== CUDA CAPABILITIES ===\n");

    std::printf(
        "%-35s %s\n",
        "Concurrent kernels:",
        properties.concurrentKernels ? "YES" : "NO"
    );

    std::printf(
        "%-35s %s\n",
        "Unified addressing:",
        properties.unifiedAddressing ? "YES" : "NO"
    );

    std::printf(
        "%-35s %s\n",
        "Managed memory:",
        properties.managedMemory ? "YES" : "NO"
    );

    std::printf(
        "%-35s %d\n",
        "Asynchronous copy engines:",
        properties.asyncEngineCount
    );

    std::printf(
        "%-35s %s\n",
        "Integrated GPU:",
        properties.integrated ? "YES" : "NO"
    );

    std::printf("\n=== CYBERSHIELD BLOCK CONFIGURATIONS ===\n");

    const int blockSizes[] = {
        32, 64, 128, 256, 512, 1024
    };

    for (int blockSize : blockSizes) {

        bool supported =
            blockSize <= properties.maxThreadsPerBlock &&
            blockSize <= properties.maxThreadsDim[0];

        std::printf(
            "%4d threads per block: %s\n",
            blockSize,
            supported ? "HARDWARE SUPPORTED" : "UNSUPPORTED"
        );
    }
}

int main() {

    std::printf("CyberShield - CUDA Device Information\n");
    std::printf("Muhammad Hamza Naseer - 247121\n");
    std::printf("Sultan Majeed - 247187\n\n");

    int deviceCount = 0;
    int runtimeVersion = 0;
    int driverVersion = 0;

    checkCuda(
        cudaGetDeviceCount(&deviceCount),
        "Detect CUDA devices"
    );

    if (deviceCount == 0) {

        std::fprintf(
            stderr,
            "ERROR: No CUDA-compatible GPU detected.\n"
        );

        return EXIT_FAILURE;
    }

    checkCuda(
        cudaRuntimeGetVersion(&runtimeVersion),
        "Read CUDA runtime version"
    );

    checkCuda(
        cudaDriverGetVersion(&driverVersion),
        "Read CUDA driver API version"
    );

    std::printf(
        "%-35s %d\n",
        "CUDA devices detected:",
        deviceCount
    );

    printVersion(
        "CUDA runtime version:",
        runtimeVersion
    );

    printVersion(
        "CUDA driver API version:",
        driverVersion
    );

    for (int device = 0; device < deviceCount; ++device) {
        printDeviceInformation(device);
    }

    std::printf("\n==============================================\n");
    std::printf(" GPU INFORMATION RETRIEVAL PASSED\n");
    std::printf("==============================================\n");

    return EXIT_SUCCESS;
}
