
# Shared CUDA Utility Library

## Project Members

- Muhammad Hamza Naseer - 247121
- Sultan Majeed - 247187

## Implemented By

Muhammad Hamza Naseer - 247121

Date: December 6, 2026

## Objective

Introduce a reusable CUDA utility header to centralize
common functions, reduce code duplication and improve
maintainability across CyberShield CUDA implementations.

## Implementation Files

| File | Responsibility |
|---|---|
| cuda/CudaUtils.h | Shared CUDA utility functions |
| cuda/CudaSmokeTest.cu | Basic GPU computation verification |
| cuda/CudaContainment.cu | GPU containment simulation |
| cuda/CudaDeviceInfo.cu | GPU hardware information |
| cuda/CudaUtilsChecks.cu | Automated utility function checks |

## Software Architecture

```mermaid
flowchart TD
    A[CudaUtils.h]
    A --> B[CudaSmokeTest.cu]
    A --> C[CudaContainment.cu]
    A --> D[CudaDeviceInfo.cu]
    A --> E[CudaUtilsChecks.cu]
```

All CUDA implementations access reusable functions
through the cybershield::cuda namespace.

The header uses include guards and inline functions
to support integration across multiple source files.

## Reusable Functions

| Function | Responsibility |
|---|---|
| checkCuda | Validate CUDA operation status |
| calculateBlocks | Calculate required GPU blocks |
| isPowerOfTwo | Validate positive powers of two |
| toKibibytes | Convert bytes to KiB |
| toMebibytes | Convert bytes to MiB |
| toGibibytes | Convert bytes to GiB |

## Centralized CUDA Error Handling

The checkCuda function validates CUDA runtime
operation results.

Successful operations continue execution normally.

Failed operations display an error message containing
the operation name and CUDA error description before
terminating with a nonzero exit code.

This provides consistent error reporting across
all CUDA implementations.

## GPU Block Calculation

The shared block calculation function uses integer
division and remainder-based rounding.

```cpp
return elements / threadsPerBlock +
       (elements % threadsPerBlock != 0);
```

This approach avoids the addition overflow that can
occur in conventional ceiling division formulas.

Both input arguments must be positive.

### Verified Block Calculations

| Elements | Threads per Block | Required Blocks |
|---:|---:|---:|
| 1 | 32 | 1 |
| 31 | 32 | 1 |
| 32 | 32 | 1 |
| 33 | 32 | 2 |
| 100 | 128 | 1 |
| 129 | 32 | 5 |
| 129 | 128 | 2 |
| 10000 | 128 | 79 |
| 4096 | 1024 | 4 |

The maximum signed integer boundary test also passed
without addition overflow.

## Power-of-Two Validation

The reusable validation function checks whether
a number is a positive power of two.

```cpp
return value > 0 &&
       (value & (value - 1)) == 0;
```

This supports CyberShield block-size validation.

Zero, negative numbers and non-power-of-two values
are rejected.

Application-specific minimum and maximum block sizes
are validated separately.

## Memory Unit Conversions

The shared header provides binary memory conversions.

| Unit | Conversion |
|---|---|
| KiB | Bytes / 1024 |
| MiB | Bytes / 1048576 |
| GiB | Bytes / 1073741824 |

These functions are used by the CUDA device
information utility to display GPU memory and
cache specifications.

## Integration Verification

### CUDA Smoke Test

| Parameter | Verified Result |
|---|---|
| Input Elements | 8 |
| Threads per Block | 32 |
| GPU Blocks | 1 |
| Shared Header | CudaUtils.h |
| Computation Result | 2 4 6 8 10 12 14 16 |
| Verification | PASS |
| Exit Code | 0 |

### CUDA Containment Simulation

The CUDA containment implementation successfully
passed all existing regression checks after
integration with the shared header.

| Test Category | Passed |
|---|---:|
| CPU Reference Checks | 4/4 |
| CUDA Step Checks | 11/11 |
| CUDA Network Size Checks | 10/10 |
| CUDA Block Size Checks | 16/16 |
| Total | 41/41 |

### CPU/GPU State Comparison

Configuration:

- Computers: 100
- Simulation steps: 99
- Threads per block: 128
- GPU blocks: 1
- Configured threads: 128
- Active simulation threads: 100
- Unused threads: 28

| Scenario | CPU | GPU | Result |
|---|---:|---:|---|
| No defence | 100 | 100 | PASS |
| Isolate Computer 1 | 1 | 1 | PASS |
| Isolate Computer 51 | 50 | 50 | PASS |
| Protect Computer 51 | 50 | 50 | PASS |

All four CPU/GPU state comparisons passed.

### CUDA Device Information Utility

The GPU information utility successfully reused
shared error handling, memory conversions and
power-of-two validation.

| Verification Stage | Result |
|---|---|
| Compiler Initialization | PASS |
| CUDA Compiler Availability | PASS |
| Source Compilation | PASS |
| GPU Information Retrieval | PASS |
| Total Stages | 4/4 |
| Exit Code | 0 |

## Automated Utility Checks

The dedicated utility test suite independently
validates reusable functions and boundary cases.

Execute the compiled test suite using:

```powershell
.\out\CudaUtilsChecks.exe
```

### Verified Test Results

| Test Category | Total | Passed | Failed |
|---|---:|---:|---:|
| GPU Block Calculations | 10 | 10 | 0 |
| Power-of-Two Validation | 16 | 16 | 0 |
| Memory Conversions | 12 | 12 | 0 |
| Successful Error Handling | 1 | 1 | 0 |
| Total | 39 | 39 | 0 |

All 39 automated utility checks passed with exit
code 0.

## Fatal Error-Handling Verification

The fatal error-handling test is executed separately.

```powershell
.\out\CudaUtilsChecks.exe --test-error
Write-Host "Exit code: $LASTEXITCODE"
```

Verified output:

```text
ERROR: Intentional error-handler test failed: invalid argument
Exit code: 1
```

The nonzero exit code is intentional and confirms
that the shared error handler terminates execution
when supplied with a CUDA error status.

## Combined Regression Results

| Test Suite | Passed |
|---|---:|
| CPU Reference Checks | 4/4 |
| CUDA Step Checks | 11/11 |
| CUDA Network Size Checks | 10/10 |
| CUDA Block Size Checks | 16/16 |
| CUDA Utility Checks | 39/39 |
| Fatal Error-Handling Check | 1/1 |
| Total | 81/81 |

These results were collected from separate test
executions.

The dedicated utility tests are not yet integrated
into the main CUDA build script.

## Screenshot Evidence

### Shared Header Smoke Test

![CUDA shared utility smoke test](screenshots/cuda-utils-smoke-test.png)

**Figure 1:** Successful GPU computation using the
shared CUDA utility header, with correct numerical
results and exit code 0.

### Containment Integration Verification

![CUDA containment shared utility verification](screenshots/cuda-utils-containment-verification.png)

**Figure 2:** The containment simulation successfully
uses the shared utility header while preserving
CPU and GPU state consistency across all four
defence scenarios.

### Automated Utility Checks

![CUDA automated utility checks](screenshots/cuda-utils-automated-checks.png)

**Figure 3:** All 39 dedicated utility function checks
pass, including block calculation, power-of-two
validation and memory conversion tests.

### Fatal Error-Handling Verification

![CUDA fatal error handling verification](screenshots/cuda-utils-error-handling.png)

**Figure 4:** The intentional CUDA error is correctly
reported and terminates execution with exit code 1.

## Benefits

- Reduced source code duplication.
- Centralized CUDA error handling.
- Reusable GPU block calculation.
- Consistent binary memory conversions.
- Improved software modularity.
- Independent utility function verification.
- Easier maintenance and future development.

## Limitations

The block calculation function requires positive
input arguments and does not independently reject
invalid divisors.

Fatal CUDA errors terminate the current process
rather than supporting recoverable error handling.

The dedicated utility checks have not yet been
integrated into the primary automated build.

Performance improvements have not been measured
because this stage focuses on software refactoring.

## Conclusion

The reusable CUDA utility header has been successfully
integrated into three CyberShield CUDA programs.

All integration tests passed, including 41 existing
regression checks and 40 dedicated utility tests.

The shared implementation improves maintainability
while preserving verified simulation behavior.

## Related Documentation

- [CUDA Configuration](cuda-configuration.md)
- [CUDA Block Configuration](cuda-block-configuration.md)
- [CUDA Architecture](cuda-architecture.md)
- [CUDA Device Information](cuda-device-information.md)
- [Automated CUDA Verification](cuda-automated-testing.md)
