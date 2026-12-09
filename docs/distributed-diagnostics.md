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
Select one execution by its UUID and use `byWorker` to filter that
snapshot. The CSV records typed outcomes and excludes endpoint addresses,
arbitrary error text and environment details.

Task dispatch means selection for a worker session. Multiple tasks
can be selected before sending any request, so a failed connection can
leave some selected tasks unsent. Retry and reassignment events describe
scheduler decisions. Inspect the report's attempt and connection records
for attempted requests and possibly executed tasks. Session completion
means the scheduler has received the session outcome. Terminal
task events use the same task IDs and statuses as progress callbacks.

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
