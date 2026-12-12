# Distributed backend application contract

Hamza's Swing application already offers TCP and MPJ process entry points in
`DistributedDashboardPanel`. Its local integration checks from `b42ca26`
passed against Sultan's compiled core and MPJ classes. The existing dashboard
can keep launching the fixed commands while the project members wire the
configurable APIs during manual integration.

| Existing dashboard path | Default verified workload | Configurable Sultan API |
| --- | --- | --- |
| `DistributedCoordinatorService` with `MultiWorkerCoordinator` | Three worker endpoints, 100 computers, 99 steps, totals 100, 1 and 50 | `DistributedBatch.run(request, policy, onResult)` |
| `DistributedWorkerService` with `WorkerServer` | One simulation session unless configured otherwise | `WorkerServer.Configuration`, optional health port and `WorkerMonitor` |
| `MpjExecutionService` with `BatchSimulation` | 12 tasks of 100 computers and 99 steps with contiguous rank blocks | `MpjBatchExecution.run(configuration, onOutput)` |

The fixed commands use Sultan's compiled `out` path. They can be invoked from
Hamza's build without replacing Hamza's Java classes with matching names.
Retain the existing launch, parse and cancellation code for the fixed modes.

## Integrated class directories

From the repository root, build the desktop with scripts/build-desktop.ps1
and the backend with backend/scripts/build-mpj.ps1. Set the desktop
Distributed workspace class path to the absolute backend/out directory.
Core backend classes live directly under backend/out, with MPI entry points
under backend/out/mpi. The merged desktop build keeps its own classpath
and launches backend commands with the selected backend classes.

Use scripts/test-collaborator-compatibility.ps1 -BackendClasses .\backend\out
to verify TCP. Add -Mpi, with MPJ_HOME configured, to also exercise local MPI.

## Configurable TCP tasks

Build a `DistributedBatch.Request` with workload tasks, distinct worker
endpoints, and `Options` for connect/read timeouts and maximum reassignments.
Call the scheduler on a background thread. Its callback supplies one terminal
result per task, and its final report retains workload order. Interrupt the
calling thread to cancel pending operations and close in-flight sockets.

Populate the existing results table with the one-based task ID, endpoint,
scenario from the request, local reference and compromised count. Use
`Result.status()`, `failureKind()` and `error()` for unsuccessful tasks.
`Report.attempts()` and worker statistics supply recovery and timing details.
Use `WorkerMonitor.refresh()` on a background thread for active health
observations on explicitly configured health ports.

## Configurable MPJ tasks

```java
var environment = MpjBatchExecution.Environment.discover(Path.of("out"));
var configuration = new MpjBatchExecution.Configuration(environment, 5, 8, 7, 2,
    true, Duration.ofSeconds(30));
var run = MpjBatchExecution.run(configuration, System.out::println);
var tasks = run.result().tasks();
```

The caller owns the background thread and may interrupt it to cancel the child
process. A separate, bounded observer delivers output. Post Swing
updates to the Event Dispatch Thread with `SwingUtilities.invokeLater`.
Launcher and result failures report a typed `MpjExecutionException`,
which extends `IOException`. Invalid
configuration is reported as `IllegalArgumentException`.

The `--structured` option also exposes versioned machine records through
`run-mpj.ps1`. A valid header gives ranks, workload, allocation policy and
aggregate total. Each task row gives its one-based ID, zero-based rank,
scenario, reference total and verified worker total. The parser rejects
incomplete or inconsistent output. The default console table continues to
support Hamza's existing adapter.

## Timing and performance fields

TCP benchmark CSVs use `sequential_ns` and `distributed_end_to_end_ns`.
MPJ benchmark CSVs use `sequential_ms` and `mpj_ms`. Convert the units before
putting them into a common display. Match workload and timings before comparing
results. The TCP benchmark includes coordinator scheduling and socket exchange.
The MPI benchmark excludes process startup, which is included in the separate
`MpjBatchExecution.Run.processElapsed()` measurement.

The local TCP and MPJ integration tests verified the default application
contracts. Physical integration belongs to the project members.

## Advanced execution interfaces

| Application operation | Interface | Progress and result |
| --- | --- | --- |
| Run one chain partitioned across MPJ ranks | `MpjGraphExecution.run(Configuration, onOutput)` | Bounded launcher callbacks plus verified totals, rank metrics and elapsed process time |
| Restart independent TCP tasks | `CheckpointedBatch.run(Request, Configuration, onProgress)` | Caller-thread callbacks with original task IDs and restored-result flags |
| Inspect TCP scheduling | `BatchDiagnostics.run(Request, Scheduling, onResult)` | Existing terminal results plus a bounded event snapshot with worker filtering and CSV export |

Use the graph configuration for rank count, computer count, scenario, step
limit, exchange mode and optional convergence. The verified graph result
includes one metric row per rank. Workload, boundary payloads and time in
exchange calls have explicit fields. For socket tasks, select framed mode
only for upgraded workers and keep the legacy constructor for existing
worker deployments.

The latest cross-backend test used an 11-node chain and eight steps.
Sequential, both TCP modes, independent-task MPI and partitioned MPI agreed
on totals of 9 for no defence, 1 for isolation and 5 for protection. A
separate test interrupted an active MPI graph and verified that the child
process exited. The read-only Hamza integration check also passed against
Sultan's advanced build, including independent MPI at 1, 3, 5 and 12 ranks.

See [graph configuration](mpj-graph-simulation.md),
[checkpoint configuration](distributed-checkpoints.md) and
[diagnostic integration](distributed-diagnostics.md).

### December 9 compatibility check

The advertised `origin/hamza-parallel-cuda` tip was `b42ca26b09570716b9fb4014869ea8738e674efa`. The check exported that revision's `src` tree and compiled its 176 Java sources separately from Sultan's fresh build at `3861d539c32104a946ed3b724e8877376e9b18fa`. Hamza's `DistributedIntegrationChecks --mpi` passed the loopback worker and coordinator contracts and independent MPI runs on 1, 3, 5, and 12 local ranks. The test used separate class directories and changed no Hamza source or branch. [Sultan regression record](distributed-verification.md#third-plan-verification-on-december-9-2026-pkt)
