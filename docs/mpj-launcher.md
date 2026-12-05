# MPJ Demo Launcher

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Sultan Majeed — PowerShell launcher, configuration validation,
and execution checks.

## Purpose

The launcher provides one command for starting the existing Java MPJ
demonstrations. It checks configuration and required files before
starting MPJ Express.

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
| RankDemo | 1–12 |
| PointToPointDemo | Exactly 2 |
| MultiRankSimulation | Exactly 4 |
| CollectiveSimulation | Exactly 3 |
| BatchSimulation | 1–12 |

The launcher defaults to RankDemo with four ranks.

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

### Configurable collective simulation

From an existing PowerShell terminal, pass the application arguments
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
- The selected demo has a supported rank count.
- The requested demo class exists.
- Required core classes exist for simulation demos.
- Application arguments are supported by the selected demo.

CollectiveSimulation accepts either no application arguments or two
integers: computers and steps.

Allowed values:

- Computers: 3–1000.
- Steps: 0–1000.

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

## Exit Codes

- Launcher validation failures return 1.
- Nonzero Java process exit codes are passed through.
- A Java process exit code of 0 is reported as 0.

Parameter-binding errors can occur before the script body executes.

Exit code 0 alone does not prove simulation correctness.
Read the application's result checks as well.

## Execution Scope

The launcher uses MPJ Express multicore mode on one computer.

This demonstrates MPI-style communication through MPJ's Java API.
It does not establish execution across multiple computers.

No speedup was measured by these launcher checks.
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
