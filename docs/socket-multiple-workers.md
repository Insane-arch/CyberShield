# Concurrent Simulation Tasks across Three Socket Workers

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Sultan Majeed — concurrent socket dispatch, worker result collection,
and comparison against local simulation results.

## Purpose

The coordinator assigns three independent simulation scenarios to
three worker processes.

It starts one communication thread for each worker. Each thread sends
a task and receives its result through a separate TCP connection.

The coordinator waits for all request threads before comparing results.

## Coordinator entry points

Use `MultiWorkerCoordinator` for fixed assignments across three workers. Each
request has its own connection and optional bounded transport retries. The
comparison succeeds only when all three worker totals match their local
references. The [coordinator timeout guide](coordinator-timeouts.md) lists the
JVM properties, defaults, and failure diagnostics.

Use [DistributedBatch](distributed-batch.md) for variable workloads and a
structured report. It assigns the next pending task to an available worker.
The returned results stay in input order, and the progress callback is called
for each terminal outcome, including failures. Interrupt the calling thread
to close in-flight requests.

The coordinator regression suite passed 32 local checks. It verifies the
command line, custom and default timeouts, and successful completion by healthy
workers while another worker is unresponsive.

## Course Concepts

- Task parallelism
- Java threads
- Thread completion using join
- Socket-based communication
- Separate processes
- Result verification

## Execution Configuration

| Setting | Value |
|---|---|
| Worker host | 127.0.0.1 |
| Worker processes | 3 |
| Coordinator request threads | 3 |
| Computers per simulation | 100 |
| Steps per simulation | 99 |
| Network topology | Chain |
| Initially compromised computer | Computer 1 |

The coordinator and three workers run as four separate Java processes
on one computer.

## Task Assignment

| Worker port | Scenario | Expected compromised total |
|---|---|---:|
| 5001 | No defence | 100 |
| 5002 | Isolate Computer 1 | 1 |
| 5003 | Protect Computer 51 | 50 |

Each worker constructs its own network and runs its assigned scenario.
The workers do not share a Java Network object.

## Communication Protocol

The existing WorkerServer protocol is reused.

For each connection, the coordinator sends:

1. Task count: 1
2. Task ID: 1
3. Computer count: 100
4. Step count: 99
5. Scenario identifier: 0, 1, or 2

Each worker responds with:

1. Task ID: 1
2. Compromised-computer total

Task IDs are scoped to each connection. Therefore, using task ID 1
on all three independent connections is valid.

Each worker exits after processing its single-task batch.

## Concurrent Dispatch

The coordinator creates three request threads and starts all three
before joining any of them.

Each request thread owns:

- One socket connection
- One assigned scenario
- One result-array slot
- One failure-array slot

The main thread reads these slots after joining the request threads.
Thread completion through join makes their recorded results visible
to the main thread.

Concurrent dispatch allows worker execution to overlap. It does not
guarantee identical start times or prove a performance improvement.

## Local Verification

Before dispatch, the coordinator runs fresh local simulations.

It checks the local totals against the expected values of 100, 1,
and 50.

For each worker response, it checks:

- The returned task ID is 1.
- The compromised count is between 0 and 100.
- The returned total matches the local total.

This verifies final compromised totals. It does not compare every
computer's state or intermediate simulation steps.

## Compile

From the project directory in PowerShell:

```powershell
New-Item -ItemType Directory -Force -Path out | Out-Null
javac -d out src\cybershield\*.java
```

## Start the Workers

Use three separate terminals, each opened in the project directory.

Terminal 1:

```powershell
java -cp out cybershield.WorkerServer 127.0.0.1 5001
```

Terminal 2:

```powershell
java -cp out cybershield.WorkerServer 127.0.0.1 5002
```

Terminal 3:

```powershell
java -cp out cybershield.WorkerServer 127.0.0.1 5003
```

Wait until all three workers display their waiting messages.

## Run the Coordinator

In a fourth terminal, opened in the project directory:

```powershell
java -cp out cybershield.MultiWorkerCoordinator
```

Expected results:

| Scenario | Port | Local total | Worker total | Match |
|---|---:|---:|---:|---|
| No defence | 5001 | 100 | 100 | YES |
| Isolate Computer 1 | 5002 | 1 | 1 | YES |
| Protect Computer 51 | 5003 | 50 | 50 | YES |

Expected completion message:

```text
All 3 worker totals match local execution.
```

Restart all three workers before another coordinator run.

## Failure Handling

Each request thread records communication or execution failures.

After joining the threads, the coordinator reports any recorded
failures and stops without reporting a successful comparison.

If the main thread is interrupted while joining, it still waits for
the started requests to finish, restores its interrupt status, and
throws InterruptedException.

Each connection uses a five-second connection timeout and a
ten-second socket read timeout.

These timeouts do not provide a total simulation execution deadline.
Workers waiting in accept do not have an accept timeout.

Sockets and streams are closed using try-with-resources.

## Current Limitations

- The coordinator uses fixed host and port settings.
- Each worker accepts one connection per execution.
- Each worker receives one task in this demonstration.
- Task assignment is fixed, with no dynamic load balancing.
- There are no automatic retries or replacement workers.
- The test uses one physical computer.
- No speedup or efficiency measurements are collected.
- Communication uses TCP sockets, not MPI.
## Coordinator Execution Evidence

![Coordinator collecting results from three socket workers](screenshots/socket-multiple-workers-coordinator.png)

Figure 1: The coordinator reports matching local and worker totals
of 100, 1, and 50 for workers on ports 5001, 5002, and 5003.
The run uses separate Java processes on one computer. This output
verifies final totals; it does not measure speedup or execution overlap.

## Missing Worker Verification

The coordinator was run with workers available on ports 5001 and
5002, while no worker was listening on port 5003.

Observed results:

- The connection to port 5003 failed with ConnectException.
- The coordinator reported IllegalStateException.
- No successful comparison message was printed.
- PowerShell reported exit code 1 through $LASTEXITCODE.

This confirms that an unavailable worker prevents the coordinator
from reporting a successful overall comparison. Automatic retry
and reassignment are not implemented.

## Missing Worker Screenshot

![Coordinator reporting an unavailable worker and exit code 1](screenshots/socket-missing-worker-failure.png)

Figure 2: Connection to port 5003 is refused. The coordinator reports
the failed request, stops without claiming success, and exits with
code 1.

## Manual Recovery Verification

After the missing-worker check, all three workers were restarted
on ports 5001, 5002, and 5003. The coordinator was then run again.

Observed results:

| Scenario | Local total | Worker total | Match |
|---|---:|---:|---|
| No defence | 100 | 100 | YES |
| Isolate Computer 1 | 1 | 1 | YES |
| Protect Computer 51 | 50 | 50 | YES |

The coordinator printed its successful completion message.
PowerShell reported exit code 0 through $LASTEXITCODE.

This verifies recovery through manually restarting the workers
and rerunning the coordinator. Automatic retry is not implemented.

## Manual Recovery Screenshot

![Successful coordinator rerun after restarting all three workers](screenshots/socket-manual-recovery.png)

Figure 3: After manually restarting all workers, the coordinator
reports three matching results and exits with code 0.
