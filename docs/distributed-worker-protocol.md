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

The simulation listener processes one session at a time, requests a
bounded pending connection backlog, caps each batch at 100 tasks and
applies the configured idle-read timeout. Every accepted simulation
connection counts against the existing session limit. This includes
disallowed or malformed connections. The worker reports a stable
violation category and closes the affected session.
