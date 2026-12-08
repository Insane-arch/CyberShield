# Distributed build and verification

Run these commands from Sultan's checkout in Windows PowerShell 5.1 with a JDK
on `PATH`. The full build needs MPJ Express 0.44 and `MPJ_HOME` pointing to an
installation with `lib/mpj.jar` and `lib/starter.jar`.

```powershell
& ./scripts/build-mpj.ps1
& ./scripts/test-distributed.ps1
```

The build writes core classes to `out` and MPI classes to `out/mpi`.
The combined test runs in an isolated temporary workspace with a fresh build.
It retains logs after a failure. Pass `-KeepArtifacts` to retain successful logs
and classes. Pass `-CoreOnly` to either command for TCP-only work without MPJ.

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
