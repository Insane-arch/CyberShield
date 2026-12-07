
# CPU and CUDA Performance Timing

## Project Members

- Muhammad Hamza Naseer - 247121
- Sultan Majeed - 247187

## Implemented By

Muhammad Hamza Naseer - 247121

Date: December 7, 2026

## Objective

Implement CPU and GPU execution timing within
the CyberShield containment simulator.

Measure sequential CPU execution, GPU propagation,
end-to-end GPU execution and relative speedup
while preserving simulation correctness.

## Implementation Files

| File | Responsibility |
|---|---|
| cuda/CudaContainment.cu | CPU and GPU timing implementation |
| cuda/CudaUtils.h | Shared CUDA utility functions |
| cuda/CpuSimulation.h | Sequential CPU reference simulation |
| scripts/check-cuda-timing.ps1 | Automated timing validation |
| scripts/build-cuda.cmd | Integrated regression automation |

## Hardware and Software Environment

| Component | Specification |
|---|---|
| GPU | NVIDIA GeForce RTX 3060 Laptop GPU |
| GPU Memory | 6 GiB |
| Streaming Multiprocessors | 30 |
| Compute Capability | 8.6 |
| CUDA Toolkit | 12.8 |
| Compilation Architecture | sm_86 |
| MSVC Toolset | 14.44.35207 |
| Operating System | Windows |
| Benchmark Block Size | 128 |

## Timing Architecture

```mermaid
flowchart TD
    A[Simulation Input] --> B[CPU Simulation]
    A --> C[GPU Simulation]
    B --> D[CPU Wall Clock Timing]
    C --> E[GPU Memory Allocation]
    E --> F[Host to Device Transfer]
    F --> G[CUDA Event Start]
    G --> H[Propagation Kernels]
    H --> I[CUDA Event Finish]
    I --> J[Device to Host Transfer]
    J --> K[GPU Memory Release]
    K --> L[GPU Total Timing]
    D --> M[Correctness Verification]
    L --> M
    M --> N[Performance Comparison]
    N --> O[Speedup Calculation]
```

## CPU Timing Methodology

The sequential CPU simulation is measured using
the C++ steady clock.

```cpp
using Clock = std::chrono::steady_clock;
```

Execution time is calculated from the difference
between the simulation start and finish timestamps.

```cpp
std::chrono::duration<double, std::milli>(
    finish - start
).count();
```

The steady clock provides monotonic elapsed-time
measurement.

## GPU Propagation Timing

CUDA events measure the propagation interval.

The implementation uses:

- cudaEventCreate
- cudaEventRecord
- cudaEventSynchronize
- cudaEventElapsedTime
- cudaEventDestroy

The measured interval includes propagation kernel
execution and synchronization-related gaps between
successive simulation steps.

It does not represent isolated kernel execution time.

## End-to-End GPU Timing

The GPU total measurement uses the host steady clock.

The measured operations include:

- GPU memory allocation.
- Host-to-device transfers.
- Propagation kernel launches.
- Synchronization between simulation steps.
- Device-to-host result transfers.
- GPU memory release.

Timing event creation and destruction are excluded.

## Speedup Calculation

GPU speedup is calculated using:

```text
Speedup = CPU Execution Time / GPU Total Execution Time
```

| Speedup | Meaning |
|---|---|
| Greater than 1 | GPU execution is faster |
| Equal to 1 | CPU and GPU execution times are equal |
| Less than 1 | CPU execution is faster |

Combined speedup is calculated using combined CPU
and GPU execution times rather than averaging
individual scenario speedups.

## Execution Commands

### Small Network

```powershell
.\out\CudaContainment.exe 99 100 128
```

### Medium Network

```powershell
.\out\CudaContainment.exe 499 500 128
```

### Large Network

```powershell
.\out\CudaContainment.exe 999 1000 128
```

### Zero-Step Boundary Test

```powershell
.\out\CudaContainment.exe 0 100 128
```

## Verified Simulation Correctness

| Scenario | 100 Computers | 500 Computers | 1000 Computers |
|---|---:|---:|---:|
| No defence | 100 | 500 | 1000 |
| Isolate source | 1 | 1 | 1 |
| Isolate middle | 50 | 250 | 500 |
| Protect middle | 50 | 250 | 500 |

All CPU and GPU state arrays matched independently
calculated expected states.

## Recorded Performance Results

All execution times are expressed in milliseconds.

The following results were collected on
December 6, 2026.

### Small Network

Configuration:

- Computers: 100
- Simulation steps: 99
- Threads per block: 128
- GPU blocks: 1

| Scenario | CPU Time | GPU Spread | GPU Total | Speedup |
|---|---:|---:|---:|---:|
| No defence | 0.107900 | 1.538048 | 2.283200 | 0.0473x |
| Isolate Computer 1 | 0.036900 | 1.492992 | 1.990400 | 0.0185x |
| Isolate Computer 51 | 0.082100 | 1.288192 | 1.754300 | 0.0468x |
| Protect Computer 51 | 0.088000 | 1.406976 | 1.914000 | 0.0460x |
| Combined total | 0.314900 | 5.726208 | 7.941900 | 0.0397x |

### Medium Network

Configuration:

- Computers: 500
- Simulation steps: 499
- Threads per block: 128
- GPU blocks: 4

| Scenario | CPU Time | GPU Spread | GPU Total | Speedup |
|---|---:|---:|---:|---:|
| No defence | 2.290600 | 6.581312 | 7.558800 | 0.3030x |
| Isolate Computer 1 | 0.644000 | 6.053632 | 6.999200 | 0.0920x |
| Isolate Computer 251 | 2.016800 | 7.070720 | 8.381100 | 0.2406x |
| Protect Computer 251 | 1.948300 | 13.298688 | 14.208200 | 0.1371x |
| Combined total | 6.899700 | 33.004352 | 37.147300 | 0.1857x |

### Large Network

Configuration:

- Computers: 1000
- Simulation steps: 999
- Threads per block: 128
- GPU blocks: 8

| Scenario | CPU Time | GPU Spread | GPU Total | Speedup |
|---|---:|---:|---:|---:|
| No defence | 8.696500 | 13.734912 | 14.845300 | 0.5858x |
| Isolate Computer 1 | 2.464200 | 15.198208 | 16.403200 | 0.1502x |
| Isolate Computer 501 | 7.118900 | 16.879616 | 18.115100 | 0.3930x |
| Protect Computer 501 | 7.203000 | 22.724607 | 23.543200 | 0.3059x |
| Combined total | 25.482600 | 68.537343 | 72.906800 | 0.3495x |

## Combined Performance Comparison

| Computers | Steps | CPU Time | GPU Total | Speedup |
|---:|---:|---:|---:|---:|
| 100 | 99 | 0.314900 | 7.941900 | 0.0397x |
| 500 | 499 | 6.899700 | 37.147300 | 0.1857x |
| 1000 | 999 | 25.482600 | 72.906800 | 0.3495x |

```mermaid
xychart-beta
    title "CPU and GPU Execution Time (ms)"
    x-axis [100, 500, 1000]
    y-axis "Milliseconds" 0 --> 80
    bar [0.3149, 6.8997, 25.4826]
    bar [7.9419, 37.1473, 72.9068]
```

The first bar series represents CPU execution time.

The second bar series represents GPU total
execution time.

## Performance Analysis

The sequential CPU implementation outperformed
the GPU implementation in all three tested
network configurations.

However, the measured GPU speedup increased
as the tested workload increased.

| Computers | GPU Speedup | CPU Performance Advantage |
|---:|---:|---:|
| 100 | 0.0397x | 25.22x |
| 500 | 0.1857x | 5.38x |
| 1000 | 0.3495x | 2.86x |

Potential contributing factors include:

- GPU memory allocation overhead.
- Host-to-device and device-to-host transfers.
- Repeated kernel launch overhead.
- Synchronization after every propagation step.
- Limited parallel workload.
- Incomplete utilization of GPU hardware resources.

These are potential contributing factors rather
than independently measured bottlenecks.

## Zero-Step Boundary Verification

| Parameter | Verified Result |
|---|---:|
| Computers | 100 |
| Simulation Steps | 0 |
| CPU Total Time | 0.004700 ms |
| GPU Propagation Time | 0.000000 ms |
| GPU Total Time | 2.844900 ms |
| Speedup | 0.0017x |
| Correctness Comparisons | 4/4 |
| Exit Code | 0 |

No propagation kernels are launched when the
simulation step count is zero.

GPU total time remains positive because allocation,
memory transfers and resource release still occur.

## Automated Timing Validation

Execute the independent timing checks using:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\check-cuda-timing.ps1
```

The timing validation script checks:

- Successful simulation execution.
- CPU and GPU state correctness.
- Availability of performance measurements.
- Expected scenario names and timing rows.
- Finite and nonnegative timing values.
- Positive GPU total execution time.
- Numerical consistency of reported speedup.
- Combined timing aggregation.
- Zero-step propagation timing.
- Positive-step propagation timing.

The script accounts for rounding differences
between printed timing values and speedup values.

## Verified Timing Test Results

Results collected on December 7, 2026.

| Configuration | Steps | Computers | Block Size | Result |
|---|---:|---:|---:|---|
| Zero simulation steps | 0 | 100 | 128 | PASS |
| Single simulation step | 1 | 100 | 128 | PASS |
| Small network | 99 | 100 | 128 | PASS |
| Medium network | 499 | 500 | 128 | PASS |
| Large network | 999 | 1000 | 128 | PASS |
| Minimum block size | 99 | 100 | 32 | PASS |
| Maximum block size | 99 | 100 | 1024 | PASS |

| Summary | Result |
|---|---:|
| Total Checks | 7 |
| Passed | 7 |
| Failed | 0 |
| Exit Code | 0 |

## Integrated Regression Verification

The timing validation script has been integrated
into the primary CUDA build process.

```powershell
cmd.exe /c scripts\build-cuda.cmd
```

The integrated build now contains ten stages.

| Test Category | Total | Passed | Failed |
|---|---:|---:|---:|
| CPU Reference Checks | 4 | 4 | 0 |
| CUDA Step Checks | 11 | 11 | 0 |
| CUDA Network Size Checks | 10 | 10 | 0 |
| CUDA Block Size Checks | 16 | 16 | 0 |
| CUDA Utility Checks | 39 | 39 | 0 |
| Fatal Error Handling | 1 | 1 | 0 |
| CUDA Timing Checks | 7 | 7 | 0 |
| Total | 88 | 88 | 0 |

All ten build stages completed successfully
with overall exit code 0.

## Regression Suite Growth

| Development Stage | Automated Checks |
|---|---:|
| Initial Regression Suite | 25 |
| Block Size Integration | 41 |
| Utility Integration | 81 |
| Timing Validation Integration | 88 |

## Screenshot Evidence

The screenshots were collected during separate
verification executions on December 7, 2026.

Execution times may differ from the initial
measurements recorded on December 6.

### Small Network Performance

![CUDA timing with 100 computers](screenshots/cuda-timing-network-100.png)

**Figure 1:** CPU and GPU performance measurements
for 100 computers, 99 simulation steps and
128 threads per block.

### Medium Network Performance

![CUDA timing with 500 computers](screenshots/cuda-timing-network-500.png)

**Figure 2:** CPU and GPU performance comparison
for 500 computers and 499 simulation steps,
using four GPU blocks.

### Large Network Performance

![CUDA timing with 1000 computers](screenshots/cuda-timing-network-1000.png)

**Figure 3:** CPU and GPU execution timing
for 1000 computers and 999 simulation steps,
using eight GPU blocks.

### Zero-Step Boundary Verification

![CUDA zero-step timing verification](screenshots/cuda-timing-zero-step.png)

**Figure 4:** Zero-step simulation verification
demonstrating zero GPU propagation time while
GPU allocation and transfer overhead remains.

### Integrated Regression Verification

![CUDA integrated timing regression verification](screenshots/cuda-timing-regression-verification.png)

**Figure 5:** Integrated regression verification
including all seven timing configuration checks
and the complete 88-check regression suite.

## Benefits

- Direct CPU and GPU performance comparison.
- Separate propagation and GPU total measurements.
- Automatic speedup calculation.
- Independent timing consistency validation.
- Preservation of simulation correctness.
- Single-command regression verification.
- Foundation for repeated performance benchmarking.
- Baseline measurements for future optimization.

## Limitations

The recorded performance results are single-run
observations rather than statistical benchmarks.

Dedicated warm-up iterations and repeated trials
have not yet been implemented.

Network size and simulation step count both increase
across the tested configurations.

The GPU propagation interval includes synchronization
gaps and is not pure kernel execution time.

The GPU total measurement excludes timing event
creation and destruction.

The timing validation tests verify numerical
consistency rather than physical clock accuracy.

GPU occupancy and individual performance bottlenecks
have not been independently profiled.

The current CUDA implementation has not demonstrated
a speedup above 1.0x in the recorded configurations.

## Future Improvements

- Repeated benchmark execution.
- Dedicated warm-up iterations.
- Minimum, maximum, mean and median timing.
- CSV benchmark result export.
- Larger network performance evaluation.
- CUDA synchronization optimization.
- GPU memory reuse.
- Block-size performance comparison.
- CPU and GPU graphical performance dashboard.

## Conclusion

CPU and GPU execution timing has been successfully
implemented within the CyberShield containment
simulation.

All four manually tested configurations preserved
CPU and GPU state correctness.

All seven dedicated timing configuration checks
passed successfully.

The complete integrated regression suite now
contains 88 verified checks with zero failures.

The recorded measurements establish a baseline
for subsequent CUDA performance optimization.

## Related Documentation

- [CUDA Configuration](cuda-configuration.md)
- [CUDA Block Configuration](cuda-block-configuration.md)
- [CUDA Architecture](cuda-architecture.md)
- [CUDA Device Information](cuda-device-information.md)
- [Shared CUDA Utilities](cuda-utilities.md)
- [Portable CUDA Build](cuda-portable-build.md)
