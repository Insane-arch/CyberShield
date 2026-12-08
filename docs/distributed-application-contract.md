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
process. The output consumer runs on the adapter's reader thread. Post Swing
updates to the Event Dispatch Thread with `SwingUtilities.invokeLater`.
Launch and verification failures are reported as `IOException`. Invalid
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
