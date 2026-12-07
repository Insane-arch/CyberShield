
# CUDA Repeated Performance Benchmark

## Project Members

- Muhammad Hamza Naseer - 247121
- Sultan Majeed - 247187

## Implemented By

Muhammad Hamza Naseer - 247121

Date: December 7, 2026

## Objective

Implement repeated CPU and GPU performance benchmarking
to improve measurement reliability and establish a
statistical baseline for future CUDA optimization.

The benchmark evaluates execution time, performance
variation, relative speedup and simulation correctness
across multiple network configurations.

## Implementation Files

| File | Responsibility |
|---|---|
| cuda/CudaContainment.cu | CPU and GPU simulation timing |
| scripts/benchmark-cuda.ps1 | Repeated benchmark execution |
| scripts/check-cuda-benchmark.ps1 | Automated benchmark validation |

## Hardware and Software Environment

| Component | Specification |
|---|---|
| GPU | NVIDIA GeForce RTX 3060 Laptop GPU |
| GPU Memory | 6 GiB |
| Compute Capability | 8.6 |
| Streaming Multiprocessors | 30 |
| CUDA Toolkit | 12.8 |
| Compilation Architecture | sm_86 |
| MSVC Toolset | 14.44.35207 |
| Operating System | Windows |
| Benchmark Environment | PowerShell |

## Benchmark Architecture

```mermaid
flowchart TD
    A[Benchmark Configuration] --> B[Validate Parameters]
    B --> C[Select Network Size]
    C --> D[Preliminary Warm-up Runs]
    D --> E[Measured Trials]
    E --> F[Execute CUDA Simulation]
    F --> G[Verify CPU and GPU Correctness]
    G --> H[Extract Timing Measurements]
    H --> I[Collect Trial Samples]
    I --> J[Calculate Statistics]
    J --> K[Calculate Median-Based Speedup]
    K --> L[Display Performance Results]
    L --> M{More Configurations}
    M -->|Yes| C
    M -->|No| N[Benchmark Summary]
```

## Configurable Parameters

| Parameter | Default | Supported Values |
|---|---|---|
| Computers | 100, 500, 1000 | 3 to 10000 |
| Trials | 5 | 1 to 100 |
| Warmups | 2 | 0 to 20 |
| BlockSize | 128 | 32, 64, 128, 256, 512, 1024 |

Simulation steps are automatically calculated
as the network size minus one.

```text
Simulation Steps = Computers - 1
```

## Benchmark Methodology

Each network configuration is evaluated using
preliminary executions followed by measured trials.

The benchmark performs the following operations:

1. Validate benchmark parameters.
2. Select the network configuration.
3. Execute preliminary warm-up runs.
4. Exclude warm-up measurements from statistics.
5. Execute the requested measured trials.
6. Verify simulation correctness.
7. Extract combined CPU and GPU timings.
8. Calculate descriptive statistics.
9. Calculate median-based speedup.
10. Identify the faster execution method.

Each execution launches a separate CUDA process.

Preliminary executions may reduce system-level
initialization effects but do not preserve the
CUDA context between processes.

## Statistical Calculations

### Minimum

The smallest observed measurement.

### Maximum

The largest observed measurement.

### Arithmetic Mean

```text
Mean = Sum of Measurements / Number of Measurements
```

### Median

The middle measurement after sorting the samples.

For an even number of samples, the median is the
average of the two middle measurements.

### Population Standard Deviation

```text
Variance = Sum((Measurement - Mean)^2) / N

Standard Deviation = Square Root of Variance
```

Population standard deviation describes variation
within the collected benchmark samples.

### Individual Trial Speedup

```text
Speedup = CPU Time / GPU Total Time
```

### Median-Based Speedup

```text
Median-Based Speedup = Median CPU Time / Median GPU Total Time
```

Median-based speedup is not necessarily equal to
the median of individual trial speedups.

## Benchmark Execution Commands

### Default Benchmark

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\benchmark-cuda.ps1
```

### Quick Benchmark

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\benchmark-cuda.ps1 -Computers 100 -Trials 3 -Warmups 1 -BlockSize 128
```

### Custom Network Benchmark

```powershell
.\scripts\benchmark-cuda.ps1 -Computers 500,1000 -Trials 5 -Warmups 2 -BlockSize 256
```

## Primary Benchmark Configuration

| Computers | Steps | Block Size | Warm-ups | Measured Trials |
|---:|---:|---:|---:|---:|
| 100 | 99 | 128 | 2 | 5 |
| 500 | 499 | 128 | 2 | 5 |
| 1000 | 999 | 128 | 2 | 5 |
| Total | - | - | 6 | 15 |

All recorded execution times are in milliseconds.

The following measurements were collected on
December 7, 2026.

## Benchmark Results: 100 Computers

### Individual Trials

| Trial | CPU | GPU Spread | GPU Total | Speedup |
|---:|---:|---:|---:|---:|
| 1 | 0.319200 | 6.809504 | 9.334200 | 0.0342x |
| 2 | 0.355500 | 7.443360 | 9.585000 | 0.0371x |
| 3 | 0.326300 | 5.876704 | 7.930600 | 0.0411x |
| 4 | 0.354100 | 5.890848 | 8.076300 | 0.0438x |
| 5 | 0.319200 | 5.518464 | 7.599900 | 0.0420x |

### Statistical Results

| Measurement | Minimum | Maximum | Mean | Median | Std Dev |
|---|---:|---:|---:|---:|---:|
| CPU | 0.319200 | 0.355500 | 0.334860 | 0.326300 | 0.016492 |
| GPU Spread | 5.518464 | 7.443360 | 6.307776 | 5.890848 | 0.710485 |
| GPU Total | 7.599900 | 9.585000 | 8.505200 | 8.076300 | 0.798361 |
| Speedup (x) | 0.034197 | 0.043844 | 0.039655 | 0.041144 | 0.003511 |

- Median-based speedup: 0.0404x
- Performance winner: CPU
- Correctness verification: PASS

## Benchmark Results: 500 Computers

### Individual Trials

| Trial | CPU | GPU Spread | GPU Total | Speedup |
|---:|---:|---:|---:|---:|
| 1 | 6.824300 | 29.257697 | 32.003700 | 0.2132x |
| 2 | 6.503600 | 28.514592 | 31.469800 | 0.2067x |
| 3 | 6.796300 | 28.012352 | 30.541800 | 0.2225x |
| 4 | 6.829300 | 28.304384 | 30.845100 | 0.2214x |
| 5 | 6.897400 | 29.623168 | 32.557100 | 0.2119x |

### Statistical Results

| Measurement | Minimum | Maximum | Mean | Median | Std Dev |
|---|---:|---:|---:|---:|---:|
| CPU | 6.503600 | 6.897400 | 6.770180 | 6.824300 | 0.137373 |
| GPU Spread | 28.012352 | 29.623168 | 28.742439 | 28.514592 | 0.602994 |
| GPU Total | 30.541800 | 32.557100 | 31.483500 | 31.469800 | 0.737261 |
| Speedup (x) | 0.206662 | 0.222525 | 0.215137 | 0.213235 | 0.006002 |

- Median-based speedup: 0.2169x
- Performance winner: CPU
- Correctness verification: PASS

## Benchmark Results: 1000 Computers

### Individual Trials

| Trial | CPU | GPU Spread | GPU Total | Speedup |
|---:|---:|---:|---:|---:|
| 1 | 25.523100 | 57.596736 | 60.974800 | 0.4186x |
| 2 | 25.990300 | 57.217024 | 60.016700 | 0.4331x |
| 3 | 24.739900 | 59.246912 | 62.771700 | 0.3941x |
| 4 | 25.314600 | 56.045376 | 58.857000 | 0.4301x |
| 5 | 25.717900 | 60.011840 | 63.317900 | 0.4062x |

### Statistical Results

| Measurement | Minimum | Maximum | Mean | Median | Std Dev |
|---|---:|---:|---:|---:|---:|
| CPU | 24.739900 | 25.990300 | 25.457160 | 25.523100 | 0.422222 |
| GPU Spread | 56.045376 | 60.011840 | 58.023578 | 57.596736 | 1.427987 |
| GPU Total | 58.857000 | 63.317900 | 61.187620 | 60.974800 | 1.667066 |
| Speedup (x) | 0.394125 | 0.433051 | 0.416407 | 0.418584 | 0.014633 |

- Median-based speedup: 0.4186x
- Performance winner: CPU
- Correctness verification: PASS

## Combined Median Performance

| Computers | CPU Time | GPU Spread | GPU Total | Speedup |
|---:|---:|---:|---:|---:|
| 100 | 0.326300 | 5.890848 | 8.076300 | 0.0404x |
| 500 | 6.824300 | 28.514592 | 31.469800 | 0.2169x |
| 1000 | 25.523100 | 57.596736 | 60.974800 | 0.4186x |

```mermaid
xychart-beta
    title "Median CPU and GPU Execution Time"
    x-axis [100, 500, 1000]
    y-axis "Milliseconds" 0 --> 70
    bar [0.3263, 6.8243, 25.5231]
    bar [8.0763, 31.4698, 60.9748]
```

The first bar series represents CPU median time.

The second bar series represents GPU median
total execution time.

## Speedup Comparison

| Computers | Previous Single Run | Repeated Benchmark |
|---:|---:|---:|
| 100 | 0.0397x | 0.0404x |
| 500 | 0.1857x | 0.2169x |
| 1000 | 0.3495x | 0.4186x |

```mermaid
xychart-beta
    title "GPU Speedup Across Network Sizes"
    x-axis [100, 500, 1000]
    y-axis "Speedup" 0 --> 1
    line [0.0397, 0.1857, 0.3495]
    line [0.0404, 0.2169, 0.4186]
    line [1, 1, 1]
```

The first line represents the previous single-run
measurements.

The second line represents median-based speedup
from repeated benchmarking.

The third line represents equal CPU and GPU
performance.

Differences between the previous and current
measurements do not demonstrate a code optimization.

They represent separate benchmark observations
subject to normal execution variability.

## Measurement Variation

| Computers | CPU Std Dev | GPU Total Std Dev |
|---:|---:|---:|
| 100 | 0.016492 | 0.798361 |
| 500 | 0.137373 | 0.737261 |
| 1000 | 0.422222 | 1.667066 |

Standard deviation provides information about
the variation between measured trials.

Absolute standard deviation should be interpreted
alongside the magnitude of execution time.

## Quick Benchmark Verification

Configuration:

- Computers: 100
- Steps: 99
- Threads per block: 128
- Warm-ups: 1
- Measured trials: 3

| Trial | CPU | GPU Spread | GPU Total | Speedup |
|---:|---:|---:|---:|---:|
| 1 | 0.321400 | 5.336320 | 7.368200 | 0.0436x |
| 2 | 0.346700 | 5.720896 | 7.980800 | 0.0434x |
| 3 | 0.365300 | 5.711296 | 7.909700 | 0.0462x |

| Measurement | Median |
|---|---:|
| CPU | 0.346700 ms |
| GPU Spread | 5.711296 ms |
| GPU Total | 7.909700 ms |
| Median-Based Speedup | 0.0438x |

Correctness verification: PASS

Exit code: 0

## Manual Benchmark Execution Summary

| Metric | Default Benchmark | Quick Benchmark | Combined |
|---|---:|---:|---:|
| Configurations | 3 | 1 | 4 |
| Warm-up executions | 6 | 1 | 7 |
| Measured trials | 15 | 3 | 18 |
| Total executions | 21 | 4 | 25 |
| Failed executions | 0 | 0 | 0 |
| Scenario comparisons | 84 | 16 | 100 |

All 100 CPU and GPU scenario comparisons passed
across the 25 successful simulation executions.

## Automated Benchmark Validation

Execute the independent validation suite using:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\check-cuda-benchmark.ps1
```

The automated validation script independently
recalculates descriptive statistics using the
printed trial measurements.

It verifies:

- Measured trial counts.
- Preliminary execution counts.
- Warm-up exclusion from statistics.
- Minimum and maximum measurements.
- Arithmetic mean.
- Even and odd median calculations.
- Population standard deviation.
- Individual trial speedup.
- Median-based speedup.
- Performance winner classification.
- Multiple network configurations.
- Benchmark summary consistency.
- Invalid parameter rejection.

## Verified Automated Test Results

| Check | Result |
|---|---|
| Single trial without warm-up | PASS |
| Even trial count and median calculation | PASS |
| Odd trial count and median calculation | PASS |
| Multiple networks and warm-up exclusion | PASS |
| Network size below minimum rejected | PASS |
| Network size above maximum rejected | PASS |
| Zero trials rejected | PASS |
| Excessive trials rejected | PASS |
| Negative warm-up count rejected | PASS |
| Excessive warm-up count rejected | PASS |
| Unsupported block size rejected | PASS |

| Summary | Result |
|---|---:|
| Execution configuration checks | 4 |
| Parameter validation checks | 7 |
| Total checks | 11 |
| Passed | 11 |
| Failed | 0 |
| Exit code | 0 |

## Overall CUDA Testing Coverage

| Test Category | Verified Checks |
|---|---:|
| CPU Reference Checks | 4 |
| CUDA Step Checks | 11 |
| CUDA Network Size Checks | 10 |
| CUDA Block Size Checks | 16 |
| CUDA Utility Checks | 39 |
| Fatal Error Handling | 1 |
| CUDA Timing Checks | 7 |
| CUDA Benchmark Checks | 11 |
| Total | 99 |

The primary CUDA build contains 88 integrated checks.

The repeated benchmark validation contains 11
independent checks.

The combined verified coverage is 99 checks
across both suites.

## Regression Coverage Growth

| Development Stage | Verified Checks |
|---|---:|
| Initial CUDA Regression | 25 |
| Block Size Integration | 41 |
| Utility Integration | 81 |
| Timing Validation Integration | 88 |
| Independent Benchmark Validation | 99 |

## Screenshot Evidence

The following screenshots document additional benchmark
executions and automated validation.

The screenshot measurements are separate observations
from the numerical results recorded earlier.

### Small Network Benchmark

![Repeated CUDA benchmark with 100 computers](screenshots/cuda-benchmark-network-100.png)

**Figure 1:** Repeated CPU and GPU performance
benchmark for 100 computers, 99 simulation steps,
two warm-up runs and five measured trials.

### Medium Network Benchmark

![Repeated CUDA benchmark with 500 computers](screenshots/cuda-benchmark-network-500.png)

**Figure 2:** Statistical performance comparison
for 500 computers and 499 simulation steps.

### Large Network Benchmark

![Repeated CUDA benchmark with 1000 computers](screenshots/cuda-benchmark-network-1000.png)

**Figure 3:** Repeated performance measurements
for 1000 computers and 999 simulation steps,
including median-based CPU/GPU speedup.

### Complete Benchmark Summary

![Complete CUDA repeated benchmark summary](screenshots/cuda-benchmark-complete-summary.png)

**Figure 4:** Complete benchmark execution summary
covering three network configurations, six preliminary
executions and fifteen measured trials.

### Automated Benchmark Validation

![Automated CUDA benchmark validation results](screenshots/cuda-benchmark-automated-validation.png)

**Figure 5:** Independent automated validation
of benchmark statistics, warm-up exclusion,
configuration boundaries and execution summaries.

## Performance Analysis

The sequential CPU implementation remains faster
than the GPU implementation across the three
recorded primary benchmark configurations.

Median-based GPU speedup increases as the tested
network size and simulation step count increase.

The largest tested configuration achieves a
median-based speedup of 0.4186x.

Potential performance limitations include repeated
kernel launches, synchronization overhead,
memory allocation and transfer operations.

These potential bottlenecks require additional
profiling before their individual effects can
be quantified.

## Benefits

- Configurable repeated benchmark execution.
- Preliminary runs excluded from statistics.
- Statistical description of execution times.
- Median-based CPU and GPU comparison.
- Independent validation of benchmark statistics.
- Automatic parameter boundary checking.
- Preservation of simulation correctness.
- Reproducible baseline for future optimization.

## Limitations

Each benchmark trial creates a separate executable
process and CUDA context.

Preliminary runs do not provide true in-process
CUDA context warm-up.

The recorded primary benchmarks contain only
five measured trials per configuration.

Network size and simulation steps increase
together across the tested configurations.

Hardware temperature, clock frequency and background
system activity are not controlled or recorded.

Individual GPU bottlenecks have not been profiled.

GPU speedup remains below 1.0x in the recorded
configurations.

The validation script checks mathematical
consistency rather than physical timer accuracy.

CSV result export has not yet been implemented.

## Future Improvements

- CSV benchmark result export.
- Automated CSV validation.
- In-process repeated execution.
- Larger benchmark workloads.
- CUDA synchronization optimization.
- GPU memory reuse.
- Block-size performance comparison.
- Graphical performance visualization.
- Benchmark dashboard integration.

## Conclusion

Repeated CUDA performance benchmarking has been
successfully implemented and verified.

The primary and quick benchmarks completed
25 executions with zero failures.

All 100 scenario correctness comparisons passed.

All 11 independent benchmark validation checks
passed successfully.

Combined CUDA automated testing coverage has
reached 99 verified checks.

The collected statistical measurements establish
a baseline for subsequent CUDA performance
optimization.

## Related Documentation

- [CPU and GPU Performance Timing](cuda-performance-timing.md)
- [CUDA Block Configuration](cuda-block-configuration.md)
- [CUDA Architecture](cuda-architecture.md)
- [CUDA Device Information](cuda-device-information.md)
- [Shared CUDA Utilities](cuda-utilities.md)
- [Portable CUDA Build](cuda-portable-build.md)
