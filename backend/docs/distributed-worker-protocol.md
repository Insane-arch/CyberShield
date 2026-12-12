# Worker protocol compatibility and limits

Existing coordinators and benchmark commands use the legacy request and
response format by default. Updated workers accept legacy and framed
connections on the same simulation listener. To opt in, pass
`WorkerProtocol.FRAMED_V1` to `DistributedBatch.Options` or launch
`SocketBenchmark` with `-Dcybershield.workerProtocol=FRAMED_V1`.
Use the legacy mode when an endpoint runs the original worker.

Framed mode starts with four big-endian integers containing the protocol
marker, version, capability mask and task count. The worker returns a
marker, status, supported version and supported capability mask.
Version 1 advertises fixed-size frames. Negotiation rejects unsupported
versions, unsupported capabilities and task counts outside 1–100.
The coordinator sends task frames only after acceptance.

Each frame has a type and byte length followed by the existing task or
result fields. Exact lengths are checked before decoding, and each task
and result must carry the next expected session ID. A rejected or
truncated frame ends its session. Framed negotiation runs inside the
configured read timeout. Per-task benchmark timings begin after
negotiation. End-to-end and connection durations include it.

The worker binds to loopback by default. On authorized project endpoints,
set `-Dcybershield.allowedPeers=127.0.0.1,::1` before the class name to
limit the simulation listener to a list of exact IPv4 or IPv6 addresses.
The optional health listener retains its separate configuration. The
address allowlist provides filtering only. Use these plaintext protocols
on the project network.

## Negotiation failures

A complete framed greeting with an unsupported version, capability mask or
task count receives a rejection status before the worker closes the session.
A connection that ends during the greeting closes before acknowledgement.
The coordinator treats a rejected or incomplete acknowledgement as a failed
attempt. Select legacy mode explicitly for an older worker. Framed retries
open a fresh connection and negotiate the configured protocol again.

## Worker configuration

WorkerServer accepts up to five positional arguments in this order.

| Position | Setting | Default |
| --- | --- | --- |
| 1 | Bind address shared by the simulation and health listeners | 127.0.0.1 |
| 2 | Simulation port, from 1 to 65535 | 5000 |
| 3 | Idle read timeout in milliseconds, a positive integer | 10000 |
| 4 | Maximum accepted simulation sessions, a positive integer | 1 |
| 5 | Health port, from 1 to 65535 and distinct from the simulation port | Omitted, health disabled |

Omit unused trailing arguments. To enable health, supply all five positions.
The worker trims the bind address and expects numeric arguments without padding.
Supply Java system properties before the class name. A configured peer list
must contain 1 to 64 comma-separated IP literals, with surrounding whitespace
allowed. A durable results directory can be used with or without a health listener.
Startup configuration errors return exit code 2.

## Session limits and deployment

The simulation listener processes one session at a time and accepts
at most the configured session count. Every accepted simulation
connection uses one slot in that budget, including disallowed or
malformed connections. Each batch has at most 100 tasks. The worker
requests a pending connection backlog of 16 by default. Set
`-Dcybershield.connectionBacklog=N` for a requested backlog from 1 to 64.
The operating system controls the effective pending queue.

The positional read timeout still limits how long an individual blocking
read may wait. Set `-Dcybershield.sessionTimeoutMs=N` before the class name
to add an absolute deadline measured from acceptance on the simulation
listener. The default value of zero disables it. The absolute timer
closes the affected socket when its limit elapses. Simulation checks the
same deadline between steps. New sessions start their own timers, and
the health listener has a separate configuration.

```powershell
java '-Dcybershield.sessionTimeoutMs=5000' '-Dcybershield.connectionBacklog=4' '-Dcybershield.allowedPeers=127.0.0.1' -cp out cybershield.WorkerServer 127.0.0.1 5000 1000 10
```

Structured `CS_WORKER_SESSION_V1` lines show the session ordinal, event
and verified tasks in a completed session. A session has an `ACCEPTED`
event and one terminal event. Terminal outcomes are `COMPLETED`,
`DENIED`, `EXPIRED`, `IDLE_TIMEOUT`, `INVALID` and `TRANSPORT_FAILURE`.
The `CS_WORKER_SESSIONS_V1` line aggregates the counts. Admission
diagnostics give the configured limits and the final admitted count.
Existing human-readable summaries are still emitted.

Local tests verified IPv4 and IPv6 peer selection, the order of the
absolute and idle limits, serial admission, session-budget shutdown,
and malformed framed replies. A worker built at `236374b` accepted
legacy mode and closed an explicitly framed connection. The current
worker returns a structured rejection for unsupported framed versions.
## Durable independent tasks

Start a worker with Java system property `cybershield.durableResultsDirectory` pointing to an existing worker-owned directory. Select `FRAMED_DURABLE_V1` in the coordinator's `DistributedBatch.Options`. Use `DistributedBatch.runDurable` with the same execution UUID and ordered workload when retrying across coordinator invocations. A default coordinator invocation generates a fresh UUID. Retries address the same task slot even when a different TCP session assigns it a different session ID.

The worker forces a complete record to disk and publishes it atomically before writing the response. A valid completed record can be returned on replay. The worker rejects a reused execution slot with a conflicting workload. A crash before publication can leave the task eligible for recomputation. Records apply only to workers that can access the same completed result directory. Retain the directory until its executions no longer need deduplication.

The `cybershield.durableResultsLimit` property defaults to 10,000 records. The worker preserves completed records when the cap is reached and refuses new publications. It removes abandoned staging files during publication. In the local worker restart regression, two coordinator runs reused the recorded result and avoided two simulation calls. Legacy and framed V1 traffic can still use this worker.
