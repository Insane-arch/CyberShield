# Socket-Based Simulation Execution

Project members:
- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Entry points

- `WorkerServer` listens for batches of synthetic chain simulations.
- `CoordinatorClient` sends three scenarios to one worker in a single session.
- `MultiWorkerCoordinator` sends the three scenarios concurrently to configured workers.
- [DistributedBatch](distributed-batch.md) schedules configurable workloads through the same protocol.

## Binary protocol

Each TCP connection begins with one big-endian signed 32-bit integer giving
the number of tasks in the session, from 1 to 100. For each task, the
coordinator sends four integers and waits for its response before sending the
next task.

| Message | Fields in order |
| --- | --- |
| Task | One-based consecutive session task ID, computer count (3 to 1000), simulation steps (0 to 1000), scenario code |
| Response | Session task ID, final compromised computer count |

Scenario codes are 0 for no defence, 1 for isolation and 2 for protection.
The coordinator checks the returned ID and count. The fixed coordinator also
compares each total with a fresh local simulation. A protocol error closes the
current connection. A persistent worker can accept another connection when it
has remaining sessions. The worker counts accepted simulation sessions toward
its configured limit.

## Loopback example

Build the core and start a single-session worker.

```powershell
javac -d out src/cybershield/*.java
java -cp out cybershield.WorkerServer 127.0.0.1 5000 10000 1
```

Run the coordinator in a second terminal.

```powershell
java -cp out cybershield.CoordinatorClient 127.0.0.1 5000
```

The local and remote totals for the 100-computer, 99-step chain should both be
100, 1 and 50. This round trip passed against a real worker, which processed all
three tasks over one connection and exited successfully.

The single-worker coordinator uses a five-second connection timeout and a
ten-second blocking read timeout. See [coordinator timeouts](coordinator-timeouts.md)
and [persistent worker sessions](persistent-worker-server.md) for the configurable
commands. Read timeouts apply to blocking reads. The worker waits for its first
connection until a coordinator connects or the process is stopped.

## Regression checks

```powershell
javac -d out src/cybershield/*.java
javac -cp out -d out tests/cybershield/*.java
java -cp out cybershield.WorkerProtocolChecks
java -cp out cybershield.CoordinatorRetryChecks
```

The protocol checks compare the actual bytes with the documented field order
and cover truncated messages, invalid workloads and mismatched task IDs.
