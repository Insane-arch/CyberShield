# Sequential Batch Benchmark

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Sultan Majeed — sequential batch benchmark and result verification.

## Purpose

Measure the time required for one thread to execute twelve simulation
tasks consecutively.

This provides a baseline workload for the planned MPJ comparison.
This program does not calculate parallel speedup.

## Configuration

| Setting | Value |
| --- | --- |
| Topology | Chain |
| Tasks per batch | 12 |
| Computers per task | 500 |
| Steps per task | 499 |
| Warm-up batches | 3 |
| Measured batches | 6 |
| Java version in recorded run | 25.0.4.1 |
| Available JVM processors | 12 |

Tasks repeat three scenarios: no defence, source isolation, and
middle-computer protection. Each scenario appears four times.

Every task in every batch receives a fresh network.
Computer 1 starts compromised.

## Expected Results

| Scenario | Expected compromised computers |
| --- | ---: |
| No defence | 500 |
| Isolate Computer 1 | 1 |
| Protect Computer 251 | 250 |

Every warm-up and measured batch checks all twelve totals against
these expected values.

These checks verify final totals, not every intermediate computer state.

## Timing Method

Elapsed time is measured using System.nanoTime().

Included:

- Result-array allocation.
- Fresh network construction.
- ScenarioTask creation.
- Execution of all twelve tasks.
- Collection of final compromised counts.

Excluded:

- Result verification.
- Console printing.
- JVM startup.
- Warm-up batches from the reported average.

Each measurement covers the complete twelve-task batch.

## Recorded Results

| Run | Sequential time (ms) |
| --- | ---: |
| 1 | 475.314 |
| 2 | 420.208 |
| 3 | 434.145 |
| 4 | 463.166 |
| 5 | 392.692 |
| 6 | 400.455 |

| Summary | Time (ms) |
| --- | ---: |
| Average | 430.997 |
| Minimum | 392.692 |
| Maximum | 475.314 |

All twelve task totals matched expected values in every warm-up
and measured batch.

Process exit code: 0.

## Build and Run

From the repository root in PowerShell:

```powershell
$env:MPJ_HOME = "D:\Tools\mpj-v0_44"

powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\build-mpj.ps1

java -cp "out\mpi;out" cybershieldmpi.SequentialBatchBenchmark

$LASTEXITCODE
```

The MPJ installation path is specific to this development computer.

The shared build script requires MPJ Express to compile the MPJ sources.
This sequential benchmark itself runs directly with Java and does not
initialize MPJ.

## Interpretation and Limitations

The average of 430.997 ms is an observation from this run, not a
guaranteed execution time.

Background activity, JVM behaviour, and system conditions can change
later measurements.

The JVM reported twelve available processors, but the benchmark executes
simulation tasks consecutively on one application thread.

No MPJ performance measurement has been made in this benchmark.
A fair comparison must use the same workload and document timing
boundaries, including communication overhead.

The later comparison should repeat the sequential measurements alongside
MPJ measurements rather than rely only on this earlier average.
## Execution Screenshot

![Sequential batch benchmark results](screenshots/sequential-batch-benchmark.png)

Figure 1: Twelve simulation tasks execute consecutively per batch.
All task totals pass verification in every warm-up and measured run.
The six measured batches average 430.997 ms, and the process exits
with code 0.
