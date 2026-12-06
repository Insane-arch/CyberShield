
#include "CudaUtils.h"

#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <limits>

using namespace cybershield::cuda;

// CyberShield - CUDA Utility Function Checks
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187

int totalChecks = 0;
int passedChecks = 0;
int failedChecks = 0;

void check(const char* name, bool passed) {

    ++totalChecks;

    if (passed) {
        ++passedChecks;
    } else {
        ++failedChecks;
    }

    std::printf(
        "%-6s %s\n",
        passed ? "PASS" : "FAIL",
        name
    );
}

bool approximatelyEqual(double actual, double expected) {
    return std::fabs(actual - expected) < 0.000001;
}

void testBlockCalculations() {

    std::printf("\n=== GPU BLOCK CALCULATION CHECKS ===\n");

    check(
        "Single element",
        calculateBlocks(1, 32) == 1
    );

    check(
        "Below block boundary",
        calculateBlocks(31, 32) == 1
    );

    check(
        "Exact block boundary",
        calculateBlocks(32, 32) == 1
    );

    check(
        "Above block boundary",
        calculateBlocks(33, 32) == 2
    );

    check(
        "100 computers with 128 threads",
        calculateBlocks(100, 128) == 1
    );

    check(
        "129 computers with 32 threads",
        calculateBlocks(129, 32) == 5
    );

    check(
        "129 computers with 128 threads",
        calculateBlocks(129, 128) == 2
    );

    check(
        "10000 computers with 128 threads",
        calculateBlocks(10000, 128) == 79
    );

    check(
        "Exact multiple of 1024",
        calculateBlocks(4096, 1024) == 4
    );

    check(
        "Maximum integer without addition overflow",
        calculateBlocks(
            std::numeric_limits<int>::max(),
            2
        ) == std::numeric_limits<int>::max() / 2 + 1
    );
}

void testPowerOfTwo() {

    std::printf("\n=== POWER-OF-TWO CHECKS ===\n");

    check("Zero rejected", !isPowerOfTwo(0));
    check("Negative rejected", !isPowerOfTwo(-32));
    check("One accepted", isPowerOfTwo(1));
    check("Two accepted", isPowerOfTwo(2));
    check("Three rejected", !isPowerOfTwo(3));

    check("32 accepted", isPowerOfTwo(32));
    check("64 accepted", isPowerOfTwo(64));
    check("128 accepted", isPowerOfTwo(128));
    check("256 accepted", isPowerOfTwo(256));
    check("512 accepted", isPowerOfTwo(512));
    check("1024 accepted", isPowerOfTwo(1024));

    check("48 rejected", !isPowerOfTwo(48));
    check("100 rejected", !isPowerOfTwo(100));
    check("1023 rejected", !isPowerOfTwo(1023));

    check(
        "Maximum integer rejected",
        !isPowerOfTwo(std::numeric_limits<int>::max())
    );

    check(
        "Minimum integer rejected",
        !isPowerOfTwo(std::numeric_limits<int>::min())
    );
}

void testMemoryConversions() {

    std::printf("\n=== MEMORY CONVERSION CHECKS ===\n");

    constexpr size_t KiB = 1024;
    constexpr size_t MiB = KiB * 1024;
    constexpr size_t GiB = MiB * 1024;

    check(
        "Zero bytes to KiB",
        approximatelyEqual(toKibibytes(0), 0.0)
    );

    check(
        "1024 bytes to 1 KiB",
        approximatelyEqual(toKibibytes(KiB), 1.0)
    );

    check(
        "512 bytes to 0.5 KiB",
        approximatelyEqual(toKibibytes(512), 0.5)
    );

    check(
        "Shared memory conversion",
        approximatelyEqual(
            toKibibytes(48 * KiB),
            48.0
        )
    );

    check(
        "Zero bytes to MiB",
        approximatelyEqual(toMebibytes(0), 0.0)
    );

    check(
        "One MiB conversion",
        approximatelyEqual(toMebibytes(MiB), 1.0)
    );

    check(
        "Half MiB conversion",
        approximatelyEqual(
            toMebibytes(MiB / 2),
            0.5
        )
    );

    check(
        "L2 cache conversion",
        approximatelyEqual(
            toMebibytes(3 * MiB),
            3.0
        )
    );

    check(
        "Zero bytes to GiB",
        approximatelyEqual(toGibibytes(0), 0.0)
    );

    check(
        "One GiB conversion",
        approximatelyEqual(toGibibytes(GiB), 1.0)
    );

    check(
        "Half GiB conversion",
        approximatelyEqual(
            toGibibytes(GiB / 2),
            0.5
        )
    );

    check(
        "RTX 3060 6 GiB conversion",
        approximatelyEqual(
            toGibibytes(6ULL * GiB),
            6.0
        )
    );
}

void testErrorHandler() {

    std::printf("\n=== CUDA ERROR-HANDLING CHECKS ===\n");

    checkCuda(
        cudaSuccess,
        "Successful CUDA operation"
    );

    check(
        "Successful CUDA status continues execution",
        true
    );
}

int main(int argc, char* argv[]) {

    std::printf("CyberShield - CUDA Utility Checks\n");
    std::printf("Muhammad Hamza Naseer - 247121\n");
    std::printf("Sultan Majeed - 247187\n");

    // Separate process mode for testing fatal error handling.
    if (argc == 2 &&
        std::strcmp(argv[1], "--test-error") == 0) {

        checkCuda(
            cudaErrorInvalidValue,
            "Intentional error-handler test"
        );

        return EXIT_SUCCESS;
    }

    if (argc != 1) {

        std::fprintf(
            stderr,
            "Usage: CudaUtilsChecks.exe [--test-error]\n"
        );

        return EXIT_FAILURE;
    }

    testBlockCalculations();
    testPowerOfTwo();
    testMemoryConversions();
    testErrorHandler();

    std::printf("\n==============================================\n");
    std::printf("         CUDA UTILITY CHECK SUMMARY\n");
    std::printf("==============================================\n");

    std::printf("Total checks: %d\n", totalChecks);
    std::printf("Passed:       %d\n", passedChecks);
    std::printf("Failed:       %d\n", failedChecks);

    std::printf("==============================================\n");

    if (failedChecks == 0) {

        std::printf("\nALL CUDA UTILITY CHECKS PASSED\n");

        return EXIT_SUCCESS;
    }

    std::printf("\nCUDA UTILITY CHECKS FAILED\n");

    return EXIT_FAILURE;
}
