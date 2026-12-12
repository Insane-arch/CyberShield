# Distributed execution diagnostics

Use `BatchDiagnostics` to observe an independent TCP batch with the
existing scheduler and progress callback.

```java
var diagnostics = new BatchDiagnostics(1000);
var report = diagnostics.run(request, DistributedBatch.Scheduling.DYNAMIC, onResult);
diagnostics.snapshot().exportCsv(Path.of("out", "my-batch-events.csv"));
```

Each run gets a UUID. Snapshots contain ordered events and report how many
older events the recorder dropped. Worker numbers are one-based positions
in the request's endpoint list. Zero marks an event without a worker.
Use `byExecution` and `byWorker` to filter a snapshot. The versioned CSV
records typed outcomes and excludes endpoint addresses,
arbitrary error text and environment details.

| Event | Meaning |
| --- | --- |
| `TASK_SELECTED` | The scheduler assigned work to a worker session. |
| `TASK_WRITE_STARTED` | The socket thread began writing the task request. |
| `TASK_DISPATCHED` | The socket thread flushed the request locally. |
| `TASK_UNSENT_RETURNED` | A selected suffix task returned to the queue without charging an attempt. |
| `TASK_ATTEMPT_UNCERTAIN` | A transport failure left the task possibly executed. |
| `RETRY_QUEUED` and `TASK_REASSIGNED` | The scheduler queued another attempt or assigned it to a different worker. |
| `TASK_FINISHED` | The task reached the same terminal result shown in its progress callback. |

Session completion means the scheduler received the connection's outcome.
Attempt and connection records carry detailed error categories and timings.

The recorder stores at most the configured number of events. The report
provides complete outcome and attempt totals, each worker's request
timing and completions per second of cumulative request time. This rate
describes time in measured requests for that worker. End-to-end batch
throughput also includes scheduling overhead and idle time.

## MPI graph results

`MpjGraphExecution.run` streams the local launcher's output and returns a
run UUID, verified graph configuration, and one structured measurement row
per rank, including idle ranks. Each row reports owned computers, neighbour
count, propagation time, local computation time, exchange time and convergence
time. The graph summary reports requested and executed step counts. MPI rank
measurements are emitted after the graph finishes. Their format and the
adapter's deadline are verified by the distributed suite.

Add `--rank-events` to the graph launcher or call
`MpjGraphExecution.runWithRankProgress` for typed live rank events. All
participating ranks, including idle ranks, report lifecycle records.
Progress requires at least 100 completed steps and 100 ms since that
rank's previous progress boundary. Successful runs validate start,
restore when applicable, ordered progress and completion per rank.
`Run.rankEventsFor(rank)` filters retained events and
`Run.exportRankEventsCsv` exports versioned rows with the execution UUID.
Live callbacks use the bounded observer described below.

### Structured batch results

The batch adapter expects a version-1 CYBERSHIELD_MPJ_BATCH header and
one CYBERSHIELD_MPJ_TASK row for each declared task, in one-based input order.
The parser checks the rank assignment, scenario, reference and worker counts,
and aggregate total. The launcher must also emit its verification marker,
and the result configuration must match the requested run. The bounded
diagnostic window still retains required records when the ordinary window
is disabled.

### Launch output and process lifecycle

Both Java MPI adapters accept `MpjOutputLimits`. By default, the recent
diagnostic window retains up to 512 lines and 256 KiB, with a limit of
8,192 input bytes per line. Set the ordinary line and byte limits to
zero to retain just the required records. Structured results, completion
markers and rank failure indications have separate bounded storage.
Only the last successful checkpoint-publication marker is retained.

The adapters return `MpjOutputStats` with discarded lines, discarded
UTF-8 input bytes excluding line endings, and truncated-line counts.
Observer notifications are subject to their own 256-line queue. A slow
observer can lose notifications while the launch output is still drained
and the result verified. The caller gets the observer drop and stall
indicators. The adapter allows a maximum of 250 ms to finish delivery
after reading the output, bounded further by the process time remaining.
A callback already executing is interrupted when delivery is abandoned.

An observer exception stops new notifications and preserves its cause
while the adapter drains process output. Launch, timeout, nonzero-exit,
output, observer, rank and result failures have typed reasons in
`MpjExecutionException`. The exception includes the program, exit code
when known, and retained diagnostics when capture completed.

The local adapter tracks observed launcher descendants and stops them
when the parent exits, the deadline passes or the caller interrupts the
run. This includes observed children that inherited its output pipe.
The cleanup scope covers project-owned processes observed through the
launcher. External MPJ daemons and descendants that detach before they
are observed are outside that scope.

### Local observation overhead

Four alternating measured pairs and one discarded warmup pair were run per
backend on the same Windows machine. The TCP case used one framed worker,
one session per trial, and twelve verified 40-computer/39-step tasks. Mean
batch duration rose from 6.853 ms to 9.068 ms with recording enabled.
Every observed TCP run retained its full trace. [TCP trials](results/socket-observer-overhead-2026-12-09.csv)

The local MPI case used three ranks, non-blocking exchange and an
11-computer/120-step graph. Mean maximum-rank propagation was 564.800 ms
without rank events and 564.080 ms with them. Mean command wall time was
1,121.684 ms without events and 1,138.088 ms with them. Each observed
run emitted nine rank events. These small samples give workload-specific
timings. [MPI trials](results/mpi-rank-observer-2026-12-09.csv)
