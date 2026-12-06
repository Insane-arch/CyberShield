
# Automated CUDA Verification

## Project Members

- Muhammad Hamza Naseer - 247121
- Sultan Majeed - 247187

## Implemented By

Muhammad Hamza Naseer - 247121

Date: December 6, 2026

## Objective

Provide an automated build and regression verification
system for the CyberShield CUDA simulation.

The system verifies simulation correctness, command-line
validation, network boundaries and GPU block configurations.

## Implementation Files

| File | Responsibility |
|---|---|
| cuda/CpuReferenceChecks.cpp | Sequential CPU reference verification |
| scripts/check-cuda-steps.ps1 | Simulation step validation |
| scripts/check-cuda-sizes.ps1 | Network size verification |
| scripts/check-cuda-blocks.ps1 | GPU block configuration verification |
| scripts/build-cuda.cmd | Compilation and automated test execution |

## Automated Build Workflow

The build script performs six stages:

1. Compile CPU reference checks.
2. Compile the CUDA containment implementation.
3. Execute CPU reference checks.
4. Execute CUDA step-count checks.
5. Execute CUDA network-size checks.
6. Execute CUDA block-size checks.

Every stage must complete successfully before the
build reports an overall passing result.

If compilation or verification fails, the script
terminates with a nonzero exit code.

## Execution Command

```powershell
cmd.exe /c scripts\build-cuda.cmd
```

## Block Size Verification

The dedicated block-size testing script verifies
valid configurations and rejects invalid input.

### Valid Configuration Tests

| Test | Result |
|---|---|
| 32 threads per block | PASS |
| 64 threads per block | PASS |
| 128 threads per block | PASS |
| 256 threads per block | PASS |
| 512 threads per block | PASS |
| 1024 threads per block | PASS |
| Default block size | PASS |
| Zero simulation steps | PASS |

### Invalid Configuration Tests

| Test | Result |
|---|---|
| Zero block size | PASS |
| Negative block size | PASS |
| Below minimum block size | PASS |
| Above maximum block size | PASS |
| Non-power-of-two block size | PASS |
| Decimal block size | PASS |
| Non-numeric block size | PASS |
| Integer overflow | PASS |

Invalid-input tests pass when the application
rejects the supplied argument with the expected
error message and a nonzero exit code.

## Independent Test Execution

The block-size tests can also be executed separately
after building the CUDA executable.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/check-cuda-blocks.ps1
```

## Verification Method

For valid configurations, the test script verifies:

- Successful process exit code.
- Correct number of simulated computers.
- Correct simulation step count.
- Correct threads per block.
- Correct GPU block calculation.
- Correct configured thread count.
- Correct active simulation thread count.
- Correct unused thread count.
- Matching CPU and GPU compromised computer totals.
- Successful complete-state verification.

For invalid configurations, the script verifies
the exit code and the expected validation message.

## Verified Regression Results

| Test Category | Total | Passed | Failed |
|---|---:|---:|---:|
| CPU reference checks | 4 | 4 | 0 |
| CUDA step-count checks | 11 | 11 | 0 |
| CUDA network-size checks | 10 | 10 | 0 |
| CUDA block-size checks | 16 | 16 | 0 |
| Total | 41 | 41 | 0 |

Success rate: 100 percent.

Build exit code: 0.

## Hardware Environment

| Component | Specification |
|---|---|
| GPU | NVIDIA GeForce RTX 3060 Laptop GPU |
| GPU Memory | 6 GB |
| CUDA Toolkit | 12.8 |
| C++ Toolchain | MSVC 14.44 |
| Development Environment | Visual Studio 2026 |
| Platform | Windows x64 |

## Screenshot Evidence

### Automated Block Size Tests

![Automated CUDA block size tests](screenshots/cuda-automated-block-tests.png)

**Figure 1:** All 16 automated block-size checks pass,
including eight valid configurations and eight
invalid-input validation cases.

### Complete Build Verification

![Complete automated CUDA build verification](screenshots/cuda-automated-build-verification.png)

**Figure 2:** The integrated CUDA build script
successfully compiles the implementation and
completes all 41 automated regression checks
with zero failures.

## Benefits

- Repeatable regression verification.
- Automated compilation and testing.
- Early detection of simulation errors.
- Consistent CPU and GPU correctness checks.
- Verification of command-line input handling.
- Support for future CUDA optimization.

## Current Limitations

The automated tests establish correctness for the
tested configurations and scenarios.

They do not measure GPU execution performance,
hardware occupancy or parallel speedup.

The build script currently uses a machine-specific
Visual Studio installation path.

The CUDA compiler also produces a non-blocking
architecture deprecation warning.

## Conclusion

The CUDA build and regression verification system
successfully completed all 41 automated checks.

The implementation is ready for further GPU
optimization and performance benchmarking.

## Related Documentation

- [CUDA Configuration](cuda-configuration.md)
- [Configurable CUDA Block Size](cuda-block-configuration.md)
- [CUDA Containment](cuda-containment.md)
