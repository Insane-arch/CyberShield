# Restarting an independent TCP batch

Use a dedicated, existing project-owned directory and call
`CheckpointedBatch.run` with the same ordered `DistributedBatch.Task` list
on each run. Set `resume` to `false` for creation and `true` for restart.
The directory contains `tasks.cscp` and a lock file. Keep the directory under
project control and keep the lock file in place while batches can run.

```java
var checkpoint = new CheckpointedBatch.Configuration(
        Path.of("out", "checkpoints", "my-run"), 2, resume);
var results = CheckpointedBatch.run(request, checkpoint, System.out::println);
```

Progress and returned results use original one-based task IDs. Restored
results appear first in progress callbacks. Returned results follow input
order. Use `restored()` to distinguish a saved completion from one handled
by the current run. Restart can use new endpoints, retry limits, timeouts
and connection sizes. The workload fingerprint includes ordered computer
counts, step counts and scenarios.

The checkpoint stores validated totals and pending markers in a bounded
versioned format. It checks integrity and workload identity before opening
worker sessions. A SHA-256 checksum detects corruption. Creation preserves
existing files. Updates write and flush a temporary file in the same
directory and require support for atomic replacement. A file lock prevents
two cooperating coordinators from using one checkpoint simultaneously.

The save interval counts completed tasks. A normal return also saves any
remaining completions. After interruption, tasks that finished since the
last save may execute again. Independent tasks recreate their synthetic
chain on each attempt. Failed results remain pending after restart. Attempt
history and endpoint information belong to the current execution.

`CheckpointedBatch.runWithReport` returns the same ordered progress
results plus restored, newly completed and pending task counts. It also
reports completed snapshot writes, including creation, and current-run
attempts, including those that possibly executed. Read-only restore emits
no new snapshot or attempt. A task whose reply was lost may have executed
before restart. The checkpoint retains verified totals, so an ambiguous
attempt remains pending until a verified result is received.

The reader expects exactly one slot per ordered workload task and checks
the declared count, integrity digest, and saved total for each original ID.
Each update stages and flushes the whole snapshot before atomic replacement.
When a filesystem refuses atomic replacement, the update fails and leaves
the previous committed checkpoint available. An abrupt process exit can
leave a temporary `tasks-*.tmp` file. Resume reads the committed
`tasks.cscp` only, even when abandoned staging files are present. The
lock file remains in the directory and cooperating processes take an
exclusive operating-system lock while using it.

Local regressions verified ordered and sparse recovery, a second JVM's
lock refusal, incomplete writes, unavailable atomic replacement,
abrupt exit with a partial staging file, and recovery after a framed
worker lost a reply.

## Restarting a partitioned MPI graph

Use an existing project-owned directory for the graph checkpoint. The
launcher snapshots the whole graph at a completed step. Rank zero validates
the state and writes `graph.csgc`, then broadcasts the result to the other
ranks. The save interval counts absolute simulation steps. The final or
converged state is also saved if it falls between intervals.

```powershell
New-Item -ItemType Directory -Path out/graph-restart
& ./scripts/run-mpj.ps1 -Program GraphSimulation -Ranks 3 -ProgramArguments @(11,8,0,'blocking','--checkpoint','out/graph-restart',4,'--stop-after-checkpoint')
& ./scripts/run-mpj.ps1 -Program GraphSimulation -Ranks 5 -ProgramArguments @(11,8,0,'nonblocking','--resume','out/graph-restart','--verify-steps')
```

The first command stops successfully after publishing step 4. The second
starts a new MPJ process, restores step 4, verifies the saved state and four
remaining steps, and finishes with 9 compromised computers. The same
computer count, step limit and defence scenario are required. The new job
can change its rank count and exchange mode. Step verification and measured
boundary payloads then cover the resumed interval. An already converged
snapshot can finish without repeating steps when convergence is enabled.

Java callers use `MpjGraphExecution.Checkpoints(saveDirectory, interval,
resumeDirectory)` with `MpjGraphExecution.run` or `saveAndStop`. Pass a
null save directory and interval zero for a read-only restart. With both
directories set, the restored job can also publish later checkpoints.

The checkpoint contains global computer states, workload metadata, the
completed step, a convergence marker, and a SHA-256 checksum. The format
represents the supported synthetic chain and fixed defence scenarios.
Writing requires atomic file replacement. The publisher flushes the file
before replacement and uses an advisory lock with other publishers.
Existing files belonging to another workload or containing newer state
are preserved. Filesystem and power-loss durability beyond tested atomic
replacement depends on the storage platform. Recovery uses a new MPJ job.
Transparent live rank recovery remains outside the supported modes.
