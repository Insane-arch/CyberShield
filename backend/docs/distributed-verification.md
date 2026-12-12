# Distributed build and verification

From the integrated repository root, open Windows PowerShell with java and javac
from the same JDK on PATH. Use JDK 25 to match the published release toolchain.
For MPI, extract MPJ Express 0.44 separately and set MPJ_HOME to the directory
containing lib/mpj.jar and lib/starter.jar.

    java -version
    javac -version
    $env:MPJ_HOME = "D:\Tools\mpj-v0_44" # Substitute your extracted installation path.
    powershell -NoProfile -ExecutionPolicy Bypass -File .\backend\scripts\build-mpj.ps1
    powershell -NoProfile -ExecutionPolicy Bypass -File .\backend\scripts\test-distributed.ps1

The integrated build writes core classes to backend/out and MPI classes to
backend/out/mpi. In a fresh checkout, the script creates both output directories.
Keep desktop classes in the separate output produced by scripts/build-desktop.ps1.
The examples below that start with ./scripts assume the working directory is backend.

The combined test runs in an isolated temporary workspace with a fresh build.
It retains logs after a failure. Pass `-KeepArtifacts` to retain successful logs
and classes. Pass `-CoreOnly` to either command for TCP-only work without MPJ.
The backend build requires JDK 22 or newer by default. Both backend source
sets compiled with javac targeting Java 22. Runtime verification used JDK 25.
Use -MinimumJavaMajor 25 to enforce the verified release toolchain.

```powershell
& ./scripts/build-mpj.ps1 -CoreOnly -MinimumJavaMajor 25
```

## December 12, 2026 release hardening verification

The executable tree at revision 9609e50 passed on Windows with Microsoft
OpenJDK 25.0.4.1 and MPJ Express 0.44.

| Check from the repository root | Exit code | Observed result |
| --- | --- | --- |
| backend/scripts/build-mpj.ps1 | 0 | 57 core and 31 MPJ sources compiled |
| backend/scripts/test-distributed.ps1 | 0 | All suites passed, including 85 PowerShell TCP assertions, 59 bounded local MPJ cases and sparse graph exchange |
| scripts/build-desktop.ps1 | 0 | 181 sources compiled into a separate desktop class directory |
| scripts/test-collaborator-compatibility.ps1 -BackendClasses .\backend\out | 0 | Desktop integration checks passed with loopback TCP |
| scripts/test-collaborator-compatibility.ps1 -BackendClasses .\backend\out -Mpi | 0 | Desktop integration checks passed with loopback TCP and local MPJ |

This verification used one laptop. The [December 10 physical MPI record](../../docs/testing/final-physical-mpi.md)
contains separately collected baseline cluster evidence.

## Backend follow-up verification

The executable tree at revision 97d67d1 passed a clean backend build
of 58 core Java and 31 MPJ sources. The full distributed suite, desktop
build, and TCP and MPI compatibility checks each exited with status zero.
This run used Windows, OpenJDK 25.0.4.1, MPJ Express 0.44, and one laptop.

The managed three-worker launch, monitor and coordinator also passed on
IPv4 loopback. The coordinator validator accepted both expanded IPv6
loopback output and an IPv4-mapped input that resolved to IPv4 loopback.
Standalone TCP and MPJ sweep checks wrote verified trial CSVs in isolated
output directories. Physical checks remain pending for this branch.

## Targeted checks

From the integrated repository root, use these commands during backend work.

    powershell -NoProfile -ExecutionPolicy Bypass -File .\backend\scripts\test-build-portability.ps1 -CoreOnly
    powershell -NoProfile -ExecutionPolicy Bypass -File .\backend\scripts\test-worker-timeout.ps1

The portability check builds fresh classes from paths with spaces. The worker
timeout suite uses the existing backend/out classes, so rebuild after changing
Java sources. For the complete suite, run backend/scripts/test-distributed.ps1
with MPJ_HOME set. Append -KeepArtifacts to review successful logs. A failed
suite prints its full log path and retains the surrounding verification workspace.
TCP process fixtures also print the path of their preserved failure logs.

## Alternate build output

```powershell
$classes = Join-Path $env:TEMP 'CyberShield clean classes'
& ./scripts/build-mpj.ps1 -OutputDirectory $classes
& ./scripts/run-socket.ps1 -Mode Demo -ClassDirectory $classes
& ./scripts/run-mpj.ps1 -Program BatchSimulation -Ranks 5 -ClassDirectory $classes
```

The socket demo manages three loopback workers and prints the verified
100-computer, 99-step scenario totals. Its logs and CSV are saved under
`out/benchmarks`. Worker and coordinator modes accept explicit endpoints,
session limits, timeout settings and retry options. See the
[persistent worker guide](persistent-worker-server.md) and
[coordinator guide](coordinator-timeouts.md).

```powershell
& ./scripts/run-socket.ps1 -Mode Worker -BindAddress 127.0.0.1 -Port 5001 -MaxSessions 3 -HealthPort 5101
& ./scripts/run-socket.ps1 -Mode Coordinator -Endpoints 127.0.0.1,5001,127.0.0.1,5002,127.0.0.1,5003
```

Run the coordinator after workers are listening on all three configured ports.
The [socket benchmark guide](socket-benchmark.md) covers both benchmark sweeps.

## Final local verification on December 8, 2026

Source revision `2011aa0` passed a fresh build of 34 core Java sources and
eight MPJ sources on Microsoft OpenJDK 25.0.4.1 and MPJ Express 0.44.

| Verification | Outcome |
| --- | --- |
| Java containment, protocol, configuration, batch, retry, monitoring and benchmark suites | Passed |
| PowerShell worker timeout, coordinator timeout, and persistent worker suites | 18, 32, and 35 checks passed |
| Bounded MPJ launcher suite | All 11 cases passed |
| Structured MPJ adapter and batch result parser | Passed |
| Managed three-worker socket demo | Returned 100, 1, and 50 |
| Hamza's `DistributedIntegrationChecks --mpi`, compiled from read-only revision `b42ca26` | Passed using the fresh Sultan classes |

The latest local checks covered TCP worker loss, cancellation and socket
cleanup, and MPI point-to-point and collective workloads. Earlier and larger
local benchmark measurements remain in the [benchmark guide](socket-benchmark.md).
The local results cover one physical computer.

## Third-plan verification on December 9, 2026 PKT

`./scripts/test-distributed.ps1 -KeepArtifacts` passed at `3861d539c32104a946ed3b724e8877376e9b18fa`. It built 55 core and 14 MPJ Java sources into a fresh isolated workspace with Microsoft OpenJDK 25.0.4.1 and MPJ Express 0.44 in multicore mode.

| Verification | Outcome |
| --- | --- |
| Java test suites | All 24 passed. They covered TCP protocol, batching, timeouts and session lifecycle, graph and TCP checkpoint recovery, metrics, result parsing, archives, and process-tree cancellation. |
| PowerShell TCP reliability | All 85 checks passed (18 worker timeout, 32 coordinator timeout, 35 persistent-worker checks). |
| Bounded MPJ launches | All 42 passed, including expected configuration failures and per-step comparisons across all three exchange modes. |
| Partition invariants | All 11,976 supported rank and chain-size combinations passed. |
| MPI checkpoint and differential verification | Separate-process restore and repartitioning passed. Incompatible and damaged snapshots were refused. The per-step verifier detected the injected test-only state mismatch. |
| Benchmark and archive execution | Verified timing and schema checks passed, as did mixed-case archives, replay, recorded commands, interrupted journal inspection, and a verified graph case after a failed TCP case. |

Logs and fresh classes were retained on the verification host under `CyberShield-verification-9ce2bb9015c844669f60de702c96ce28` in its temporary directory. The [graph performance report](mpi-graph-performance.md) contains the measured comparison CSVs. Verification used loopback TCP and one physical computer.
