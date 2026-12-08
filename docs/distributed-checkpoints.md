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

MPJ graph checkpoints and live rank recovery are deferred. The TCP snapshot
stores independent task progress. A distributed graph restart would require
a collective per-step snapshot with partition state and a new MPI launch.
