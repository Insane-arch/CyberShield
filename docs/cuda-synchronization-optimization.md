
# CUDA Synchronization Optimization

## Project Information

**Project:** CyberShield - Network Attack Containment Simulator

**Project Members:**

- Muhammad Hamza Naseer - 247121
- Sultan Majeed - 247187

**Implemented By:** Muhammad Hamza Naseer - 247121

**Date:** December 7, 2026

## Objective

Optimize CUDA propagation performance by eliminating
redundant host-side device synchronization while
preserving simulation correctness.

The implementation retains ordered propagation,
double-buffered state management, error handling,
performance measurements and compatibility with
existing benchmark and CSV export functionality.

## Implementation Files

| File | Responsibility |
|---|---|
| cuda/CudaContainment.cu | Optimized CUDA simulation |
| scripts/build-cuda.cmd | Build and integrated verification |
| scripts/check-cuda-propagation.ps1 | Dedicated propagation validation |
| scripts/benchmark-cuda.ps1 | Repeated performance benchmarking |
| scripts/compare-cuda-performance.ps1 | Baseline and optimized comparison |
| scripts/check-cuda-benchmark.ps1 | Benchmark regression validation |
| scripts/check-cuda-csv.ps1 | CSV regression validation |

## Original Implementation

The original CUDA implementation synchronized
the GPU after every propagation kernel launch.

```cpp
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

    int* temporary = deviceCurrent;

    deviceCurrent = deviceNext;
    deviceNext = temporary;
}
```

Although this implementation produced correct
simulation results, the host repeatedly waited
for GPU execution to complete.

These synchronization barriers introduced
additional execution overhead.

## Original Execution Architecture

```mermaid
flowchart TD
    A[Initialize GPU Memory] --> B[Launch Propagation Kernel]
    B --> C[Check Kernel Launch]
    C --> D[Synchronize CUDA Device]
    D --> E[Swap State Buffers]
    E --> F{More Steps?}
    F -->|Yes| B
    F -->|No| G[Final Event Synchronization]
    G --> H[Copy Final States]
    H --> I[Verify CPU and GPU Results]
```

## Optimized Implementation

The optimized implementation submits propagation
kernels to the same default CUDA stream.

Operations submitted to the same stream execute
in order, preserving dependencies between
successive propagation steps.

```cpp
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

    int* temporary = deviceCurrent;

    deviceCurrent = deviceNext;
    deviceNext = temporary;
}
```

The redundant cudaDeviceSynchronize call has
been removed from the propagation loop.

Kernel launch error checking remains enabled.

## Final Synchronization

After all propagation kernels have been submitted,
a CUDA event is recorded in the default stream.

```cpp
checkCuda(
    cudaEventRecord(propagationFinish),
    "Record propagation finish"
);

checkCuda(
    cudaEventSynchronize(propagationFinish),
    "Synchronize propagation timing"
);
```

The host waits for the recorded event before
retrieving final simulation states.

This ensures completion of preceding propagation
operations in the same stream.

CUDA runtime errors reported during asynchronous
execution are checked through the existing
error-handling mechanism.

## Optimized Execution Architecture

```mermaid
flowchart TD
    A[Initialize GPU Memory] --> B[Record Start Event]
    B --> C[Submit Propagation Kernel]
    C --> D[Check Kernel Launch]
    D --> E[Swap Host-Side Device Pointers]
    E --> F{More Steps?}
    F -->|Yes| C
    F -->|No| G[Record Finish Event]
    G --> H[Synchronize Finish Event]
    H --> I[Copy Final GPU States]
    I --> J[Verify CPU and GPU Results]
```

## Kernel Execution Ordering

```mermaid
sequenceDiagram
    participant CPU
    participant GPU
    CPU->>GPU: Submit kernel 1
    CPU->>CPU: Swap buffer pointers
    CPU->>GPU: Submit kernel 2
    CPU->>CPU: Swap buffer pointers
    CPU->>GPU: Submit kernel 3
    CPU->>GPU: Record finish event
    GPU->>GPU: Execute kernels in stream order
    CPU->>GPU: Synchronize finish event
    GPU-->>CPU: Execution completed
    GPU-->>CPU: Return final simulation states
```

Kernel submissions are asynchronous with respect
to the host, but dependent kernels remain
ordered within the same CUDA stream.

This optimization does not execute dependent
propagation steps concurrently.

## Double-Buffered State Management

Two GPU state buffers are used:

- Current state buffer.
- Next state buffer.

Each propagation kernel reads from the current
buffer and writes updated states to the next buffer.

The host swaps device pointer values after each
kernel submission.

Previously submitted kernels retain their original
pointer arguments.

| Step | Read Buffer | Write Buffer |
|---:|---|---|
| 1 | A | B |
| 2 | B | A |
| 3 | A | B |
| 4 | B | A |
| 5 | A | B |

After an even number of propagation steps,
buffer A contains the final state.

After an odd number of propagation steps,
buffer B contains the final state.

Zero-step execution retains the initial state.

Dedicated regression tests verify these cases.

## Synchronization Reduction

Each complete CUDA comparison executes four
network containment scenarios.

| Computers | Steps | Kernel Launches | Previous Per-Step Synchronizations | Optimized Per-Step Synchronizations |
|---:|---:|---:|---:|---:|
| 100 | 99 | 396 | 396 | 0 |
| 500 | 499 | 1996 | 1996 | 0 |
| 1000 | 999 | 3996 | 3996 | 0 |
| 10000 | 9999 | 39996 | 39996 | 0 |

Four final event synchronization calls remain
for positive-step executions.

Memory transfers and other CUDA runtime operations
may also introduce necessary synchronization.

## Hardware and Software Environment

| Component | Specification |
|---|---|
| GPU | NVIDIA GeForce RTX 3060 Laptop GPU |
| GPU Memory | 6 GiB |
| Compute Capability | 8.6 |
| CUDA Toolkit | 12.8 |
| NVCC Version | 12.8.93 |
| Compilation Architecture | sm_86 |
| MSVC Toolset | 14.44.35207 |
| Operating System | Windows |
| Benchmark Environment | PowerShell |

## Experimental Methodology

A baseline executable was preserved before
implementing the synchronization optimization.

The optimized executable was preserved separately
after implementation and regression verification.

Both benchmark sessions used identical parameters.

| Parameter | Baseline | Optimized |
|---|---|---|
| Network sizes | 100, 500, 1000 | 100, 500, 1000 |
| Simulation steps | Computers - 1 | Computers - 1 |
| Threads per block | 128 | 128 |
| Warm-ups per configuration | 2 | 2 |
| Measured trials per configuration | 5 | 5 |
| Total warm-up executions | 6 | 6 |
| Total measured executions | 15 | 15 |
| Total executions | 21 | 21 |

Each execution evaluates four defence scenarios.

Warm-up measurements are excluded from the
statistical summaries.

Median execution times are used for the primary
performance comparison.

## Preserved Baseline Artifacts

Local directory:

```text
out/cuda-baseline-20261207-090414/
```

| File | Size |
|---|---:|
| CudaContainment-baseline.exe | 372736 bytes |
| baseline-trials.csv | 1486 bytes |
| baseline-summary.csv | 1833 bytes |
| revision.txt | 42 bytes |

Baseline executable SHA-256:

```text
56001770D0DD631E95F63733682B4E02BCBF3F6E4EE44B87F00C90388FDCEBC5
```

The preserved revision file records the Git
revision associated with the baseline snapshot.

## Preserved Optimized Artifacts

Local directory:

```text
out/cuda-optimized-20261207-091528/
```

| File | Size |
|---|---:|
| CudaContainment-optimized.exe | 372224 bytes |
| optimized-trials.csv | 1483 bytes |
| optimized-summary.csv | 1894 bytes |
| performance-comparison.csv | 1175 bytes |
| revision.txt | 42 bytes |

Generated executables and CSV files are retained
locally inside the output directory.

## Baseline Benchmark Results

### Individual Measured Trials

All execution times are in milliseconds.

| Computers | Trial | CPU | GPU Spread | GPU Total |
|---:|---:|---:|---:|---:|
| 100 | 1 | 0.369200 | 5.754784 | 7.864000 |
| 100 | 2 | 0.357000 | 5.953568 | 8.011500 |
| 100 | 3 | 0.381400 | 5.892128 | 8.092700 |
| 100 | 4 | 0.362900 | 5.884992 | 7.857100 |
| 100 | 5 | 0.350100 | 5.590368 | 8.019500 |
| 500 | 1 | 6.725400 | 27.482848 | 30.474200 |
| 500 | 2 | 6.758800 | 28.787648 | 31.954400 |
| 500 | 3 | 6.703300 | 27.347904 | 30.181500 |
| 500 | 4 | 6.873300 | 27.075616 | 29.694200 |
| 500 | 5 | 6.941700 | 27.777120 | 30.513900 |
| 1000 | 1 | 25.505300 | 53.511104 | 56.813300 |
| 1000 | 2 | 25.558200 | 53.702561 | 56.659600 |
| 1000 | 3 | 25.447500 | 56.786944 | 59.725500 |
| 1000 | 4 | 37.065800 | 111.727905 | 116.172100 |
| 1000 | 5 | 72.592900 | 104.832066 | 110.118400 |

### Baseline Median Results

| Computers | CPU Ms | GPU Spread Ms | GPU Total Ms | Median-Based Speedup |
|---:|---:|---:|---:|---:|
| 100 | 0.362900 | 5.884992 | 8.011500 | 0.045297x |
| 500 | 6.758800 | 27.482848 | 30.474200 | 0.221788x |
| 1000 | 25.558200 | 56.786944 | 59.725500 | 0.427928x |

All baseline configurations passed correctness
verification.

## Optimized Benchmark Results

### Individual Measured Trials

| Computers | Trial | CPU | GPU Spread | GPU Total |
|---:|---:|---:|---:|---:|
| 100 | 1 | 0.495800 | 5.276672 | 8.763100 |
| 100 | 2 | 0.393600 | 3.675040 | 5.787900 |
| 100 | 3 | 0.398000 | 3.548160 | 5.831200 |
| 100 | 4 | 0.388100 | 3.937376 | 5.942600 |
| 100 | 5 | 0.394700 | 5.164896 | 7.298900 |
| 500 | 1 | 7.810900 | 19.874816 | 22.484300 |
| 500 | 2 | 8.044700 | 19.067872 | 21.614400 |
| 500 | 3 | 8.397800 | 23.041024 | 25.877400 |
| 500 | 4 | 8.128100 | 20.285632 | 23.440100 |
| 500 | 5 | 7.918900 | 23.326592 | 25.761400 |
| 1000 | 1 | 32.017900 | 44.638048 | 48.207700 |
| 1000 | 2 | 31.172300 | 43.009536 | 46.791300 |
| 1000 | 3 | 31.303700 | 43.395872 | 47.073200 |
| 1000 | 4 | 31.264800 | 37.883904 | 41.500800 |
| 1000 | 5 | 31.074100 | 39.069535 | 42.417800 |

### Optimized Median Results

| Computers | CPU Ms | GPU Spread Ms | GPU Total Ms | Median-Based Speedup |
|---:|---:|---:|---:|---:|
| 100 | 0.394700 | 3.937376 | 5.942600 | 0.066419x |
| 500 | 8.044700 | 20.285632 | 23.440100 | 0.343202x |
| 1000 | 31.264800 | 43.009536 | 46.791300 | 0.668175x |

All optimized configurations passed correctness
verification.

## Performance Comparison Formulas

### Percentage Time Reduction

```text
Reduction (%) =
    ((Baseline Time - Optimized Time) / Baseline Time) * 100
```

Positive values represent lower observed execution
time.

Negative values represent higher observed execution
time.

### GPU Optimization Acceleration

```text
Acceleration =
    Baseline GPU Time / Optimized GPU Time
```

Values above 1.0 indicate that the optimized GPU
implementation completed faster than the baseline
GPU implementation.

### CPU/GPU Speedup

```text
Speedup = CPU Time / GPU Total Time
```

Values above 1.0 indicate faster GPU execution
than sequential CPU execution.

GPU optimization acceleration and CPU/GPU speedup
are distinct performance metrics.

## GPU Propagation Performance Comparison

| Computers | Baseline Ms | Optimized Ms | Reduction |
|---:|---:|---:|---:|
| 100 | 5.884992 | 3.937376 | 33.094624% |
| 500 | 27.482848 | 20.285632 | 26.188028% |
| 1000 | 56.786944 | 43.009536 | 24.261577% |

```mermaid
xychart-beta
    title "GPU Propagation Time Comparison"
    x-axis [100, 500, 1000]
    y-axis "Milliseconds" 0 --> 60
    bar [5.884992, 27.482848, 56.786944]
    bar [3.937376, 20.285632, 43.009536]
```

First series: baseline propagation median.

Second series: optimized propagation median.

## GPU Total Performance Comparison

| Computers | Baseline Ms | Optimized Ms | Reduction | Acceleration |
|---:|---:|---:|---:|---:|
| 100 | 8.011500 | 5.942600 | 25.824128% | 1.348147x |
| 500 | 30.474200 | 23.440100 | 23.082148% | 1.300088x |
| 1000 | 59.725500 | 46.791300 | 21.656077% | 1.276423x |

```mermaid
xychart-beta
    title "GPU Total Execution Time Comparison"
    x-axis [100, 500, 1000]
    y-axis "Milliseconds" 0 --> 65
    bar [8.0115, 30.4742, 59.7255]
    bar [5.9426, 23.4401, 46.7913]
```

First series: baseline GPU total median.

Second series: optimized GPU total median.

## Execution Time Saved

| Computers | GPU Time Saved |
|---:|---:|
| 100 | 2.068900 ms |
| 500 | 7.034100 ms |
| 1000 | 12.934200 ms |

The largest absolute observed GPU execution
time saving occurred with 1000 computers.

## Percentage Improvement Visualization

```mermaid
xychart-beta
    title "Observed GPU Execution Time Reduction"
    x-axis [100, 500, 1000]
    y-axis "Reduction Percent" 0 --> 40
    bar [33.094624, 26.188028, 24.261577]
    bar [25.824128, 23.082148, 21.656077]
```

First series: GPU propagation reduction.

Second series: GPU total time reduction.

## CPU/GPU Speedup Comparison

| Computers | Baseline Speedup | Optimized Speedup | Optimized Winner |
|---:|---:|---:|---|
| 100 | 0.045297x | 0.066419x | CPU |
| 500 | 0.221788x | 0.343202x | CPU |
| 1000 | 0.427928x | 0.668175x | CPU |

```mermaid
xychart-beta
    title "CPU and GPU Speedup Comparison"
    x-axis [100, 500, 1000]
    y-axis "Speedup" 0 --> 1
    line [0.045297, 0.221788, 0.427928]
    line [0.066419, 0.343202, 0.668175]
    line [1, 1, 1]
```

First line: baseline speedup.

Second line: optimized speedup.

Third line: equal CPU and GPU performance.

Despite the observed GPU performance improvement,
the sequential CPU implementation remains faster
for all three tested configurations.

CPU median times also increased between sessions.
Consequently, changes in CPU/GPU speedup cannot
be attributed exclusively to GPU optimization.

## GPU Timing Variability

| Computers | Baseline Std Dev Ms | Optimized Std Dev Ms |
|---:|---:|---:|
| 100 | 0.092957 | 1.163821 |
| 500 | 0.754539 | 1.720105 |
| 1000 | 27.235783 | 2.702298 |

```mermaid
xychart-beta
    title "GPU Total Timing Variability"
    x-axis [100, 500, 1000]
    y-axis "Standard Deviation Ms" 0 --> 30
    bar [0.092957, 0.754539, 27.235783]
    bar [1.163821, 1.720105, 2.702298]
```

Timing variability decreased substantially for
the 1000-computer configuration.

Variability increased for the two smaller
network configurations.

The results do not establish a universal
improvement in timing consistency.

## Automated Performance Comparison Tool

The comparison script imports baseline and
optimized benchmark summary CSV files.

It validates configuration metadata before
calculating comparative statistics.

Validation includes:

- Required CSV fields.
- Unique configuration identifiers.
- Supported network sizes.
- Valid simulation steps.
- Valid GPU block configurations.
- Matching measured trial counts.
- Matching warm-up counts.
- Finite nonnegative numerical measurements.
- Positive GPU timing measurements.
- Consistent median-based speedup.
- Consistent performance winner.
- Successful correctness records.
- Distinct baseline and optimized input paths.
- Valid comparison output destination.
- Existing output file overwrite protection.

## Comparison Execution Command

```powershell
$baselineDir = "out\cuda-baseline-20261207-090414"

$optimizedDir = "out\cuda-optimized-20261207-091528"

powershell -NoProfile -ExecutionPolicy Bypass -File scripts\compare-cuda-performance.ps1 -BaselineCsvPath "$baselineDir\baseline-summary.csv" -OptimizedCsvPath "$optimizedDir\optimized-summary.csv"
```

Without the ComparisonCsvPath parameter, the
script displays results without generating
an additional CSV file.

## Optional Comparison CSV Export

```powershell
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"

powershell -NoProfile -ExecutionPolicy Bypass -File scripts\compare-cuda-performance.ps1 -BaselineCsvPath "$baselineDir\baseline-summary.csv" -OptimizedCsvPath "$optimizedDir\optimized-summary.csv" -ComparisonCsvPath "$optimizedDir\comparison-$stamp.csv"
```

Existing output files are not overwritten.

## Comparison CSV Schema

The comparison CSV contains 24 columns.

| Column | Description |
|---|---|
| Configuration | Configuration identifier |
| Computers | Network size |
| Steps | Simulation steps |
| BlockSize | GPU threads per block |
| Warmups | Preliminary executions |
| Trials | Measured executions |
| BaselineCpuMedianMs | Original CPU median |
| OptimizedCpuMedianMs | Updated CPU median |
| BaselineGpuSpreadMedianMs | Original GPU propagation median |
| OptimizedGpuSpreadMedianMs | Updated GPU propagation median |
| GpuSpreadReductionPercent | Propagation time reduction |
| BaselineGpuTotalMedianMs | Original GPU total median |
| OptimizedGpuTotalMedianMs | Updated GPU total median |
| GpuTotalTimeSavedMs | Absolute GPU time saving |
| GpuTotalReductionPercent | GPU total time reduction |
| GpuAccelerationFactor | Baseline GPU time divided by optimized GPU time |
| BaselineGpuTotalStdDevMs | Original GPU timing deviation |
| OptimizedGpuTotalStdDevMs | Updated GPU timing deviation |
| BaselineMedianBasedSpeedup | Original CPU/GPU speedup |
| OptimizedMedianBasedSpeedup | Updated CPU/GPU speedup |
| BaselineWinner | Original performance winner |
| OptimizedWinner | Updated performance winner |
| PerformanceStatus | IMPROVED, REGRESSED or UNCHANGED |
| Correctness | Verification status |

The performance status is based on the observed
GPU total median time.

It does not represent statistical significance.

## Verified Comparison Results

| Verification | Result |
|---|---|
| Configurations compared | 3 |
| Improved configurations | 3 |
| Regressed configurations | 0 |
| Unchanged configurations | 0 |
| Configuration matching | PASS |
| Correctness records | PASS |
| Comparison CSV rows | 3 |
| Comparison CSV columns | 24 |
| Comparison CSV size | 1175 bytes |
| CSV verification | PASS |
| Exit code | 0 |

## Manual Optimized Execution Verification

Three individual optimized executions were
performed before repeated benchmarking.

| Computers | Steps | CPU Ms | GPU Spread Ms | GPU Total Ms | Speedup |
|---:|---:|---:|---:|---:|---:|
| 100 | 99 | 0.399200 | 3.778688 | 6.297900 | 0.0634x |
| 500 | 499 | 8.221000 | 23.295968 | 26.886200 | 0.3058x |
| 1000 | 999 | 31.390900 | 39.281536 | 43.136900 | 0.7277x |

All 12 manual CPU/GPU scenario comparisons
passed.

These single-run observations are separate from
the repeated benchmark results.

## Dedicated Optimized Propagation Validation

The dedicated propagation suite verifies
optimized execution across different workloads,
step counts and GPU block configurations.

Execution command:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\check-cuda-propagation.ps1
```

### Buffer Swap and Step Ordering Tests

| Test | Result |
|---|---|
| Zero propagation steps | PASS |
| One propagation step | PASS |
| Two propagation steps | PASS |
| Three propagation steps | PASS |
| 98 propagation steps | PASS |
| 99 propagation steps | PASS |
| Execution beyond complete network propagation | PASS |

### GPU Block Boundary Tests

| Test | Result |
|---|---|
| Network immediately below block boundary | PASS |
| Network exactly at block boundary | PASS |
| Network immediately above block boundary | PASS |
| Multiple GPU blocks with minimum block size | PASS |
| Multiple GPU blocks with maximum block size | PASS |

### Defence Boundary Tests

| Test | Result |
|---|---|
| Propagation immediately before defence boundary | PASS |
| Propagation reaching defence boundary | PASS |
| Propagation attempting to cross defence boundary | PASS |
| Minimum supported network size | PASS |

### Large Workload and Stress Tests

| Test | Computers | Steps | Block Size | Result |
|---|---:|---:|---:|---|
| Medium network | 500 | 499 | 128 | PASS |
| Large network | 1000 | 999 | 128 | PASS |
| Extended network | 5000 | 4999 | 256 | PASS |
| Maximum size with limited propagation | 10000 | 10 | 256 | PASS |
| Maximum simulation steps | 100 | 10000 | 128 | PASS |
| Maximum size and steps | 10000 | 10000 | 256 | PASS |

### Repeated Execution Tests

| Test | Result |
|---|---|
| Five repeated optimized simulations | PASS |
| Consistency across all six supported block sizes | PASS |

### Dedicated Test Summary

| Metric | Result |
|---|---:|
| Automated checks | 24 |
| Passed | 24 |
| Failed | 0 |
| Verified simulation executions | 33 |
| Verified scenario comparisons | 132 |
| Maximum verified network size | 10000 |
| Maximum verified step count | 10000 |
| Exit code | 0 |

## Existing Regression Compatibility

The optimized implementation was verified against
all previously implemented regression suites.

| Suite | Passed | Failed |
|---|---:|---:|
| Integrated build regression | 88 | 0 |
| Benchmark regression | 11 | 0 |
| CSV regression | 11 | 0 |
| Optimized propagation regression | 24 | 0 |
| Total | 134 | 0 |

The main build command currently integrates
88 checks.

The remaining 46 checks are executed through
three independent PowerShell test suites.

The automated performance comparison tool
has also passed an actual-data execution test.

It does not yet have its own dedicated
automated regression suite.

## Complete Verification Commands

```powershell
cmd.exe /c scripts\build-cuda.cmd

powershell -NoProfile -ExecutionPolicy Bypass -File scripts\check-cuda-benchmark.ps1

powershell -NoProfile -ExecutionPolicy Bypass -File scripts\check-cuda-csv.ps1

powershell -NoProfile -ExecutionPolicy Bypass -File scripts\check-cuda-propagation.ps1
```

Each command should complete successfully with
exit code zero.

## Regression Coverage Growth

| Development Stage | Verified Checks |
|---|---:|
| Initial CUDA regression | 25 |
| Block-size integration | 41 |
| CUDA utilities | 81 |
| Timing validation | 88 |
| Benchmark validation | 99 |
| CSV validation | 110 |
| Optimized propagation | 134 |

```mermaid
xychart-beta
    title "CUDA Automated Regression Coverage"
    x-axis [Initial, Blocks, Utilities, Timing, Benchmark, CSV, Propagation]
    y-axis "Verified Checks" 0 --> 140
    bar [25, 41, 81, 88, 99, 110, 134]
```

## Screenshot Evidence

The following screenshots document the preserved
benchmark results, comparative performance,
structured CSV data and regression verification.

### Original CUDA Performance Baseline

![Original CUDA baseline](screenshots/cuda-optimization-baseline.png)

**Figure 1:** Preserved pre-optimization benchmark
results for 100, 500 and 1000 computers, including
baseline artifacts and executable SHA-256.

### Optimized CUDA Benchmark

![Optimized CUDA benchmark](screenshots/cuda-optimization-benchmark.png)

**Figure 2:** Recorded optimized median execution
times and preserved experimental artifacts.

The benchmark configuration matches the original
baseline experiment.

### Baseline Versus Optimized Performance

![CUDA optimization performance comparison](screenshots/cuda-optimization-performance-comparison.png)

**Figure 3:** Automated comparison of baseline and
optimized GPU propagation times, total execution
times and CPU/GPU speedup.

All three recorded configurations demonstrated
lower observed median GPU execution times.

### Structured Performance Comparison CSV

![CUDA optimization comparison CSV](screenshots/cuda-optimization-comparison-csv.png)

**Figure 4:** Imported performance comparison CSV
containing three configuration records and
24 columns.

Displayed measurements include time saved,
percentage reduction, acceleration factor,
performance status and correctness.

### Dedicated Propagation Validation

![Optimized CUDA propagation checks](screenshots/cuda-optimization-propagation-checks.png)

**Figure 5:** Automated verification of buffer
swapping, ordered propagation, GPU block
boundaries, defence boundaries, maximum workloads
and repeated execution consistency.

### Integrated CUDA Regression Verification

![CUDA optimization regression checks](screenshots/cuda-optimization-regression-checks.png)

**Figure 6:** Integrated CUDA build and regression
verification following synchronization optimization.

The integrated build suite contains 88 checks.

## GUI Integration Applications

The structured performance comparison CSV will
support future Java GUI functionality.

Potential dashboard components include:

- Baseline versus optimized execution charts.
- GPU propagation time comparison.
- Execution time reduction indicators.
- GPU acceleration factor cards.
- CPU/GPU speedup visualization.
- Timing variability charts.
- Correctness verification indicators.
- Benchmark result import and export.
- Historical optimization comparison.

The comparison tool can be invoked from Java
using an asynchronous process execution controller.

## Benefits

- Reduced host-side synchronization overhead.
- Preserved dependent kernel execution ordering.
- Preserved double-buffered simulation semantics.
- Lower observed median GPU execution times.
- Compatibility with existing benchmark commands.
- Compatibility with trial and summary CSV exports.
- Extended maximum-workload validation.
- Reusable structured performance comparison.
- Foundation for graphical performance analysis.

## Limitations

The baseline and optimized benchmark sessions
were executed separately rather than interleaved.

Hardware temperature, GPU clock frequency,
CPU frequency and background system activity
were not strictly controlled.

Each configuration contains five measured trials.

The observed reductions do not establish
statistical significance or isolate the exact
causal contribution of the optimization.

The baseline 1000-computer benchmark displayed
substantial timing variability.

CPU median execution times increased between
the two benchmark sessions.

The sequential CPU implementation remains
faster for all three benchmark configurations.

The current timing measurements do not include
all application startup and CUDA initialization
costs.

The optimization removes explicit per-step
device synchronization but does not eliminate
all synchronization overhead.

GPU scheduling and memory race detection have
not been independently verified using profiling
or CUDA sanitization tools.

The performance comparison script validates
configuration metadata and numerical consistency,
but does not verify hardware equivalence.

Dedicated automated tests for the performance
comparison script remain pending.

Generated benchmark artifacts remain in the
local output directory.

Java GUI integration remains pending.

## Future Improvements

- Dedicated performance comparison regression tests.
- Interleaved baseline and optimized experiments.
- Additional measured benchmark trials.
- GPU block-size performance benchmarking.
- GPU allocation and memory reuse optimization.
- Controlled large-network performance experiments.
- Hardware utilization measurements.
- CUDA profiling and sanitization.
- Java execution controller integration.
- Unified benchmark and performance dashboard.

## Conclusion

The CUDA propagation implementation was optimized
by eliminating redundant per-step device
synchronization.

All three measured configurations demonstrated
lower median GPU propagation and total execution
times in the optimized benchmark session.

Maximum observed GPU propagation reduction
was 33.094624 percent.

Maximum observed GPU total execution time reduction
was 25.824128 percent.

Maximum observed GPU optimization acceleration
was 1.348147x.

The optimized implementation preserved complete
CPU/GPU state correctness.

All 134 automated regression checks passed,
including dedicated stress tests involving
10000 computers and 10000 propagation steps.

The new performance comparison tool successfully
generated a structured 24-column CSV containing
three verified configuration comparisons.

The results provide a foundation for further
GPU optimization and integration into the
CyberShield graphical interface.

## Related Documentation

- [CUDA Benchmark Export](cuda-benchmark-export.md)
- [Repeated CUDA Benchmark](cuda-repeated-benchmark.md)
- [CPU and GPU Performance Timing](cuda-performance-timing.md)
- [CUDA Block Configuration](cuda-block-configuration.md)
- [Shared CUDA Utilities](cuda-utilities.md)
- [Portable CUDA Build](cuda-portable-build.md)
