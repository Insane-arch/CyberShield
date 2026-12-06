
#ifndef CYBERSHIELD_CUDA_UTILS_H
#define CYBERSHIELD_CUDA_UTILS_H

#include <cuda_runtime.h>
#include <cstdio>
#include <cstdlib>

// CyberShield - Reusable CUDA Utilities
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187

namespace cybershield {
namespace cuda {

// Centralized CUDA runtime error handling.
inline void checkCuda(
    cudaError_t result,
    const char* operation
) {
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

// Calculate the number of blocks required for a
// one-dimensional CUDA kernel launch.
// Both arguments must be positive.
inline int calculateBlocks(
    int elements,
    int threadsPerBlock
) {
    return elements / threadsPerBlock +
           (elements % threadsPerBlock != 0);
}

// Convert bytes into binary memory units.
inline double toKibibytes(size_t bytes) {
    return static_cast<double>(bytes) / 1024.0;
}

inline double toMebibytes(size_t bytes) {
    return static_cast<double>(bytes) /
           (1024.0 * 1024.0);
}

inline double toGibibytes(size_t bytes) {
    return static_cast<double>(bytes) /
           (1024.0 * 1024.0 * 1024.0);
}

// Check whether a number is a positive power of two.
inline bool isPowerOfTwo(int value) {
    return value > 0 &&
           (value & (value - 1)) == 0;
}

} // namespace cuda
} // namespace cybershield

#endif // CYBERSHIELD_CUDA_UTILS_H
