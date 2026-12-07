
# CUDA Benchmark CSV Export

## Project Members

- Muhammad Hamza Naseer - 247121
- Sultan Majeed - 247187

## Implemented By

Muhammad Hamza Naseer - 247121

Date: December 7, 2026

## Objective

Implement structured CSV export for CyberShield
CPU and GPU performance benchmarks.

The export functionality enables external statistical
analysis, spreadsheet visualization, result preservation
and future graphical dashboard integration.

## Implementation Files

| File | Responsibility |
|---|---|
| cuda/CudaContainment.cu | CPU and GPU execution measurements |
| scripts/benchmark-cuda.ps1 | Benchmark execution and CSV export |
| scripts/check-cuda-benchmark.ps1 | Benchmark regression validation |
| scripts/check-cuda-csv.ps1 | Automated CSV validation |

## Export Architecture

```mermaid
flowchart TD
    A[Benchmark Parameters] --> B[Validate CSV Destinations]
    B --> C[Execute Warm-up Runs]
    C --> D[Execute Measured Trials]
    D --> E[Verify Simulation Correctness]
    E --> F[Collect Timing Measurements]
    F --> G[Trial Records]
    F --> H[Statistical Calculations]
    H --> I[Summary Records]
    G --> J[Trial CSV Export]
    I --> K[Summary CSV Export]
    J --> L[CSV Import Verification]
    K --> L
    L --> M[External Analysis and Visualization]
```

## Supported Export Modes

| Mode | Trial CSV | Summary CSV |
|---|---|---|
| Standard Benchmark | Disabled | Disabled |
| Individual Trial Export | Enabled | Disabled |
| Statistical Summary Export | Disabled | Enabled |
| Dual CSV Export | Enabled | Enabled |

Both export parameters are optional.

Existing benchmark functionality remains available
without specifying CSV destinations.

## Configurable Parameters

| Parameter | Default | Supported Values |
|---|---|---|
| Computers | 100, 500, 1000 | 3 to 10000 |
| Trials | 5 | 1 to 100 |
| Warmups | 2 | 0 to 20 |
| BlockSize | 128 | 32, 64, 128, 256, 512, 1024 |
| TrialCsvPath | Empty | Valid new CSV file path |
| SummaryCsvPath | Empty | Valid new CSV file path |

The simulation step count is calculated as:

```text
Simulation Steps = Computers - 1
```

## Individual Trial CSV Schema

The individual trial CSV contains ten columns.

Each record represents one successfully verified
measured benchmark execution.

| Column | Type | Description |
|---|---|---|
| Configuration | Integer | Configuration sequence identifier |
| Computers | Integer | Number of computers |
| Steps | Integer | Simulation propagation steps |
| BlockSize | Integer | GPU threads per block |
| Trial | Integer | Measured trial sequence |
| CpuMs | Decimal | Combined CPU execution time |
| GpuSpreadMs | Decimal | Combined GPU propagation time |
| GpuTotalMs | Decimal | Combined GPU total execution time |
| Speedup | Decimal | CPU time divided by GPU total time |
| Correctness | Text | Simulation verification status |

All timing measurements are expressed in milliseconds.

Warm-up executions are excluded from trial records.

Configuration identifiers distinguish separate
configurations, including repeated network sizes.

## Statistical Summary CSV Schema

The statistical summary CSV contains 29 columns.

Each record represents one complete benchmark
configuration.

### Configuration Metadata

| Column | Description |
|---|---|
| Configuration | Configuration sequence identifier |
| Computers | Number of computers |
| Steps | Simulation propagation steps |
| BlockSize | GPU threads per block |
| Warmups | Number of preliminary executions |
| Trials | Number of measured executions |

### CPU Timing Statistics

| Column | Description |
|---|---|
| CpuMinimumMs | Minimum CPU execution time |
| CpuMaximumMs | Maximum CPU execution time |
| CpuMeanMs | Mean CPU execution time |
| CpuMedianMs | Median CPU execution time |
| CpuStdDevMs | Population standard deviation |

### GPU Propagation Statistics

| Column | Description |
|---|---|
| GpuSpreadMinimumMs | Minimum GPU propagation time |
| GpuSpreadMaximumMs | Maximum GPU propagation time |
| GpuSpreadMeanMs | Mean GPU propagation time |
| GpuSpreadMedianMs | Median GPU propagation time |
| GpuSpreadStdDevMs | Population standard deviation |

### GPU Total Timing Statistics

| Column | Description |
|---|---|
| GpuTotalMinimumMs | Minimum GPU total execution time |
| GpuTotalMaximumMs | Maximum GPU total execution time |
| GpuTotalMeanMs | Mean GPU total execution time |
| GpuTotalMedianMs | Median GPU total execution time |
| GpuTotalStdDevMs | Population standard deviation |

### Speedup Statistics

| Column | Description |
|---|---|
| SpeedupMinimum | Minimum measured trial speedup |
| SpeedupMaximum | Maximum measured trial speedup |
| SpeedupMean | Mean measured trial speedup |
| SpeedupMedian | Median measured trial speedup |
| SpeedupStdDev | Population standard deviation |

### Final Performance Results

| Column | Description |
|---|---|
| MedianBasedSpeedup | Median CPU time divided by median GPU time |
| PerformanceWinner | CPU, GPU or TIE |
| Correctness | Simulation verification status |

### Schema Summary

| Field Category | Columns |
|---|---:|
| Configuration metadata | 6 |
| CPU statistics | 5 |
| GPU propagation statistics | 5 |
| GPU total statistics | 5 |
| Speedup statistics | 5 |
| Final performance results | 3 |
| Total | 29 |

## Numerical Precision

Timing measurements in the trial CSV use six
decimal places, matching the simulator output.

Speedup and statistical summary values use the
G17 floating-point format.

This format preserves double-precision numerical
values for subsequent analysis.

Invariant culture formatting ensures consistent
decimal-point representation.

Long decimal representations may appear because
some decimal values cannot be represented exactly
using binary floating-point arithmetic.

## Export Destination Validation

CSV destinations are validated before benchmark
execution.

The implementation checks:

- The filename has a CSV extension.
- The destination directory exists.
- The destination file does not already exist.
- Trial and summary destinations are different.

Existing output files are protected using
PowerShell Export-Csv with the NoClobber option.

Invalid destinations are rejected before
simulation execution begins.

## Export Verification

CSV records are collected only from successful
measured executions.

Export operations occur after every requested
simulation completes successfully.

The generated CSV files are imported again using
PowerShell Import-Csv.

Imported record counts are compared against
the expected number of measured trials or
completed configurations.

## Execution Commands

### Individual Trial Export

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\benchmark-cuda.ps1 -Trials 2 -Warmups 1 -BlockSize 128 -TrialCsvPath out\cuda-benchmark-trials.csv
```

### Statistical Summary Export

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\benchmark-cuda.ps1 -Computers 100 -Trials 2 -Warmups 0 -SummaryCsvPath out\cuda-benchmark-summary-only.csv
```

### Dual CSV Export

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\benchmark-cuda.ps1 -Trials 3 -Warmups 1 -BlockSize 128 -TrialCsvPath out\cuda-benchmark-trials-v2.csv -SummaryCsvPath out\cuda-benchmark-summary.csv
```

The output directory must exist before execution.

Use new filenames when repeating exports because
existing files are deliberately protected.

### Repeatable Export With Unique Filenames

```powershell
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"

powershell -NoProfile -ExecutionPolicy Bypass -File scripts\benchmark-cuda.ps1 -Trials 3 -Warmups 1 -BlockSize 128 -TrialCsvPath "out\cuda-trials-$stamp.csv" -SummaryCsvPath "out\cuda-summary-$stamp.csv"
```

The timestamp is part of the output filename,
not an additional field inside the CSV schema.

## Hardware and Software Environment

| Component | Specification |
|---|---|
| GPU | NVIDIA GeForce RTX 3060 Laptop GPU |
| GPU Memory | 6 GiB |
| Compute Capability | 8.6 |
| CUDA Toolkit | 12.8 |
| Compilation Architecture | sm_86 |
| MSVC Toolset | 14.44.35207 |
| Operating System | Windows |
| Export Environment | PowerShell |
| CSV Encoding | UTF-8 |

## Verified Individual Trial Export

Results collected on December 7, 2026.

Configuration:

- Network sizes: 100, 500 and 1000.
- Block size: 128.
- Warm-ups per configuration: 1.
- Measured trials per configuration: 2.

| Computers | Trial | CPU Ms | GPU Spread Ms | GPU Total Ms | Speedup |
|---:|---:|---:|---:|---:|---:|
| 100 | 1 | 0.348100 | 5.731392 | 8.025000 | 0.0434x |
| 100 | 2 | 0.357400 | 5.897408 | 8.592700 | 0.0416x |
| 500 | 1 | 6.751800 | 27.295936 | 30.557100 | 0.2210x |
| 500 | 2 | 7.850100 | 29.950785 | 33.253100 | 0.2361x |
| 1000 | 1 | 54.907000 | 112.704256 | 117.904900 | 0.4657x |
| 1000 | 2 | 76.239100 | 116.929918 | 122.215000 | 0.6238x |

All six measured records reported PASS.

Speedup values in this documentation are rounded
for readability.

### Export Summary

| Metric | Verified Result |
|---|---:|
| Configurations completed | 3 |
| Preliminary executions | 3 |
| Measured executions | 6 |
| Total executions | 9 |
| CSV data rows | 6 |
| CSV columns | 10 |
| Warm-up records exported | 0 |
| Failed executions | 0 |
| File size | 666 bytes |
| Exit code | 0 |

## Verified Dual CSV Export

The dual export was tested using three network
configurations with three measured trials each.

### Individual Trial Results

| Computers | Trial | CPU Ms | GPU Spread Ms | GPU Total Ms | Speedup |
|---:|---:|---:|---:|---:|---:|
| 100 | 1 | 0.356400 | 5.919008 | 7.998700 | 0.0446x |
| 100 | 2 | 0.326800 | 6.113120 | 8.350200 | 0.0391x |
| 100 | 3 | 0.338700 | 6.040576 | 8.618800 | 0.0393x |
| 500 | 1 | 10.655100 | 40.063969 | 43.942500 | 0.2425x |
| 500 | 2 | 21.607600 | 59.640896 | 65.260700 | 0.3311x |
| 500 | 3 | 21.457600 | 50.960511 | 56.604800 | 0.3791x |
| 1000 | 1 | 59.476100 | 116.169600 | 122.231800 | 0.4866x |
| 1000 | 2 | 53.638600 | 106.276640 | 111.312500 | 0.4819x |
| 1000 | 3 | 66.782100 | 102.448257 | 108.005600 | 0.6183x |

All nine imported trial records reported PASS.

### Statistical Summary Results

| Computers | Trials | CPU Median Ms | GPU Total Median Ms | Median-Based Speedup | Winner |
|---:|---:|---:|---:|---:|---|
| 100 | 3 | 0.338700 | 8.350200 | 0.0406x | CPU |
| 500 | 3 | 21.457600 | 56.604800 | 0.3791x | CPU |
| 1000 | 3 | 59.476100 | 111.312500 | 0.5343x | CPU |

All three imported configuration summaries
reported PASS.

### Verified Exported Files

| File | Rows | Columns | Size |
|---|---:|---:|---:|
| cuda-benchmark-trials-v2.csv | 9 | 10 | 947 bytes |
| cuda-benchmark-summary.csv | 3 | 29 | 1869 bytes |

## Performance Visualization

```mermaid
xychart-beta
    title "Exported Median Execution Times"
    x-axis [100, 500, 1000]
    y-axis "Milliseconds" 0 --> 120
    bar [0.3387, 21.4576, 59.4761]
    bar [8.3502, 56.6048, 111.3125]
```

The first bar series represents CPU median
execution time.

The second bar series represents GPU median
total execution time.

```mermaid
xychart-beta
    title "Exported Median-Based GPU Speedup"
    x-axis [100, 500, 1000]
    y-axis "Speedup" 0 --> 1
    line [0.0406, 0.3791, 0.5343]
    line [1, 1, 1]
```

The first line represents recorded GPU speedup.

The second line represents equal CPU and GPU
execution performance.

The CPU remains faster in all three recorded
dual-export configurations.

## Independent Summary Export

Configuration:

- Computers: 100.
- Simulation steps: 99.
- Threads per block: 128.
- Preliminary executions: 0.
- Measured executions: 2.

| Measurement | Minimum | Maximum | Mean | Median | Std Dev |
|---|---:|---:|---:|---:|---:|
| CPU | 0.325200 | 0.352100 | 0.338650 | 0.338650 | 0.013450 |
| GPU Spread | 5.977888 | 6.058048 | 6.017968 | 6.017968 | 0.040080 |
| GPU Total | 7.983100 | 8.423400 | 8.203250 | 8.203250 | 0.220150 |
| Speedup | 0.038607 | 0.044106 | 0.041356 | 0.041356 | 0.002749 |

| Verification | Result |
|---|---|
| Trial CSV export | DISABLED |
| Summary CSV export | ENABLED |
| Exported configuration rows | 1 |
| Measured executions | 2 |
| Failed executions | 0 |
| Median-based speedup | 0.0413x |
| Performance winner | CPU |
| CSV verification | PASS |
| Exit code | 0 |

## Importing CSV Results

### Trial Data

```powershell
$trials = @(Import-Csv out\cuda-benchmark-trials-v2.csv)

$trials | Format-Table -AutoSize
```

### Summary Data

```powershell
$summary = @(Import-Csv out\cuda-benchmark-summary.csv)

$summary | Format-Table Computers, Trials, CpuMedianMs, GpuTotalMedianMs, MedianBasedSpeedup, PerformanceWinner, Correctness -AutoSize
```

### Verify CSV Dimensions

```powershell
Write-Host "Trial rows: $($trials.Count)"
Write-Host "Trial columns: $($trials[0].PSObject.Properties.Name.Count)"

Write-Host "Summary rows: $($summary.Count)"
Write-Host "Summary columns: $($summary[0].PSObject.Properties.Name.Count)"
```

## Automated CSV Validation

Execute the independent test suite using:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\check-cuda-csv.ps1
```

The automated validation suite creates an isolated
temporary directory for generated test files.

It independently validates CSV schemas, metadata,
record ordering, numerical values and statistics.

All 20 summary statistical fields are recalculated
from individual trial measurements during dual
export verification.

Existing file protection is verified by comparing
file hashes before and after rejected export attempts.

Temporary test files are removed after execution.

## Verified Automated Test Results

Results collected on December 7, 2026.

| Test | Result |
|---|---|
| Dual CSV export and even-sample statistics | PASS |
| Repeated network sizes and odd-sample statistics | PASS |
| Independent trial export and warm-up exclusion | PASS |
| Independent summary export and single-sample statistics | PASS |
| Existing trial CSV protected against overwrite | PASS |
| Existing summary CSV protected against overwrite | PASS |
| Duplicate CSV destination rejected | PASS |
| Invalid trial file extension rejected | PASS |
| Invalid summary file extension rejected | PASS |
| Missing trial output directory rejected | PASS |
| Missing summary output directory rejected | PASS |

### Test Summary

| Metric | Result |
|---|---:|
| Export functionality checks | 4 |
| Overwrite protection checks | 2 |
| Duplicate destination checks | 1 |
| Extension validation checks | 2 |
| Directory validation checks | 2 |
| Total checks | 11 |
| Passed | 11 |
| Failed | 0 |
| Exit code | 0 |

Temporary test file cleanup completed successfully.

## Backward Compatibility Verification

The existing benchmark validation suite was
executed following both CSV implementation stages.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\check-cuda-benchmark.ps1
```

All 11 existing benchmark checks passed following
the individual trial export implementation.

All 11 existing benchmark checks passed again
following statistical summary export implementation.

CSV functionality does not require existing
benchmark users to change their execution commands.

## Overall CUDA Testing Coverage

| Test Category | Verified Checks |
|---|---:|
| CPU Reference | 4 |
| CUDA Step Count | 11 |
| CUDA Network Size | 10 |
| CUDA Block Size | 16 |
| CUDA Utilities | 39 |
| Fatal Error Handling | 1 |
| CUDA Timing | 7 |
| Benchmark Validation | 11 |
| CSV Validation | 11 |
| Total | 110 |

Testing coverage is distributed across:

- Primary CUDA regression suite: 88 checks.
- Independent benchmark suite: 11 checks.
- Independent CSV suite: 11 checks.

The benchmark and CSV suites are not yet integrated
into the primary CUDA build command.

## Regression Coverage Growth

| Development Stage | Verified Checks |
|---|---:|
| Initial CUDA Regression | 25 |
| Block Size Integration | 41 |
| Utility Integration | 81 |
| Timing Validation Integration | 88 |
| Benchmark Validation | 99 |
| CSV Export Validation | 110 |

## Screenshot Evidence

The following screenshots document CSV export
functionality, imported benchmark records and
automated validation.

Fresh benchmark executions may produce different
timing measurements from the original recorded
results.

### Dual CSV Export

![CyberShield dual CSV export](screenshots/cuda-csv-dual-export.png)

**Figure 1:** Simultaneous individual trial and
statistical summary CSV export, including exported
record counts and benchmark completion status.

### Individual Trial Records

![CyberShield trial CSV records](screenshots/cuda-csv-trial-records.png)

**Figure 2:** Imported trial CSV containing nine
measured benchmark records and ten columns.

Each record contains configuration metadata,
CPU and GPU measurements, speedup and correctness.

### Statistical Summary Records

![CyberShield statistical summary CSV](screenshots/cuda-csv-statistical-summary.png)

**Figure 3:** Imported statistical summary CSV
containing three configuration records and
29 columns.

The displayed fields include median CPU time,
median GPU total time, median-based speedup,
performance winner and correctness status.

### Independent Summary Export

![CyberShield independent summary export](screenshots/cuda-csv-independent-summary.png)

**Figure 4:** Independent statistical summary
export demonstrating that individual trial
export is not required.

### Automated CSV Validation

![CyberShield automated CSV validation](screenshots/cuda-csv-automated-validation.png)

**Figure 5:** Automated CSV validation covering
export functionality, statistical calculations,
schema verification, path restrictions and
existing file overwrite protection.

## Applications

Structured CSV data supports:

- Microsoft Excel performance analysis.
- External statistical calculations.
- CPU and GPU performance comparisons.
- Benchmark result visualization.
- Comparison of optimization experiments.
- GPU block-size evaluation.
- Future Java GUI dashboard integration.
- Preservation of measured experimental results.

## Benefits

- Independent and simultaneous CSV export modes.
- Consistent machine-readable data schemas.
- Preservation of measured numerical precision.
- Warm-up exclusion from exported measurements.
- Configuration-level statistical summaries.
- Existing output file overwrite protection.
- Automated cross-file statistical verification.
- Compatibility with existing benchmark commands.

## Limitations

Benchmark measurements are based on separate
executable processes rather than true in-process
repeated execution.

Hardware temperature, clock frequencies and
background system activity are not controlled.

CSV exports do not contain dedicated timestamps,
hardware identifiers or Git revision identifiers.

Generated CSV files do not include individual
containment scenario timings.

Dual-file export is not transactional. If the
second export fails during writing, the first
successfully exported file may remain.

Mid-export failure recovery has not been tested.

The current GUI does not yet import these CSV files.

The validation suite verifies numerical and
structural consistency rather than physical
timer accuracy.

Generated CSV files remain in the local output
directory. The repository contains implementation,
tests, documented measurements and screenshot
evidence rather than automatically generated
benchmark files.

## Future Improvements

- Benchmark metadata and timestamps.
- Git revision tracking within exported results.
- Per-scenario benchmark export.
- Integrated benchmark and CSV regression commands.
- Transactional export handling.
- CUDA synchronization optimization.
- Block-size performance comparison.
- Java GUI CSV import.
- Interactive performance dashboard.

## Conclusion

CyberShield now supports individual measured
trial export and configuration-level statistical
summary export.

The trial CSV contains ten columns, while the
summary CSV contains 29 columns.

Independent and simultaneous exports have been
successfully verified.

All 11 dedicated CSV validation checks passed.

The existing benchmark regression suite remains
fully functional.

Combined verified CUDA testing coverage has
reached 110 checks across three test suites.

Structured benchmark data provides a foundation
for subsequent CUDA optimization and graphical
performance analysis.

## Related Documentation

- [CPU and GPU Performance Timing](cuda-performance-timing.md)
- [Repeated CUDA Benchmark](cuda-repeated-benchmark.md)
- [CUDA Block Configuration](cuda-block-configuration.md)
- [CUDA Device Information](cuda-device-information.md)
- [Shared CUDA Utilities](cuda-utilities.md)
- [Portable CUDA Build](cuda-portable-build.md)
