
#include "CudaUtils.h"
#include "CpuSimulation.h"

#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <exception>
#include <numeric>
#include <stdexcept>
#include <string>
#include <vector>

// CyberShield - Network Attack Containment Simulator
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187

using cybershield::cuda::checkCuda;
using cybershield::cuda::calculateBlocks;
using cybershield::cuda::isPowerOfTwo;

using Clock = std::chrono::steady_clock;

constexpr int DEFAULT_BLOCK_SIZE = 128;
constexpr int MIN_BLOCK_SIZE = 32;
constexpr int MAX_BLOCK_SIZE = 1024;

// Store performance measurements for each scenario.
struct ScenarioTiming {

    std::string name;

    double cpuMilliseconds = 0.0;
    double gpuPropagationMilliseconds = 0.0;
    double gpuTotalMilliseconds = 0.0;
#ifdef CYBERSHIELD_PROFILE_MEMORY
    double allocationMilliseconds = 0.0;
    double uploadMilliseconds = 0.0;
    double downloadMilliseconds = 0.0;
    double releaseMilliseconds = 0.0;
#endif
};

// Convert elapsed host time to milliseconds.
double elapsedMilliseconds(
    Clock::time_point start,
    Clock::time_point finish
) {
    return std::chrono::duration<double, std::milli>(
        finish - start
    ).count();
}

// Parse and validate numeric arguments.
int parseNumber(
    const char* argument,
    int minimum,
    int maximum,
    const char* name
) {
    std::string text(argument);

    std::string message =
        std::string(name) +
        " must be a whole number from " +
        std::to_string(minimum) +
        " to " +
        std::to_string(maximum) + ".";

    if (text.empty() ||
        text.find_first_not_of("0123456789") != std::string::npos) {
        throw std::invalid_argument(message);
    }

    int value;

    try {
        value = std::stoi(text);
    } catch (const std::out_of_range&) {
        throw std::invalid_argument(message);
    }

    if (value < minimum || value > maximum) {
        throw std::invalid_argument(message);
    }

    return value;
}

// One GPU thread processes one simulated computer.
__global__ void spreadOneStep(
    const int* current,
    int* next,
    const int* isolated,
    const int* protectedNodes,
    int count
) {
    int index = blockIdx.x * blockDim.x + threadIdx.x;

    if (index >= count) {
        return;
    }

    next[index] = current[index];

    if (current[index] != 0 ||
        isolated[index] != 0 ||
        protectedNodes[index] != 0) {
        return;
    }

    bool receivesAttack = false;

    // Check left neighbour.
    if (index > 0 &&
        current[index - 1] != 0 &&
        isolated[index - 1] == 0) {
        receivesAttack = true;
    }

    // Check right neighbour.
    if (index + 1 < count &&
        current[index + 1] != 0 &&
        isolated[index + 1] == 0) {
        receivesAttack = true;
    }

    next[index] = receivesAttack ? 1 : 0;
}

// Validate GPU block configuration.
void validateBlockSize(
    int threadsPerBlock,
    const cudaDeviceProp& properties
) {
    if (threadsPerBlock < MIN_BLOCK_SIZE ||
        threadsPerBlock > MAX_BLOCK_SIZE) {
        throw std::invalid_argument(
            "Threads per block must be between 32 and 1024."
        );
    }

    if (!isPowerOfTwo(threadsPerBlock)) {
        throw std::invalid_argument(
            "Threads per block must be a power of two."
        );
    }

    cudaFuncAttributes attributes{};

    checkCuda(
        cudaFuncGetAttributes(&attributes, spreadOneStep),
        "Read kernel execution limits"
    );

    if (threadsPerBlock > properties.maxThreadsPerBlock ||
        threadsPerBlock > properties.maxThreadsDim[0] ||
        threadsPerBlock > attributes.maxThreadsPerBlock) {
        throw std::invalid_argument(
            "Threads per block exceeds GPU or kernel limits."
        );
    }
}

// Calculate independent expected states.
std::vector<int> expectedStates(
    int count,
    int steps,
    int isolatedComputer,
    int protectedComputer
) {
    std::vector<int> expected(count, 0);

    expected[0] = 1;

    if (isolatedComputer == 1) {
        return expected;
    }

    int lastReachable = count;

    if (isolatedComputer > 1 &&
        isolatedComputer - 1 < lastReachable) {
        lastReachable = isolatedComputer - 1;
    }

    if (protectedComputer > 1 &&
        protectedComputer - 1 < lastReachable) {
        lastReachable = protectedComputer - 1;
    }

    for (int id = 2; id <= lastReachable; ++id) {
        if (id - 1 <= steps) {
            expected[id - 1] = 1;
        }
    }

    return expected;
}

// Device capacity is shared by the sequential scenarios in one executable run.
struct DeviceBuffers {
    int* current = nullptr;
    int* next = nullptr;
    int* isolated = nullptr;
    int* protectedNodes = nullptr;

    DeviceBuffers() = default;
    DeviceBuffers(const DeviceBuffers&) = delete;
    DeviceBuffers& operator=(const DeviceBuffers&) = delete;

    void allocate(size_t bytes) {
        if (current != nullptr) {
            return;
        }
        checkCuda(cudaMalloc(reinterpret_cast<void**>(&current), bytes), "Allocate current states");
        checkCuda(cudaMalloc(reinterpret_cast<void**>(&next), bytes), "Allocate next states");
        checkCuda(cudaMalloc(reinterpret_cast<void**>(&isolated), bytes), "Allocate isolation flags");
        checkCuda(cudaMalloc(reinterpret_cast<void**>(&protectedNodes), bytes), "Allocate protection flags");
    }

    void release() {
        checkCuda(cudaFree(current), "Free current states");
        current = nullptr;
        checkCuda(cudaFree(next), "Free next states");
        next = nullptr;
        checkCuda(cudaFree(isolated), "Free isolation flags");
        isolated = nullptr;
        checkCuda(cudaFree(protectedNodes), "Free protection flags");
        protectedNodes = nullptr;
    }
};

// Execute, measure and verify a simulation scenario.
bool runScenario(
    const std::string& name,
    int isolatedComputer,
    int protectedComputer,
    int count,
    int steps,
    int threadsPerBlock,
    ScenarioTiming& timing,
    DeviceBuffers& device,
    bool lastScenario
) {
    if (isolatedComputer < 0 ||
        isolatedComputer > count ||
        protectedComputer < 0 ||
        protectedComputer > count) {
        throw std::invalid_argument(
            "Invalid defence computer ID."
        );
    }

    timing.name = name;

    size_t bytes =
        static_cast<size_t>(count) * sizeof(int);

    std::vector<int> initial(count, 0);
    std::vector<int> isolated(count, 0);
    std::vector<int> protectedNodes(count, 0);
    std::vector<int> gpuResult(count, 0);

    initial[0] = 1;

    if (isolatedComputer > 0) {
        isolated[isolatedComputer - 1] = 1;
    }

    if (protectedComputer > 0) {
        protectedNodes[protectedComputer - 1] = 1;
    }

    std::vector<int> expected = expectedStates(
        count,
        steps,
        isolatedComputer,
        protectedComputer
    );

    // Measure CPU simulation execution.
    auto cpuStart = Clock::now();

    std::vector<int> cpuResult = simulateCpu(
        initial,
        isolated,
        protectedNodes,
        steps
    );

    auto cpuFinish = Clock::now();

    timing.cpuMilliseconds = elapsedMilliseconds(
        cpuStart,
        cpuFinish
    );

    // Prepare GPU timing events before starting the total-time interval.
    cudaEvent_t propagationStart{};
    cudaEvent_t propagationFinish{};

    checkCuda(
        cudaEventCreate(&propagationStart),
        "Create propagation start event"
    );

    checkCuda(
        cudaEventCreate(&propagationFinish),
        "Create propagation finish event"
    );

    // Begin end-to-end GPU measurement.
    auto gpuStart = Clock::now();

    device.allocate(bytes);
    int* deviceCurrent = device.current;
    int* deviceNext = device.next;

#ifdef CYBERSHIELD_PROFILE_MEMORY
    auto allocationFinish = Clock::now();
#endif

    // Transfer input data to the GPU.
    checkCuda(
        cudaMemcpy(
            deviceCurrent,
            initial.data(),
            bytes,
            cudaMemcpyHostToDevice
        ),
        "Copy initial states"
    );

    checkCuda(
        cudaMemcpy(
            device.isolated,
            isolated.data(),
            bytes,
            cudaMemcpyHostToDevice
        ),
        "Copy isolation flags"
    );

    checkCuda(
        cudaMemcpy(
            device.protectedNodes,
            protectedNodes.data(),
            bytes,
            cudaMemcpyHostToDevice
        ),
        "Copy protection flags"
    );

#ifdef CYBERSHIELD_PROFILE_MEMORY
    auto uploadFinish = Clock::now();
#endif

    int blocks = calculateBlocks(
        count,
        threadsPerBlock
    );

    // Measure the GPU propagation interval.
    if (steps > 0) {

        checkCuda(
            cudaEventRecord(propagationStart),
            "Record propagation start"
        );
    }

    // Queue propagation kernels in the default CUDA stream.
    //
    // Kernels submitted to the same stream execute in order.
    // Every kernel completes before the next dependent kernel
    // begins accessing the updated state buffers.
    //
    // Host-side synchronization after every propagation step
    // is unnecessary and introduces repeated waiting overhead.
    for (int step = 0; step < steps; ++step) {

        spreadOneStep<<<blocks, threadsPerBlock>>>(
            deviceCurrent,
            deviceNext,
            device.isolated,
            device.protectedNodes,
            count
        );

        // Detect kernel launch errors without blocking
        // the host until the kernel finishes.
        checkCuda(
            cudaGetLastError(),
            "Launch propagation kernel"
        );

        // Swap host-side device pointer values.
        //
        // Previously submitted kernels retain their original
        // pointer arguments. The next kernel receives the
        // swapped buffer addresses.
        int* temporary = deviceCurrent;

        deviceCurrent = deviceNext;
        deviceNext = temporary;
    }

    if (steps > 0) {

        // Record completion after all queued kernels.
        checkCuda(
            cudaEventRecord(propagationFinish),
            "Record propagation finish"
        );

        // Wait once for all preceding propagation kernels.
        // This also checks for asynchronous execution errors
        // reported by the CUDA runtime.
        checkCuda(
            cudaEventSynchronize(propagationFinish),
            "Synchronize propagation timing"
        );

        float propagationTime = 0.0f;

        checkCuda(
            cudaEventElapsedTime(
                &propagationTime,
                propagationStart,
                propagationFinish
            ),
            "Calculate GPU propagation time"
        );

        timing.gpuPropagationMilliseconds =
            static_cast<double>(propagationTime);

    } else {

        timing.gpuPropagationMilliseconds = 0.0;
    }

#ifdef CYBERSHIELD_PROFILE_MEMORY
    auto downloadStart = Clock::now();
#endif

    // Retrieve final GPU simulation states.
    checkCuda(
        cudaMemcpy(
            gpuResult.data(),
            deviceCurrent,
            bytes,
            cudaMemcpyDeviceToHost
        ),
        "Copy final states"
    );

#ifdef CYBERSHIELD_PROFILE_MEMORY
    auto downloadFinish = Clock::now();
#endif

    if (lastScenario) {
        device.release();
    }

    // Complete end-to-end GPU measurement.
    auto gpuFinish = Clock::now();

    timing.gpuTotalMilliseconds = elapsedMilliseconds(
        gpuStart,
        gpuFinish
    );

#ifdef CYBERSHIELD_PROFILE_MEMORY
    timing.allocationMilliseconds = elapsedMilliseconds(gpuStart, allocationFinish);
    timing.uploadMilliseconds = elapsedMilliseconds(allocationFinish, uploadFinish);
    timing.downloadMilliseconds = elapsedMilliseconds(downloadStart, downloadFinish);
    timing.releaseMilliseconds = elapsedMilliseconds(downloadFinish, gpuFinish);
#endif

    // Release timing events.
    checkCuda(
        cudaEventDestroy(propagationStart),
        "Destroy propagation start event"
    );

    checkCuda(
        cudaEventDestroy(propagationFinish),
        "Destroy propagation finish event"
    );

    // Compare complete CPU and GPU state arrays.
    bool match = cpuResult == gpuResult;

    bool expectedMatch =
        cpuResult == expected &&
        gpuResult == expected;

    int cpuTotal = std::accumulate(
        cpuResult.begin(),
        cpuResult.end(),
        0
    );

    int gpuTotal = std::accumulate(
        gpuResult.begin(),
        gpuResult.end(),
        0
    );

    std::printf(
        "%-26s %8d %8d %8s %10s\n",
        name.c_str(),
        cpuTotal,
        gpuTotal,
        match ? "YES" : "NO",
        expectedMatch ? "PASS" : "FAIL"
    );

    // Report individual state mismatches.
    for (int i = 0; i < count; ++i) {

        if (cpuResult[i] != expected[i] ||
            gpuResult[i] != expected[i]) {

            std::fprintf(
                stderr,
                "%s: Computer %d | CPU=%d GPU=%d Expected=%d\n",
                name.c_str(),
                i + 1,
                cpuResult[i],
                gpuResult[i],
                expected[i]
            );
        }
    }

    return match && expectedMatch;
}

// Display execution timings and speedup.
void printPerformance(
    const std::vector<ScenarioTiming>& timings
) {
    std::printf("\n");
    std::printf("=== CPU/GPU PERFORMANCE MEASUREMENTS ===\n");
    std::printf("All execution times are in milliseconds.\n\n");

    std::printf(
        "%-26s %12s %14s %14s %10s\n",
        "Scenario",
        "CPU",
        "GPU Spread",
        "GPU Total",
        "Speedup"
    );

    double totalCpu = 0.0;
    double totalGpuPropagation = 0.0;
    double totalGpu = 0.0;

    for (const ScenarioTiming& timing : timings) {

        totalCpu += timing.cpuMilliseconds;

        totalGpuPropagation +=
            timing.gpuPropagationMilliseconds;

        totalGpu += timing.gpuTotalMilliseconds;

        std::printf(
            "%-26s %12.6f %14.6f %14.6f",
            timing.name.c_str(),
            timing.cpuMilliseconds,
            timing.gpuPropagationMilliseconds,
            timing.gpuTotalMilliseconds
        );

        if (timing.gpuTotalMilliseconds > 0.0) {

            double speedup =
                timing.cpuMilliseconds /
                timing.gpuTotalMilliseconds;

            std::printf(
                " %9.4fx\n",
                speedup
            );

        } else {

            std::printf(" %10s\n", "N/A");
        }
    }

    std::printf(
        "------------------------------------------------"
        "--------------------------------\n"
    );

    std::printf(
        "%-26s %12.6f %14.6f %14.6f",
        "Combined total",
        totalCpu,
        totalGpuPropagation,
        totalGpu
    );

    if (totalGpu > 0.0) {

        double overallSpeedup = totalCpu / totalGpu;

        std::printf(
            " %9.4fx\n",
            overallSpeedup
        );

    } else {

        std::printf(" %10s\n", "N/A");
    }

    std::printf("\n=== TIMING METHODOLOGY ===\n");

    std::printf(
        "CPU: sequential simulation wall-clock time.\n"
    );

    std::printf(
        "GPU Spread: CUDA event interval across propagation steps.\n"
    );

    std::printf(
        "GPU Total: allocation, transfers, propagation and release.\n"
    );

    std::printf(
        "Speedup: CPU time divided by GPU total time.\n"
    );

    std::printf(
        "Speedup above 1.0x indicates faster GPU execution.\n"
    );

    std::printf(
        "Speedup below 1.0x indicates faster CPU execution.\n"
    );

    std::printf(
        "Measurements are single-run observations.\n"
    );
}

int main(int argc, char* argv[]) {

    std::printf("CyberShield - CPU and CUDA Comparison\n");
    std::printf("Muhammad Hamza Naseer - 247121\n");
    std::printf("Sultan Majeed - 247187\n\n");

    try {

        if (argc > 4) {
            throw std::invalid_argument(
                "Usage: CudaContainment.exe "
                "[steps] [computers] [threadsPerBlock]"
            );
        }

        int steps = argc >= 2
            ? parseNumber(argv[1], 0, 10000, "Steps")
            : 7;

        int count = argc >= 3
            ? parseNumber(argv[2], 3, 10000, "Computers")
            : 8;

        int threadsPerBlock = argc >= 4
            ? parseNumber(
                argv[3],
                MIN_BLOCK_SIZE,
                MAX_BLOCK_SIZE,
                "Threads per block"
            )
            : DEFAULT_BLOCK_SIZE;

        int device = 0;

        cudaDeviceProp properties{};

        checkCuda(
            cudaGetDevice(&device),
            "Read active GPU"
        );

        checkCuda(
            cudaGetDeviceProperties(&properties, device),
            "Read GPU properties"
        );

        validateBlockSize(
            threadsPerBlock,
            properties
        );

        int middle = count / 2 + 1;

        int blocks = calculateBlocks(
            count,
            threadsPerBlock
        );

        int launchedThreads = blocks * threadsPerBlock;
        int unusedThreads = launchedThreads - count;

        std::printf("GPU: %s\n", properties.name);

        std::printf(
            "Shared utility header: CudaUtils.h\n"
        );

        std::printf("Computers: %d\n", count);
        std::printf("Simulation steps: %d\n", steps);
        std::printf("Threads per block: %d\n", threadsPerBlock);
        std::printf("GPU blocks: %d\n", blocks);

        std::printf(
            "Configured threads per launch: %d\n",
            launchedThreads
        );

        std::printf(
            "Active simulation threads: %d\n",
            count
        );

        std::printf(
            "Unused threads per launch: %d\n",
            unusedThreads
        );

        std::printf(
            "GPU maximum threads per block: %d\n",
            properties.maxThreadsPerBlock
        );

        std::printf(
            "Initially compromised: Computer 1\n"
        );

        std::printf(
            "Middle defence target: Computer %d\n\n",
            middle
        );

        std::printf(
            "%-26s %8s %8s %8s %10s\n",
            "Scenario",
            "CPU",
            "GPU",
            "Match",
            "Expected"
        );

        std::vector<ScenarioTiming> timings(4);

        DeviceBuffers buffers;
        bool baseline = runScenario(
            "No defence",
            0,
            0,
            count,
            steps,
            threadsPerBlock,
            timings[0],
            buffers,
            false
        );

        bool source = runScenario(
            "Isolate Computer 1",
            1,
            0,
            count,
            steps,
            threadsPerBlock,
            timings[1],
            buffers,
            false
        );

        bool middleIsolation = runScenario(
            "Isolate Computer " + std::to_string(middle),
            middle,
            0,
            count,
            steps,
            threadsPerBlock,
            timings[2],
            buffers,
            false
        );

        bool protection = runScenario(
            "Protect Computer " + std::to_string(middle),
            0,
            middle,
            count,
            steps,
            threadsPerBlock,
            timings[3],
            buffers,
            true
        );

        bool passed =
            baseline &&
            source &&
            middleIsolation &&
            protection;

        // Display performance only for verified results.
        if (passed) {

            printPerformance(timings);
#ifdef CYBERSHIELD_PROFILE_MEMORY
            for (const auto& measurement : timings) {
                std::printf("MEMORY_PROFILE,%s,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f\n",
                    measurement.name.c_str(), measurement.allocationMilliseconds,
                    measurement.uploadMilliseconds, measurement.downloadMilliseconds,
                    measurement.releaseMilliseconds, measurement.gpuPropagationMilliseconds,
                    measurement.gpuTotalMilliseconds);
            }
#endif
        }

        std::printf(
            "\n%s\n",
            passed
                ? "All 4 CPU/GPU state comparisons passed."
                : "CPU/GPU verification failed."
        );

        return passed
            ? EXIT_SUCCESS
            : EXIT_FAILURE;

    } catch (const std::exception& error) {

        std::fprintf(
            stderr,
            "Error: %s\n",
            error.what()
        );

        return EXIT_FAILURE;
    }
}
