
#include "CudaUtils.h"
#include "CpuSimulation.h"

#include <algorithm>
#include <chrono>
#include <cstdio>
#include <cstdlib>
#include <exception>
#include <numeric>
#include <stdexcept>
#include <string>
#include <utility>
#include <vector>

// CyberShield - Network Attack Containment Simulator
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187

using cybershield::cuda::calculateBlocks;
using cybershield::cuda::isPowerOfTwo;

using Clock = std::chrono::steady_clock;
using DeviceState = unsigned char;

constexpr int DEFAULT_BLOCK_SIZE = 128;
constexpr int MIN_BLOCK_SIZE = 32;
constexpr int MAX_BLOCK_SIZE = 1024;

// CUDA failures unwind scenario resources before main reports the error.
void requireCuda(cudaError_t result, const char* operation) {
    if (result != cudaSuccess) {
        throw std::runtime_error(std::string(operation) + ": " + cudaGetErrorString(result));
    }
}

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
    const DeviceState* __restrict__ current,
    DeviceState* __restrict__ next,
    int isolatedIndex,
    int protectedIndex,
    int count
) {
    int index = blockIdx.x * blockDim.x + threadIdx.x;

    if (index >= count) {
        return;
    }

    DeviceState state = current[index];
    if (state == 0 && index != isolatedIndex && index != protectedIndex) {
        bool spreadFromLeft = index > 0 && index - 1 != isolatedIndex && current[index - 1] != 0;
        if (spreadFromLeft || (index + 1 < count && index + 1 != isolatedIndex && current[index + 1] != 0)) {
            state = 1;
        }
    }
    next[index] = state;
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

    requireCuda(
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

template <typename Handle, typename Release>
cudaError_t releaseCudaResource(Handle& handle, Release release) noexcept {
    Handle acquired = std::exchange(handle, nullptr);
    return acquired == nullptr ? cudaSuccess : release(acquired);
}

// Device capacity is shared by the sequential scenarios in one executable run.
struct DeviceBuffers {
    DeviceState* current = nullptr;
    DeviceState* next = nullptr;

    DeviceBuffers() = default;
    ~DeviceBuffers() {
        releaseCudaResource(current, cudaFree);
        releaseCudaResource(next, cudaFree);
    }
    DeviceBuffers(const DeviceBuffers&) = delete;
    DeviceBuffers& operator=(const DeviceBuffers&) = delete;

    void allocate(size_t bytes) {
        if (current != nullptr) {
            return;
        }
        requireCuda(cudaMalloc(reinterpret_cast<void**>(&current), bytes), "Allocate current states");
        requireCuda(cudaMalloc(reinterpret_cast<void**>(&next), bytes), "Allocate next states");
    }

    void release() {
        auto currentStatus = releaseCudaResource(current, cudaFree);
        auto nextStatus = releaseCudaResource(next, cudaFree);
        requireCuda(currentStatus, "Free current states");
        requireCuda(nextStatus, "Free next states");
    }
};

struct PropagationEvents {
    cudaEvent_t start{};
    cudaEvent_t finish{};

    PropagationEvents() = default;
    PropagationEvents(const PropagationEvents&) = delete;
    PropagationEvents& operator=(const PropagationEvents&) = delete;

    ~PropagationEvents() {
        releaseCudaResource(start, cudaEventDestroy);
        releaseCudaResource(finish, cudaEventDestroy);
    }

    void create() {
        requireCuda(cudaEventCreate(&start), "Create propagation start event");
        requireCuda(cudaEventCreate(&finish), "Create propagation finish event");
    }

    void release() {
        auto startStatus = releaseCudaResource(start, cudaEventDestroy);
        auto finishStatus = releaseCudaResource(finish, cudaEventDestroy);
        requireCuda(startStatus, "Destroy propagation start event");
        requireCuda(finishStatus, "Destroy propagation finish event");
    }
};

// The initial GPU state stays fixed across the four scenarios.
struct HostStateBuffers {
    std::vector<DeviceState> initial;
    std::vector<DeviceState> result;

    explicit HostStateBuffers(int count) : initial(count, 0), result(count) {
        initial.front() = 1;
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
    HostStateBuffers& host,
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
        static_cast<size_t>(count) * sizeof(DeviceState);

    std::vector<int> initial(count, 0);
    std::vector<int> isolated(count, 0);
    std::vector<int> protectedNodes(count, 0);
    auto& gpuResult = host.result;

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
    PropagationEvents propagation;
    propagation.create();

    // Begin end-to-end GPU measurement.
    auto gpuStart = Clock::now();

    device.allocate(bytes);
    DeviceState* deviceCurrent = device.current;
    DeviceState* deviceNext = device.next;

#ifdef CYBERSHIELD_PROFILE_MEMORY
    auto allocationFinish = Clock::now();
#endif

    // Transfer input data to the GPU.
    requireCuda(
        cudaMemcpy(
            deviceCurrent,
            host.initial.data(),
            bytes,
            cudaMemcpyHostToDevice
        ),
        "Copy initial states"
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

        requireCuda(
            cudaEventRecord(propagation.start),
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
            isolatedComputer - 1,
            protectedComputer - 1,
            count
        );

        // Detect kernel launch errors without blocking
        // the host until the kernel finishes.
        requireCuda(
            cudaGetLastError(),
            "Launch propagation kernel"
        );

        // Swap host-side device pointer values.
        //
        // Previously submitted kernels retain their original
        // pointer arguments. The next kernel receives the
        // swapped buffer addresses.
        DeviceState* temporary = deviceCurrent;

        deviceCurrent = deviceNext;
        deviceNext = temporary;
    }

    if (steps > 0) {

        // Record completion after all queued kernels.
        requireCuda(
            cudaEventRecord(propagation.finish),
            "Record propagation finish"
        );

        // Wait once for all preceding propagation kernels.
        // This also checks for asynchronous execution errors
        // reported by the CUDA runtime.
        requireCuda(
            cudaEventSynchronize(propagation.finish),
            "Synchronize propagation timing"
        );

        float propagationTime = 0.0f;

        requireCuda(
            cudaEventElapsedTime(
                &propagationTime,
                propagation.start,
                propagation.finish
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
    requireCuda(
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
    propagation.release();

    // Compare complete CPU and GPU state arrays.
    bool match = std::equal(cpuResult.begin(), cpuResult.end(), gpuResult.begin(), gpuResult.end());

    bool expectedMatch =
        cpuResult == expected &&
        std::equal(expected.begin(), expected.end(), gpuResult.begin(), gpuResult.end());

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

        requireCuda(
            cudaGetDevice(&device),
            "Read active GPU"
        );

        requireCuda(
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
        HostStateBuffers host(count);
        bool baseline = runScenario(
            "No defence",
            0,
            0,
            count,
            steps,
            threadsPerBlock,
            timings[0],
            buffers,
            host,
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
            host,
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
            host,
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
            host,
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
