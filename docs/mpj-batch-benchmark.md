# MPJ Batch Performance Benchmark

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Sultan Majeed — MPJ benchmark, timing boundaries, and result verification.

## Purpose

Compare sequential and MPJ execution of the same twelve simulation tasks
within one MPJ session.

The benchmark alternates execution order to reduce systematic ordering
bias. Each task receives a fresh network in every run.

## Configuration

| Setting | Value |
| --- | --- |
| Topology | Chain |
| Simulation tasks | 12 |
| Computers per task | 500 |
| Steps per task | 499 |
| MPJ ranks in recorded run | 3 |
| Tasks per rank | 4 |
| Warm-up pairs | 3 |
| Measured pairs | 6 |
| Java version | 25.0.4.1 |
| Available JVM processors | 12 |
| Execution mode | MPJ Express local multicore |

Each pair contains one sequential batch and one MPJ batch.

The twelve tasks repeat no defence, source isolation, and middle
protection four times.

Rank 0 participates in the parallel simulation and collects results.

## Correctness Checks

Expected final compromised totals:

| Scenario | Expected total |
| --- | ---: |
| No defence | 500 |
| Isolate Computer 1 | 1 |
| Protect Computer 251 | 250 |

Sequential results are checked against expected totals.

MPJ results are checked for both task ID and expected total.
Verification occurs outside the measured interval.

The root rank broadcasts the verification outcome so all ranks can
stop together if a result fails.

These checks verify final totals and returned task IDs, not every
intermediate computer state.

## Timing Boundaries

Both modes include:

- Fresh network construction.
- Simulation task creation and execution.
- Collection of final compromised counts.

MPJ timing additionally includes:

- Scatterv task distribution.
- Gatherv result collection.
- Completion synchronization.

Both modes exclude:

- Initial synchronization before timing starts.
- Application communication/result buffer preparation.
- Verification and verification-status broadcasts.
- Console printing.
- JVM startup and MPI initialization.
- CSV export in the current version.

Elapsed time is measured on rank 0 using System.nanoTime().

During the sequential baseline, rank 0 executes all twelve tasks while
the remaining ranks wait.

## Recorded Measurements

These measurements preserve the original three-rank benchmark run,
before CSV export was added.

| Run | First mode | Sequential (ms) | MPJ (ms) |
| --- | --- | ---: | ---: |
| 1 | MPJ | 362.276 | 148.132 |
| 2 | Sequential | 353.539 | 142.378 |
| 3 | MPJ | 356.058 | 188.348 |
| 4 | Sequential | 348.917 | 151.175 |
| 5 | MPJ | 366.519 | 156.461 |
| 6 | Sequential | 357.793 | 143.754 |

| Summary | Result |
| --- | ---: |
| Average sequential time | 357.517 ms |
| Average MPJ time | 155.041 ms |
| Speedup | 2.31x |
| Efficiency | 76.86% |

All twelve task totals passed verification in every warm-up and
measured mode.

Observed process exit code: 0.

## Calculations

Speedup = average sequential time / average MPJ time

Efficiency = speedup / number of ranks × 100%

The program calculates these values using unrounded measurements.

Efficiency describes scaling relative to the rank count.
It is not CPU utilization.

## Interpretation

In this run, MPJ completed the batch in approximately 43% of the
sequential execution time.

The speedup uses the sequential baseline measured in this same session.
The earlier standalone sequential average of 430.997 ms is not used
in this calculation.

Equal task counts do not guarantee equal work: defence scenarios can
require different amounts of computation.

## Build and Run

From the repository root in PowerShell:

```powershell
$env:MPJ_HOME = "D:\Tools\mpj-v0_44"

powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\build-mpj.ps1

powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\run-mpj.ps1 -Program BatchSpeedupBenchmark -Ranks 3

$LASTEXITCODE
```

The MPJ installation path is specific to this development computer.

The launcher checks that the benchmark and CSV exporter classes exist.

Direct execution remains supported:

```powershell
java -jar "$env:MPJ_HOME\lib\starter.jar" -np 3 -dev multicore -cp "out\mpi;out" cybershieldmpi.BatchSpeedupBenchmark
```

## CSV Export

The current version exports six measured pairs after every result
check passes.

Rank 0 saves a uniquely named CSV under out/benchmarks.
Export occurs outside the timed intervals.

Check for CSV EXPORT PASS and inspect the saved file.
Exit code 0 alone does not confirm successful export.

See [CSV Export Documentation](mpj-benchmark-csv.md).

## Additional Results

- [Rank Scaling Results](mpj-rank-scaling.md) compares one, three,
  and five ranks.
- [Launcher Documentation](mpj-launcher.md) records a later successful
  benchmark launch with 2.48x speedup.

These are separate sessions and do not replace the measurements above.

## Limitations

- Execution uses local multicore mode on one computer.
- It does not measure communication between separate laptops.
- Other MPJ ranks wait during the sequential baseline; runtime activity
  may affect its timing.
- Results depend on workload, rank count, JVM behaviour, and system load.
- One session with six measured pairs is not a guarantee of future speedup.
- The measurement table above records only the original three-rank run.
- Fatal JVM failures and communication failures are not recovered.
- Exit code 0 alone is insufficient: verification and export messages
  must also be checked.

## Three-Rank Benchmark Screenshot

![MPJ batch benchmark with three local ranks](screenshots/mpj-batch-benchmark-three-ranks.png)

Figure 1: All twelve task totals pass verification in every warm-up
and measured mode. Sequential execution averages 357.517 ms, while
three-rank MPJ execution averages 155.041 ms. The measured speedup
is 2.31x, with 76.86% efficiency. Execution uses local multicore mode
on one computer.