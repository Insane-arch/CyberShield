# Configurable Coordinator Connection and Read Timeouts

## Bounded retries

Pass `-Dcybershield.maxRetries=1` before `-cp` in the coordinator command to
retry a failed request once on the same endpoint using a fresh session. The
allowed range is 0 through 5, with a default of 0.

Connection and read timeouts, socket failures, and incomplete responses can
trigger a retry. Invalid response IDs and out-of-range totals end the request.
The coordinator compares the returned totals against its local references and
fails when a total differs.

Allow enough worker sessions for the attempt budget. If a worker completed a
simulation and its response was lost, a retry may run that scenario again. The
coordinator records one accepted result per scenario. Each attempt uses the
configured connection and read timeouts.

Set `-Dcybershield.retryDelayMs=250` to wait 250 milliseconds before a retry.
The default is zero. The delay applies to the fixed coordinator's same-worker
retry. Interrupting the coordinator cancels pending retry delays. Any current
blocking socket calls finish or reach their configured timeouts.

```powershell
javac -cp out -d out tests/cybershield/CoordinatorRetryChecks.java
java -cp out cybershield.CoordinatorRetryChecks
```

## Project Information

- Project: CyberShield - Network Attack Containment Simulator
- Muhammad Hamza Naseer - 247121
- Sultan Majeed - 247187
- Implementation and testing: Sultan Majeed
- Branch: sultan-distributed-mpi
- Date: 6 December 2026

## Objective

Improve distributed communication reliability by allowing
configurable coordinator connection and socket read timeouts.

The coordinator must detect unresponsive workers and report
communication failures without incorrectly reporting successful
distributed execution.

## Previous Implementation

The coordinator previously used fixed timeout values:

| Parameter | Previous value |
| --- | ---: |
| Connection timeout | 5000 ms |
| Read timeout | 10000 ms |

These values could not be changed without modifying the source code.

## Implemented Improvements

- Configurable TCP connection timeout.
- Configurable socket read timeout.
- Positive integer configuration validation.
- Endpoint-specific timeout diagnostics.
- Explicit communication failure reporting.
- Preservation of existing default timeout values.
- Backward compatibility with existing endpoint arguments.
- Concurrent execution across three worker connections.

## Source and Test Files

| File | Purpose |
| --- | --- |
| src/cybershield/MultiWorkerCoordinator.java | Coordinator implementation |
| scripts/test-coordinator-timeout.ps1 | Automated coordinator testing |
| scripts/test-worker-timeout.ps1 | Existing regression testing |

## Configuration Properties

Java system properties are used to configure timeouts
without changing the existing endpoint argument format.

| Property | Default value |
| --- | ---: |
| cybershield.connectTimeoutMs | 5000 ms |
| cybershield.readTimeoutMs | 10000 ms |

Both properties require positive integer values.

## Implementation Design

The connection timeout is passed to Socket.connect().

The read timeout is applied using Socket.setSoTimeout().

SocketTimeoutException is handled separately during
connection establishment and response reading.

Each timeout error identifies the affected worker endpoint
and its configured timeout value.

The coordinator waits for all started request threads
before evaluating the distributed execution results.

If any worker request fails, the coordinator terminates
with a failure instead of reporting a successful comparison.

## Compilation

```powershell
javac -d out src/cybershield/*.java
```

## Manual Configuration Testing

### Invalid Connection Timeout

```powershell
java "-Dcybershield.connectTimeoutMs=0" -cp out cybershield.MultiWorkerCoordinator
```

Observed exit code: 2.

### Invalid Read Timeout

```powershell
java "-Dcybershield.readTimeoutMs=-100" -cp out cybershield.MultiWorkerCoordinator
```

Observed exit code: 2.

### Non-Numeric Read Timeout

```powershell
java "-Dcybershield.readTimeoutMs=abc" -cp out cybershield.MultiWorkerCoordinator
```

Observed exit code: 2.

All invalid configurations were rejected successfully.

## Successful Custom Timeout Execution

Start three local worker processes:

```powershell
foreach ($port in 5521,5522,5523) {
    Start-Process java.exe -ArgumentList "-cp out cybershield.WorkerServer 127.0.0.1 $port"
}
```

Execute the coordinator after all workers are listening:

```powershell
java "-Dcybershield.connectTimeoutMs=2000" "-Dcybershield.readTimeoutMs=3000" -cp out cybershield.MultiWorkerCoordinator 127.0.0.1 5521 127.0.0.1 5522 127.0.0.1 5523
```

## Verified Simulation Results

| Scenario | Local total | Worker total | Match |
| --- | ---: | ---: | --- |
| No defence | 100 | 100 | YES |
| Isolate Computer 1 | 1 | 1 | YES |
| Protect Computer 51 | 50 | 50 | YES |

| Parameter | Observed value |
| --- | ---: |
| Connection timeout | 2000 ms |
| Read timeout | 3000 ms |
| Computers per task | 100 |
| Steps per task | 99 |
| Worker connections | 3 |
| Coordinator exit code | 0 |

All three worker totals matched local execution.

## Unresponsive Worker Testing

A local TCP listener was used to simulate a worker
that accepts a coordinator connection but does not
return a simulation response.

### Simulated Unresponsive Worker

```powershell
$listener = [System.Net.Sockets.TcpListener]::new(
    [System.Net.IPAddress]::Loopback, 5531
)

$listener.Start()

try {
    $client = $listener.AcceptTcpClient()
    Start-Sleep -Seconds 5
}
finally {
    if ($client) { $client.Dispose() }
    $listener.Stop()
}
```

Two healthy workers were started on ports 5532 and 5533.

### Coordinator Execution

```powershell
java "-Dcybershield.connectTimeoutMs=2000" "-Dcybershield.readTimeoutMs=1500" -cp out cybershield.MultiWorkerCoordinator 127.0.0.1 5531 127.0.0.1 5532 127.0.0.1 5533
```

### Observed Failure

    Worker at 127.0.0.1:5531 failed:
    java.io.IOException: Read timeout after 1500 ms
    at 127.0.0.1:5531

The coordinator reported that one or more worker
requests failed and did not report a successful comparison.

Observed coordinator exit code: 1.

## Automated Coordinator Testing

The automated PowerShell test suite allocates local ports,
starts Java worker processes, verifies configuration,
simulates communication failure and cleans up temporary
processes and files.

### Execution Command

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/test-coordinator-timeout.ps1
```

### Group 1: Configuration Validation

| Check | Result |
| --- | --- |
| Reject connection timeout 0 | PASS |
| Report connection timeout error for 0 | PASS |
| Reject connection timeout -100 | PASS |
| Report connection timeout error for -100 | PASS |
| Reject connection timeout abc | PASS |
| Report connection timeout error for abc | PASS |
| Reject read timeout 0 | PASS |
| Report read timeout error for 0 | PASS |
| Reject read timeout -100 | PASS |
| Report read timeout error for -100 | PASS |
| Reject read timeout abc | PASS |
| Report read timeout error for abc | PASS |

### Group 2: Custom Timeout Execution

| Check | Result |
| --- | --- |
| Custom connection timeout displayed | PASS |
| Custom read timeout displayed | PASS |
| Coordinator exit code 0 | PASS |
| All simulation results match | PASS |
| All workers completed successfully | PASS |

### Group 3: Default Timeout Compatibility

| Check | Result |
| --- | --- |
| Default connection timeout displayed | PASS |
| Default read timeout displayed | PASS |
| Coordinator exit code 0 | PASS |
| All simulation results match | PASS |
| All workers completed successfully | PASS |

### Group 4: Unresponsive Worker Detection

| Check | Result |
| --- | --- |
| Unresponsive worker read timeout detected | PASS |
| Coordinator returns exit code 1 | PASS |
| Successful comparison is not reported | PASS |
| Remaining healthy workers completed successfully | PASS |

## Automated Test Summary

| Test group | Passed | Failed |
| --- | ---: | ---: |
| Configuration validation | 12 | 0 |
| Custom timeout execution | 5 | 0 |
| Default timeout compatibility | 5 | 0 |
| Unresponsive worker detection | 4 | 0 |
| Total | 26 | 0 |

- Success rate: 100%
- Test suite exit code: 0
- Overall result: ALL TESTS PASSED

## Screenshot Evidence

![Automated coordinator timeout and failure validation](screenshots/socket-coordinator-timeout-automated-tests.png)

*Figure 1: Automated coordinator timeout test suite demonstrating
configuration validation, successful custom timeout execution,
default timeout compatibility and unresponsive worker detection.*

The screenshot was collected during a subsequent execution of
the automated test suite. Timing measurements may differ from
the original verified execution.

## Failure Duration Measurement

| Parameter | Value |
| --- | ---: |
| Configured read timeout | 1500 ms |
| Observed failure duration | 1734 ms |
| Difference | 234 ms |

The observed duration includes connection establishment,
request execution, timeout detection, thread completion
and process termination after the measurement begins.

This measurement is not a guarantee of exact socket
timeout precision.

## Regression Testing

The previously implemented worker timeout test suite
was executed again to verify backward compatibility.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/test-worker-timeout.ps1
```

| Metric | Result |
| --- | ---: |
| Total checks | 18 |
| Passed | 18 |
| Failed | 0 |
| Regression exit code | 0 |

## Combined Reliability Test Results

| Test suite | Passed | Failed |
| --- | ---: | ---: |
| Worker timeout tests | 18 | 0 |
| Coordinator timeout tests | 26 | 0 |
| Combined total | 44 | 0 |

## Exit Code Convention

| Exit code | Meaning |
| --- | --- |
| 0 | Successful execution |
| 1 | Communication or execution failure |
| 2 | Invalid configuration |

## Relevance to Parallel and Distributed Computing

Distributed systems depend on reliable communication
between independent computing processes.

Configurable connection and read timeouts reduce the
risk of indefinitely blocked communication operations.

Endpoint-specific diagnostics improve failure identification.

The concurrent coordinator architecture allows healthy
workers to complete their requests even when another
worker becomes unresponsive.

## Limitations

- Actual connection timeout expiration has not been
  independently verified.
- Connection timeout does not cover hostname resolution.
- Read timeout applies to individual blocking reads.
- Neither timeout represents a complete execution deadline.
- Automated tests use local loopback communication.
- Cross-laptop timeout recovery has not been verified.
- Every accepted retry consumes one worker session. Start a worker with sufficient sessions for the expected retries.

## Related Implementation Commit

    4698a78 - feat: support configurable coordinator connection and read timeouts

## Conclusion

Configurable coordinator timeouts improve CyberShield's
distributed communication reliability and diagnostic
capabilities.

All 26 coordinator checks and 18 worker regression checks
passed successfully.

Successful simulation results remain correct, and an
unresponsive worker produces an explicit execution failure.
