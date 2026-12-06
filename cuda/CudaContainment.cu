
#include <cuda_runtime.h>
#include "CpuSimulation.h"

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

constexpr int DEFAULT_BLOCK_SIZE = 128;
constexpr int MIN_BLOCK_SIZE = 32;
constexpr int MAX_BLOCK_SIZE = 1024;

// Check CUDA runtime operations.
void checkCuda(cudaError_t result, const char* operation) {
    if (result != cudaSuccess) {
        std::fprintf(
            stderr,
            "%s failed: %s\n",
            operation,
            cudaGetErrorString(result)
        );

        std::exit(EXIT_FAILURE);
    }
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

// Calculate the required number of GPU blocks.
int calculateBlocks(int computers, int threadsPerBlock) {
    return (computers + threadsPerBlock - 1) / threadsPerBlock;
}

// GPU kernel: one thread processes one simulated computer.
__global__ void spreadOneStep(
    const int* current,
    int* next,
    const int* isolated,
    const int* protectedNodes,
    int count
) {
    int index = blockIdx.x * blockDim.x + threadIdx.x;

    // Prevent out-of-bounds memory access.
    if (index >= count) {
        return;
    }

    next[index] = current[index];

    // Preserve compromised states and defence conditions.
    if (current[index] != 0 ||
        isolated[index] != 0 ||
        protectedNodes[index] != 0) {
        return;
    }

    bool receivesAttack = false;

    // Check the left neighbour.
    if (index > 0 &&
        current[index - 1] != 0 &&
        isolated[index - 1] == 0) {
        receivesAttack = true;
    }

    // Check the right neighbour.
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

    // CyberShield supports power-of-two configurations.
    if ((threadsPerBlock & (threadsPerBlock - 1)) != 0) {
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

// Calculate independent expected states for a chain network.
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

// Execute and verify a CPU/GPU simulation scenario.
bool runScenario(
    const std::string& name,
    int isolatedComputer,
    int protectedComputer,
    int count,
    int steps,
    int threadsPerBlock
) {
    if (isolatedComputer < 0 ||
        isolatedComputer > count ||
        protectedComputer < 0 ||
        protectedComputer > count) {
        throw std::invalid_argument(
            "Invalid defence computer ID."
        );
    }

    size_t bytes =
        static_cast<size_t>(count) * sizeof(int);

    std::vector<int> initial(count, 0);
    std::vector<int> isolated(count, 0);
    std::vector<int> protectedNodes(count, 0);
    std::vector<int> gpuResult(count, 0);

    // Computer 1 is initially compromised.
    initial[0] = 1;

    if (isolatedComputer > 0) {
        isolated[isolatedComputer - 1] = 1;
    }

    if (protectedComputer > 0) {
        protectedNodes[protectedComputer - 1] = 1;
    }

    // Independent expected result.
    std::vector<int> expected = expectedStates(
        count,
        steps,
        isolatedComputer,
        protectedComputer
    );

    // Sequential CPU reference simulation.
    std::vector<int> cpuResult = simulateCpu(
        initial,
        isolated,
        protectedNodes,
        steps
    );

    int* deviceCurrent = nullptr;
    int* deviceNext = nullptr;
    int* deviceIsolated = nullptr;
    int* deviceProtected = nullptr;

    // Allocate GPU memory.
    checkCuda(
        cudaMalloc(
            reinterpret_cast<void**>(&deviceCurrent),
            bytes
        ),
        "Allocate current states"
    );

    checkCuda(
        cudaMalloc(
            reinterpret_cast<void**>(&deviceNext),
            bytes
        ),
        "Allocate next states"
    );

    checkCuda(
        cudaMalloc(
            reinterpret_cast<void**>(&deviceIsolated),
            bytes
        ),
        "Allocate isolation flags"
    );

    checkCuda(
        cudaMalloc(
            reinterpret_cast<void**>(&deviceProtected),
            bytes
        ),
        "Allocate protection flags"
    );

    // Transfer simulation data to GPU.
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
            deviceIsolated,
            isolated.data(),
            bytes,
            cudaMemcpyHostToDevice
        ),
        "Copy isolation flags"
    );

    checkCuda(
        cudaMemcpy(
            deviceProtected,
            protectedNodes.data(),
            bytes,
            cudaMemcpyHostToDevice
        ),
        "Copy protection flags"
    );

    int blocks = calculateBlocks(
        count,
        threadsPerBlock
    );

    // Execute synchronous simulation steps.
    for (int step = 0; step < steps; ++step) {

        spreadOneStep<<<blocks, threadsPerBlock>>>(
            deviceCurrent,
            deviceNext,
            deviceIsolated,
            deviceProtected,
            count
        );

        checkCuda(
            cudaGetLastError(),
            "Launch propagation kernel"
        );

        checkCuda(
            cudaDeviceSynchronize(),
            "Complete propagation step"
        );

        // Swap buffers after completing each step.
        int* temporary = deviceCurrent;
        deviceCurrent = deviceNext;
        deviceNext = temporary;
    }

    // Retrieve final simulation states.
    checkCuda(
        cudaMemcpy(
            gpuResult.data(),
            deviceCurrent,
            bytes,
            cudaMemcpyDeviceToHost
        ),
        "Copy final states"
    );

    // Release GPU memory.
    checkCuda(
        cudaFree(deviceCurrent),
        "Free current states"
    );

    checkCuda(
        cudaFree(deviceNext),
        "Free next states"
    );

    checkCuda(
        cudaFree(deviceIsolated),
        "Free isolation flags"
    );

    checkCuda(
        cudaFree(deviceProtected),
        "Free protection flags"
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

int main(int argc, char* argv[]) {

    std::printf("CyberShield - CPU and CUDA Comparison\n");
    std::printf("Muhammad Hamza Naseer - 247121\n");
    std::printf("Sultan Majeed - 247187\n\n");

    try {
        // Validate command-line arguments.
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

        // Read the active CUDA device.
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

        // Preserve Java/CUDA defence alignment.
        int middle = count / 2 + 1;

        int blocks = calculateBlocks(
            count,
            threadsPerBlock
        );

        int launchedThreads = blocks * threadsPerBlock;
        int unusedThreads = launchedThreads - count;

        // Display GPU execution configuration.
        std::printf("GPU: %s\n", properties.name);
        std::printf("Computers: %d\n", count);
        std::printf("Simulation steps: %d\n", steps);

        std::printf(
            "Threads per block: %d\n",
            threadsPerBlock
        );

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

        // Scenario 1: no defence.
        bool baseline = runScenario(
            "No defence",
            0,
            0,
            count,
            steps,
            threadsPerBlock
        );

        // Scenario 2: isolate the initially compromised computer.
        bool source = runScenario(
            "Isolate Computer 1",
            1,
            0,
            count,
            steps,
            threadsPerBlock
        );

        // Scenario 3: isolate the middle computer.
        bool middleIsolation = runScenario(
            "Isolate Computer " + std::to_string(middle),
            middle,
            0,
            count,
            steps,
            threadsPerBlock
        );

        // Scenario 4: protect the middle computer.
        bool protection = runScenario(
            "Protect Computer " + std::to_string(middle),
            0,
            middle,
            count,
            steps,
            threadsPerBlock
        );

        bool passed =
            baseline &&
            source &&
            middleIsolation &&
            protection;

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
