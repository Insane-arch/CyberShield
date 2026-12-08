# Replaying distributed experiments

The experiment archive runs ordered, local graph and socket benchmark
cases and stores the original manifest, execution metadata, argument lists,
case outcomes and verified benchmark CSVs. Each execution gets a new
directory under an existing project-owned archive directory.

```powershell
& ./scripts/build-mpj.ps1
New-Item -ItemType Directory -Path out/experiments -Force
java -cp out cybershield.ExperimentArchive create-graph out/graph.tsv graph-r3 3 11 5 0 NONBLOCKING 0 2
java -cp out cybershield.ExperimentArchive run out/graph.tsv out out/experiments
java -cp out cybershield.ExperimentArchive replay out/graph.tsv out out/experiments
java -cp out cybershield.ExperimentArchive compare out/experiments/ORIGINAL-ID out/experiments/REPLAY-ID
```

Use the UUIDs printed by the run and replay commands. Replay copies the
ordered cases into a new manifest and records the original UUID. Compare
requires the same ordered cases and valid completed-case CSVs. It compares
mean maximum-rank propagation for graph cases and mean distributed
end-to-end duration for socket cases. A ratio above one means the newer
run spent more time in the measured interval.

The manifest is a bounded UTF-8 TSV document. The first line contains the
schema, experiment UUID, replay parent or `-`, and source revision or
`unknown`. The second line records Java version, operating system,
architecture, logical processors and physical memory. Each later line
defines one benchmark case in execution order.

| Backend | Case fields after the backend name |
| --- | --- |
| `graph` | Case name, computers, steps, scenario ID, ranks, exchange mode, warmups, trials |
| `socket` | Case name, computers, steps, tasks, scheduling mode, comma-separated worker ports, tasks per connection, protocol, warmups, trials |

Use `ExperimentManifest.capture` to create a multi-case manifest or add
validated case rows to a newly created manifest before its first execution.
Socket cases depend on already running workers on the IPv4 loopback ports
listed in the manifest. Allow one or more worker sessions per warmup and
trial according to the task count, concurrency and connection batch size.
Each MPJ launch has a 30-second deadline.

`execution.tsv` records the checkout's Git revision when available and
the environment that ran the experiment. Build the classes at that
revision before running the archive to preserve source provenance.
`commands.tsv` represents each benchmark as a project-relative argument
list. The service executes validated Java configurations directly.
`outcomes.tsv` records cases as they start and finish. A failed case
leaves its entry, and remaining cases proceed. An interrupted case
leaves its entry and stops the run. Existing archives and measurements are
preserved. Archive records contain project workload and runtime metadata.
