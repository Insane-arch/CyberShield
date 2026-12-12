# Persistent Worker Server and Session Recovery

## Project Information

- Project: CyberShield - Network Attack Containment Simulator
- Muhammad Hamza Naseer - 247121
- Sultan Majeed - 247187
- Implementation and testing: Sultan Majeed
- Branch: sultan-distributed-mpi
- Date: 6 December 2026

## Objective

Improve the availability and reliability of distributed workers
by allowing multiple consecutive coordinator sessions without
requiring manual worker restarts.

The worker should remain available after an individual
communication failure when additional sessions are permitted.

## Previous Implementation

The previous WorkerServer accepted only one coordinator
connection before terminating.

This required restarting every worker before executing
another distributed simulation.

A socket read timeout also caused the worker process
to terminate immediately.

## Implemented Improvements

- Configurable maximum number of coordinator sessions.
- Persistent worker execution.
- Recovery from individual socket communication failures.
- Recovery from socket read timeouts.
- Successful and failed session counters.
- Completed task statistics for successful sessions.
- Automatic termination after reaching the session limit.
- Final worker session summary.
- Backward compatibility with existing worker commands.
- Preservation of the existing binary TCP protocol.

## Source and Test Files

| File | Purpose |
| --- | --- |
| src/cybershield/WorkerServer.java | Persistent worker implementation |
| scripts/test-persistent-worker.ps1 | Automated persistent session tests |
| scripts/test-worker-timeout.ps1 | Worker timeout regression tests |
| scripts/test-coordinator-timeout.ps1 | Coordinator timeout regression tests |

## Health and shutdown

A health observation can report READY while the worker is between simulation
sessions, BUSY while a session is active, UNREACHABLE when a health connection
fails or times out, or INVALID_RESPONSE for a truncated or incompatible reply.
Health probes leave the simulation session count unchanged.

For a normal shutdown, let the worker finish its configured number of accepted
sessions. The worker closes both listeners and emits the final session summary.
When stopping a foreground worker before that limit, use Ctrl+C in its own
terminal. For a background worker started by the project launcher, use the PID
printed by that launcher after checking that it still belongs to the worker.
An early stop can interrupt an active simulation and leave the coordinator with
a failed or retryable attempt.

## Command-Line Interface

    java -cp out cybershield.WorkerServer [bind-address] [port] [read-timeout-ms] [max-sessions] [health-port]

### Default Configuration

| Parameter | Default value |
| --- | --- |
| Bind address | 127.0.0.1 |
| Port | 5000 |
| Read timeout | 10000 ms |
| Maximum sessions | 1 |
| Worker mode | Single session |
| Health listener | Disabled |

The maximum session count must be a positive integer.

A session limit greater than one enables persistent mode. The CLI validates the
settings through the immutable `WorkerServer.Configuration` record before
creating the server socket. The record requires a resolved bind address,
a port from 1 to 65535, and positive read timeout and session limit values.

## Worker health monitoring

Pass a distinct fifth port to serve health requests on the worker's bind address.

```powershell
java -cp out cybershield.WorkerServer 127.0.0.1 5001 2000 1 5101
```

Register the simulation and health endpoints together in the coordinator
application. Call `refresh()` on a background thread.

```java
var worker = new WorkerMonitor.Worker(new InetSocketAddress("127.0.0.1", 5001),
    new InetSocketAddress("127.0.0.1", 5101));
var monitor = new WorkerMonitor(List.of(worker), 500);
var report = monitor.refresh();
```

The monitor records ready, busy, invalid-response, or unreachable observations.
A ready or busy response updates the last-response timestamp. The first valid
reply after a failure is marked as recovered. Refreshes visit configured health
ports sequentially and apply the timeout to each connection and blocking read.

The health listener responds independently of simulation traffic and closes
with the worker. Health requests leave simulation session counts intact.
Point monitors at configured health ports. A registered simulation endpoint is
rejected as a health target.

The Java health integration test verified that a monitored worker still ran its
single simulation session. The monitor regression verified protocol versions,
timeouts, and recovery.

## Implementation Design

The worker maintains a server socket while accepting
multiple consecutive coordinator connections.

Each accepted connection is processed independently.

The worker validates incoming simulation tasks, executes
the simulation and returns the result through the existing
binary TCP protocol.

SocketTimeoutException and IOException are handled at
the session level.

When a communication failure occurs, the worker records
the failed session and continues accepting connections
if its configured session limit has not been reached.

## Execution Flow

1. Parse worker configuration.
2. Validate address, port, timeout and session limit.
3. Bind the server socket.
4. Accept a coordinator connection.
5. Increment the accepted session counter.
6. Receive and validate simulation tasks.
7. Execute simulations and return results.
8. Record successful or failed session.
9. Close the current connection.
10. Accept another connection if sessions remain.
11. Display the final execution summary.
12. Release resources and terminate.

## Session Statistics

| Counter | Meaning |
| --- | --- |
| Accepted sessions | Total accepted coordinator connections |
| Successful sessions | Sessions that completed all declared tasks |
| Failed sessions | Sessions terminated by communication failure |
| Tasks in successful sessions | Tasks completed within successful sessions |

Both successful and failed sessions count toward the
configured maximum session limit.

## Compilation

```powershell
javac -d out src/cybershield/*.java
```

## Structured configuration regression

```powershell
javac -d out src/cybershield/*.java
javac -cp out -d out tests/cybershield/*.java
java -cp out cybershield.WorkerConfigurationChecks
```

The configuration test covers the highest allowed port, unresolved addresses,
port zero, and invalid timeout and session limit values. The persistent-worker
and worker-timeout suites also passed all 53 checks after the configuration
change.

## Manual Persistent Execution Testing

Three persistent workers were started using the following
PowerShell command:

```powershell
foreach ($port in 5541,5542,5543) {
    Start-Process powershell.exe -ArgumentList "-NoExit -Command java -cp out cybershield.WorkerServer 127.0.0.1 $port 10000 3"
}
```

Each worker was configured to accept three sessions.

The coordinator was executed three consecutive times
without restarting the workers.

```powershell
foreach ($run in 1..3) {
    Write-Host "COORDINATOR RUN $run"

    java -cp out cybershield.MultiWorkerCoordinator 127.0.0.1 5541 127.0.0.1 5542 127.0.0.1 5543

    Write-Host "Coordinator exit code: $LASTEXITCODE"

    if ($LASTEXITCODE -ne 0) { break }
}
```

## Verified Persistent Execution Results

| Run | No defence | Isolation | Protection | Exit code |
| --- | ---: | ---: | ---: | ---: |
| 1 | 100 | 1 | 50 | 0 |
| 2 | 100 | 1 | 50 | 0 |
| 3 | 100 | 1 | 50 | 0 |

All nine distributed simulation results matched their
corresponding local execution results.

| Metric | Result |
| --- | ---: |
| Worker processes | 3 |
| Coordinator executions | 3 |
| Matching simulation results | 9 |
| Required worker restarts | 0 |
| Failed coordinator executions | 0 |

The coordinator outputs were verified for all three runs.
Individual worker summaries from this manual test were
not separately recorded.

## Manual Failed Session Recovery Testing

A persistent worker was configured with two sessions
and a socket read timeout of 1500 milliseconds.

```powershell
java -cp out cybershield.WorkerServer 127.0.0.1 5551 1500 2
```

### Session 1: Simulated Communication Failure

A local TCP client connected without transmitting
simulation data.

```powershell
$client = [System.Net.Sockets.TcpClient]::new()

try {
    $client.Connect("127.0.0.1", 5551)
    Start-Sleep -Seconds 3
}
finally {
    $client.Dispose()
}
```

Observed worker output:

    Worker read timeout exceeded.
    Configured timeout: 1500 ms
    Worker session terminated.
    Worker remains available for the next coordinator.

### Session 2: Successful Recovery

Two additional healthy workers were started:

```powershell
foreach ($port in 5552,5553) {
    Start-Process java.exe -ArgumentList "-cp out cybershield.WorkerServer 127.0.0.1 $port"
}
```

The coordinator was executed using the existing persistent
worker and the two additional workers.

```powershell
java -cp out cybershield.MultiWorkerCoordinator 127.0.0.1 5551 127.0.0.1 5552 127.0.0.1 5553
```

The persistent worker received and processed a valid
simulation request without restarting.

Observed simulation result: 100 compromised computers.

## Verified Recovery Summary

| Metric | Result |
| --- | ---: |
| Accepted sessions | 2 |
| Successful sessions | 1 |
| Failed sessions | 1 |
| Tasks in successful sessions | 1 |
| Worker exit code | 1 |

Observed overall result:

    COMPLETED WITH FAILURES

The non-zero worker exit code is intentional because
one earlier session failed.

The successful second session demonstrates worker-side
recovery without restarting the process.

The complete coordinator output for this particular
manual recovery run was not separately recorded.

## Automated Testing

The automated test suite communicates directly with
the worker using the existing binary TCP protocol.

It verifies configuration validation, persistent
execution, session limits, failure recovery and
single-session compatibility.

### Execution Command

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/test-persistent-worker.ps1
```

### Group 1: Session Configuration

| Check | Result |
| --- | --- |
| Reject maximum sessions 0 | PASS |
| Report configuration error for 0 | PASS |
| Reject maximum sessions -1 | PASS |
| Report configuration error for -1 | PASS |
| Reject maximum sessions abc | PASS |
| Report configuration error for abc | PASS |

### Group 2: Persistent Execution

| Check | Result |
| --- | --- |
| Persistent mode enabled | PASS |
| Maximum sessions configured as 3 | PASS |
| Session 1 returns expected total 100 | PASS |
| Worker remains available after session 1 | PASS |
| Session 2 returns expected total 1 | PASS |
| Worker remains available after session 2 | PASS |
| Session 3 returns expected total 50 | PASS |
| Same worker process handles all sessions | PASS |
| Exactly three sessions accepted | PASS |
| Three successful sessions recorded | PASS |
| Zero failed sessions recorded | PASS |
| Three completed tasks recorded | PASS |
| Worker exits successfully after session limit | PASS |

### Group 3: Failed Session Recovery

| Check | Result |
| --- | --- |
| Failed session timeout detected | PASS |
| Worker remains available after failure | PASS |
| Recovery availability reported | PASS |
| Recovery session returns expected result | PASS |
| Two accepted sessions recorded | PASS |
| One successful session recorded | PASS |
| One failed session recorded | PASS |
| One completed task recorded | PASS |
| Mixed session result reported | PASS |
| Worker returns exit code 1 after mixed results | PASS |

### Group 4: Single-Session Compatibility

| Check | Result |
| --- | --- |
| Default mode remains single session | PASS |
| Default session limit remains one | PASS |
| Default read timeout remains 10000 ms | PASS |
| Default worker returns expected result | PASS |
| Single accepted session recorded | PASS |
| Default worker exits successfully | PASS |

## Automated Test Summary

| Test group | Passed | Failed |
| --- | ---: | ---: |
| Session configuration | 6 | 0 |
| Persistent execution | 13 | 0 |
| Failed session recovery | 10 | 0 |
| Single-session compatibility | 6 | 0 |
| Total | 35 | 0 |

- Success rate: 100%
- Test suite exit code: 0
- Overall result: ALL TESTS PASSED

## Screenshot Evidence

![Automated persistent worker session and failure recovery tests](screenshots/socket-persistent-worker-automated-tests.png)

*Figure 1: Automated persistent worker testing demonstrating
session configuration validation, consecutive simulation
execution, failed session recovery, single-session
compatibility and the final automated test summary.*

## Regression Testing

Both previously implemented timeout test suites
were executed after implementing persistent sessions.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/test-worker-timeout.ps1

powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/test-coordinator-timeout.ps1
```

| Test suite | Passed | Failed | Exit code |
| --- | ---: | ---: | ---: |
| Worker timeout tests | 18 | 0 | 0 |
| Coordinator timeout tests | 26 | 0 | 0 |

All existing timeout and compatibility checks passed.

## Combined Reliability Testing

| Test suite | Passed | Failed |
| --- | ---: | ---: |
| Worker timeout tests | 18 | 0 |
| Coordinator timeout tests | 26 | 0 |
| Persistent worker tests | 35 | 0 |
| Combined total | 79 | 0 |

## Exit Code Convention

| Exit code | Meaning |
| --- | --- |
| 0 | All configured sessions completed successfully |
| 1 | One or more sessions failed, or an execution failure occurred |
| 2 | Invalid worker configuration |

## Relevance to Parallel and Distributed Computing

Persistent worker processes improve service availability
by remaining operational across independent distributed
execution requests.

Reusing worker processes avoids repeated manual startup
and enables consecutive distributed simulation batches.

Session-level failure handling improves fault isolation
by preventing an individual communication failure from
immediately terminating the entire worker service.

This architecture provides a foundation for implementing
bounded coordinator retries and distributed recovery.

## Limitations

- Workers handle consecutive sessions rather than
  simultaneous coordinator connections.
- Failed sessions consume the configured session limit.
- The initial server accept operation has no timeout.
- Workers may wait indefinitely for remaining sessions.
- A coordinator retry consumes another session if the worker accepts it. See
  [bounded retries](coordinator-timeouts.md#bounded-retries).
- Persistent cross-laptop execution has not been verified.
- Automated tests use local loopback communication.
- Performance improvements from process reuse have not
  yet been measured.
- Recovery does not guarantee completion of tasks from
  the previously failed session.
- The process ID assertion checks the retained process
  object rather than independently inspecting the operating
  system's socket ownership. Consecutive successful requests
  and worker session summaries provide the primary evidence
  of persistent execution.

## Related Implementation Commit

    14dc203 - feat: support persistent worker sessions and session recovery

## Conclusion

The persistent worker implementation allows CyberShield
to execute consecutive distributed simulation requests
without restarting worker processes between sessions.

Worker-side communication failure recovery was verified
successfully.

All 35 persistent worker checks and 44 regression checks
passed, producing a combined total of 79 successful
automated reliability checks.
