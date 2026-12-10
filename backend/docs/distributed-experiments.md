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
requires the same ordered case names, backend, workload, warmup count and
trial count. Graph cases may vary rank count and exchange strategy. Socket
cases may vary worker deployment, scheduling, batching and protocol. The
comparator validates each CSV against its own manifest. It compares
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

## Integrity checks

Comparison requires one successful terminal journal record per case, with
the matching case CSV and no duplicate or missing trial IDs. Graph rows
carry a unique execution UUID, verified state totals and partition metadata.
Socket rows carry the ordered workload, worker count, scheduling and batch
size. New socket CSVs also record worker ports and the protocol.

Successful executions with the V2 execution metadata schema publish
`integrity.tsv` last. It records the manifest UUID and SHA-256 fingerprints
of the archived manifest, execution metadata, arguments, journal and CSV
files. Comparison checks the same bytes that it read to compute the result.
The fingerprints detect changes relative to the published record. The
archive assumes trusted custody of its directory and uses no signature.

Original V1 archives remain readable without an integrity file. They still
need matching metadata, complete trial rows and a successful journal. Their
historical socket CSVs lack port and protocol columns. Keep historical
archives and raw benchmark evidence in their original form.

## Interrupted runs

`java -cp out cybershield.ExperimentArchive inspect out/experiments/RUN-ID` shows each case's last recorded state. Inspection preserves the run directory. It ignores an incomplete final row, marks a started case with no terminal record as interrupted, and identifies later cases as pending. Comparison requires complete successful records and verified artifacts. Replay creates a new run directory.

### Build and runtime identity

New archives record checkout revision and cleanliness before creating the run directory. The compiled class count and SHA-256 identify the sorted relative class paths and their content digests. Graph archives record the MPJ device and SHA-256 hashes of `starter.jar` and `mpj.jar`. The implementation version is recorded when the library declares one. Exported source trees can report unknown checkout state. The archive integrity inventory covers these fields.
