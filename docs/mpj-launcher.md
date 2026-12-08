# MPJ Demo Launcher

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Sultan Majeed — PowerShell launcher, configuration validation,
and execution checks.

## Purpose

The launcher provides one command for starting Java MPJ demonstrations
and the batch performance benchmark. It checks configuration and
required files before starting MPJ Express.

Script: `scripts/run-mpj.ps1`

## Prerequisites

- Java available through PATH.
- MPJ Express installed.
- MPJ_HOME set in the current terminal.
- Core and MPJ Java sources compiled successfully.

Example setup:

```powershell
$env:MPJ_HOME = "D:\Tools\mpj-v0_44"

powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\build-mpj.ps1
```

The installation path is specific to this development computer.

## Supported Programs

| Program | Ranks accepted by launcher |
| --- | --- |
| RankDemo | 1 to 12 |
| PointToPointDemo | Exactly 2 |
| MultiRankSimulation | Exactly 4 |
| CollectiveSimulation | Exactly 3 |
| BatchSimulation | 1 to 12 |
| BatchSpeedupBenchmark | 1 to 12 |

The launcher defaults to RankDemo with four ranks.

SequentialBatchBenchmark runs directly with Java and is not an MPJ
launcher option.

## Launch Examples

### Rank demonstration

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\run-mpj.ps1 -Program RankDemo -Ranks 4
```

### Point-to-point simulation

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\run-mpj.ps1 -Program PointToPointDemo -Ranks 2
```

### Batch simulation

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\run-mpj.ps1 -Program BatchSimulation -Ranks 5
```

### Batch performance benchmark

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\run-mpj.ps1 -Program BatchSpeedupBenchmark -Ranks 3
```

Check both the result-verification message and CSV EXPORT PASS.
Generated benchmark CSV files are saved under out/benchmarks.

### Configurable collective simulation

From an existing PowerShell terminal, pass application arguments
as a PowerShell array:

```powershell
& .\scripts\run-mpj.ps1 -Program CollectiveSimulation -Ranks 3 -ProgramArguments @("8", "7")
```

This example requests eight computers and seven simulation steps.
This launcher invocation has not yet been verified in the recorded checks.

## Validation

The launcher checks:

- Java is available.
- MPJ_HOME is set.
- starter.jar and mpj.jar exist.
- The selected program has a supported rank count.
- The requested program class exists.
- Required core classes exist for simulation programs.
- Application arguments are supported by the selected program.
- BatchBenchmarkCsvExporter.class exists when launching the benchmark.

CollectiveSimulation accepts either no application arguments or two
integers: computers and steps.

Allowed values:

- Computers: 3 to 1000.
- Steps: 0 to 1000.

The other listed programs accept no application arguments through
this launcher.

The launcher uses absolute classpath entries and temporarily switches
to the repository root during execution.

It does not rebuild sources or detect outdated compiled classes.
Run the build script after editing Java code.

## Verified Checks

### Five-rank batch execution

Command:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\run-mpj.ps1 -Program BatchSimulation -Ranks 5
```

Observed results:

- Twelve simulation tasks executed.
- Each task used 100 computers and 99 steps.
- Rank allocation was 3, 3, 2, 2, and 2 tasks.
- All twelve gathered results matched local and expected totals.
- No-defence tasks returned 100.
- Isolation tasks returned 1.
- Protection tasks returned 50.
- Launcher exit code was 0.

### Invalid point-to-point rank count

Command:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\run-mpj.ps1 -Program PointToPointDemo -Ranks 3
```

Observed message:

LAUNCH FAILED: PointToPointDemo requires exactly 2 ranks.

The launcher returned exit code 1 without starting MPJ.

### Three-rank benchmark execution

Command:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\run-mpj.ps1 -Program BatchSpeedupBenchmark -Ranks 3
```

Observed results:

- Twelve tasks used 500 computers and 499 steps each.
- All task totals passed every warm-up and measured check.
- Sequential average: 328.981 ms.
- MPJ average: 132.613 ms.
- Speedup: 2.48x.
- Efficiency: 82.69%.
- CSV EXPORT PASS reported six measurement rows.
- The launcher reported exit code 0.

Generated CSV:

mpj-batch-ranks-3-37d903f8-59fe-4e7a-a067-79897ad1ea39.csv

This is a separate run from the earlier benchmark measurements.
It does not replace those results.

The launcher does not independently inspect the exported CSV.

## Exit Codes

- Launcher validation failures return 1.
- Nonzero Java process exit codes are passed through.
- Exit code 0 requires a successful Java exit and the program's expected
  verification output. The rank demo must report each requested rank and the
  benchmark must report both result verification and CSV export.
- MPJ Express 0.44 can return 0 when a rank throws an exception. The launcher
  returns 1 when it detects a rank exception or expected output is missing.

Parameter-binding errors can occur before the script body executes.

The launcher checks the application's output for completion. To verify the
benchmark data itself, inspect the generated CSV.

## Execution Scope

The launcher uses MPJ Express multicore mode on one computer.

This demonstrates MPI-style communication through MPJ's Java API.
It does not establish execution across multiple computers.

The batch demonstration checks correctness without measuring speedup.
BatchSpeedupBenchmark measures sequential and MPJ execution times.

## Successful Batch Launch Screenshot

![Five-rank batch executed through the MPJ launcher](screenshots/mpj-launcher-batch-success.png)

Figure 1: The launcher starts twelve simulation tasks across five local
MPJ ranks. All gathered results match local and expected totals.
The launcher returns exit code 0. This check verifies execution and
result correctness; it does not measure speedup.

## Invalid Rank Count Screenshot

![MPJ launcher rejects three ranks for PointToPointDemo](screenshots/mpj-launcher-invalid-ranks.png)

Figure 2: PointToPointDemo requires exactly two ranks. The launcher
rejects a request for three ranks before starting MPJ and returns
exit code 1.
## Benchmark Launch and CSV Export Screenshot

![Benchmark execution and CSV export through the MPJ launcher](screenshots/mpj-launcher-benchmark-csv.png)

Figure 3: The launcher executes the benchmark with three local MPJ
ranks. All task totals pass verification. Sequential execution averages
328.981 ms and MPJ execution averages 132.613 ms, giving 2.48x speedup
and 82.69% efficiency. CSV EXPORT PASS reports six measurement rows,
and the launcher reports exit code 0.
