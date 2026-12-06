# Configurable Worker Socket Read Timeout

## Project Information

- Project: CyberShield - Network Attack Containment Simulator
- Muhammad Hamza Naseer - 247121
- Sultan Majeed - 247187
- Implementation and testing: Sultan Majeed
- Development branch: sultan-distributed-mpi
- Date: 6 December 2026

## Objective

Improve distributed worker reliability by allowing configurable
socket read timeouts and providing explicit error reporting when
a coordinator fails to transmit the required data.

## Previous Implementation

The previous WorkerServer implementation used a fixed socket
read timeout of 10000 milliseconds.

This prevented users from configuring the timeout according
to different testing and network conditions.

## Implemented Improvements

- Configurable worker socket read timeout.
- Default timeout of 10000 milliseconds.
- Positive integer timeout validation.
- Explicit configuration error messages.
- Explicit socket timeout error messages.
- Coordinator connection information.
- Consistent configuration error exit codes.
- Backward compatibility with existing valid worker commands.

## Modified Source File

    src/cybershield/WorkerServer.java

## Automated Test File

    scripts/test-worker-timeout.ps1

## Command-Line Interface

    java -cp out cybershield.WorkerServer [bind-address] [port] [read-timeout-ms]

### Default Configuration

| Parameter | Default value |
| --- | --- |
| Bind address | 127.0.0.1 |
| Port | 5000 |
| Read timeout | 10000 ms |

## Implementation Design

The timeout is applied to the accepted TCP socket using
the Java Socket.setSoTimeout() method.

A SocketTimeoutException is handled explicitly when a
blocking read exceeds the configured timeout.

The worker reports the timeout configuration and terminates
the current process with a non-zero exit code.

### Execution Flow

1. Parse command-line arguments.
2. Validate the bind address, port and timeout.
3. Bind the server socket.
4. Wait for a coordinator connection.
5. Configure the accepted socket read timeout.
6. Receive and validate simulation tasks.
7. Execute the requested simulations.
8. Return simulation results.
9. Handle timeout exceptions if necessary.
10. Release socket resources and terminate.

## Compilation

```powershell
javac -d out src/cybershield/*.java
```

Observed compilation exit code: 0.

## Manual Execution Testing

### Test 1: Invalid Timeout Configuration

```powershell
java -cp out cybershield.WorkerServer 127.0.0.1 5511 0
```

Observed result:

    Configuration error: Read timeout must be greater than zero.

Observed exit code: 2.

### Test 2: Custom Socket Read Timeout

Start the worker:

```powershell
java -cp out cybershield.WorkerServer 127.0.0.1 5511 1500
```

Simulate an unresponsive coordinator from another terminal:

```powershell
$client = New-Object System.Net.Sockets.TcpClient

try {
    $client.Connect("127.0.0.1", 5511)
    Start-Sleep -Seconds 3
}
finally {
    $client.Dispose()
}
```

Observed worker result:

    Worker read timeout exceeded.
    Configured timeout: 1500 ms
    Coordinator did not provide data within the configured read timeout.
    Worker session terminated.

Observed exit code: 1.

### Test 3: Backward Compatibility

Start three workers in separate terminals without specifying
the optional timeout argument.

```powershell
java -cp out cybershield.WorkerServer 127.0.0.1 5511
```

```powershell
java -cp out cybershield.WorkerServer 127.0.0.1 5512
```

```powershell
java -cp out cybershield.WorkerServer 127.0.0.1 5513
```

Execute the coordinator:

```powershell
java -cp out cybershield.MultiWorkerCoordinator 127.0.0.1 5511 127.0.0.1 5512 127.0.0.1 5513
```

### Verified Simulation Results

| Scenario | Local total | Worker total | Match |
| --- | ---: | ---: | --- |
| No defence | 100 | 100 | YES |
| Isolate Computer 1 | 1 | 1 | YES |
| Protect Computer 51 | 50 | 50 | YES |

Observed coordinator exit code: 0.

All three worker totals matched local execution.

## Automated Testing

The automated PowerShell test suite verifies timeout
configuration, timeout handling and backward compatibility.

The script allocates local TCP ports, starts Java processes,
captures execution output and releases temporary resources.

### Execution Command

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/test-worker-timeout.ps1
```

### Test Group 1: Configuration Validation

| Check | Result |
| --- | --- |
| Reject timeout value 0 | PASS |
| Report configuration error for 0 | PASS |
| Reject timeout value -100 | PASS |
| Report configuration error for -100 | PASS |
| Reject timeout value abc | PASS |
| Report configuration error for abc | PASS |

### Test Group 2: Custom Socket Read Timeout

| Check | Result |
| --- | --- |
| Display custom timeout configuration | PASS |
| Detect unresponsive coordinator | PASS |
| Report configured timeout | PASS |
| Return timeout exit code 1 | PASS |

### Test Group 3: Backward Compatibility

| Check | Result |
| --- | --- |
| Worker 1 uses default timeout | PASS |
| Worker 2 uses default timeout | PASS |
| Worker 3 uses default timeout | PASS |
| Coordinator execution successful | PASS |
| All worker results match local execution | PASS |
| Worker 1 completed successfully | PASS |
| Worker 2 completed successfully | PASS |
| Worker 3 completed successfully | PASS |

## Verified Automated Test Summary

| Metric | Result |
| --- | ---: |
| Total checks | 18 |
| Passed checks | 18 |
| Failed checks | 0 |
| Success rate | 100% |
| Test suite exit code | 0 |

Overall result: ALL TESTS PASSED.

## Screenshot Evidence

![Automated worker timeout and backward compatibility test results](screenshots/socket-worker-timeout-automated-tests.png)

*Figure 1: Automated PowerShell test suite covering timeout
configuration validation, unresponsive coordinator handling,
backward compatibility and the final test summary.*

## Timeout Measurement

| Parameter | Value |
| --- | ---: |
| Configured timeout | 1500 ms |
| Observed duration | 1529 ms |
| Difference | 29 ms |

The observed duration includes socket timeout handling,
process termination and measurement overhead.

This is an observed execution measurement rather than
a guarantee of exact timeout precision.

The screenshot was collected during a subsequent execution
of the test suite. Its measured duration may differ from
the original recorded measurement.

## Exit Code Convention

| Exit code | Meaning |
| --- | --- |
| 0 | Successful execution |
| 1 | Socket timeout termination or execution failure |
| 2 | Invalid command-line configuration |

## Relevance to Parallel and Distributed Computing

Distributed applications depend on reliable communication
between independent processes.

Configurable read timeouts prevent a worker from waiting
indefinitely during an individual blocking socket read.

Explicit error reporting improves failure identification
and supports future distributed recovery mechanisms.

## Limitations

- The timeout applies to blocking reads after connection.
- The initial server accept operation has no timeout.
- The timeout is not a total simulation execution deadline.
- Workers still accept one connection per execution.
- Automatic retries have not been implemented.
- Automated tests use local loopback communication.
- Cross-laptop timeout recovery has not been verified.
- Timing precision was observed but not formally asserted
  by the automated test suite.

## Related Git Commits

| Commit | Description |
| --- | --- |
| db28763 | Configurable worker socket read timeout |
| c451cbd | Automated worker timeout and compatibility validation |

## Conclusion

The configurable worker read timeout improves the reliability
and diagnostic capabilities of CyberShield's distributed
socket architecture.

All 18 automated checks passed successfully, and the
existing distributed simulation results remained correct.