# Configurable Socket Addresses and Ports

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Sultan Majeed — socket endpoint configuration and argument validation.

## Purpose

The worker and coordinator accept command-line arguments for their
addresses and ports. This allows changing the connection endpoint
without editing Java source code.

## Commands

Worker:

```text
java -cp out cybershield.WorkerServer [bind-address] [port]
```

Coordinator:

```text
java -cp out cybershield.CoordinatorClient [worker-host] [port]
```

Arguments are positional. To specify a port, supply the address first.

| Arguments supplied | Address | Port |
|---|---|---|
| None | 127.0.0.1 | 5000 |
| Address only | Supplied address | 5000 |
| Address and port | Supplied address | Supplied port |

Use --help alone to display usage:

```powershell
java -cp out cybershield.WorkerServer --help
java -cp out cybershield.CoordinatorClient --help
```

## Address Meaning

The worker's bind address selects the local network interface on
which it listens.

The coordinator's worker host identifies the computer it connects to.

The default address, 127.0.0.1, supports communication between
processes on the same computer.

For communication between physical computers, the worker must listen
on an appropriate local network interface, and the coordinator must
use that worker's reachable network address. Network connectivity and
firewall rules must also permit the connection.

Cross-computer execution has not been demonstrated by the local test
described below.

## Input Validation

Both programs check that:

- No more than two positional arguments are supplied.
- The address is not blank.
- The port is an integer between 1 and 65535.
- The address can be resolved.

Invalid arguments produce a message and return before opening a
listening socket or connecting to the worker.

A resolvable address does not guarantee a successful connection.
Binding and connection failures can still produce IOException errors.

## Compile

Run from the project directory in PowerShell:

```powershell
New-Item -ItemType Directory -Force -Path out | Out-Null
javac -d out src\cybershield\*.java
```

## Local Verification on Port 5001

Start the worker in the first terminal:

```powershell
java -cp out cybershield.WorkerServer 127.0.0.1 5001
```

Run the coordinator in a second terminal from the same project
directory:

```powershell
java -cp out cybershield.CoordinatorClient 127.0.0.1 5001
```

Expected worker endpoint:

```text
127.0.0.1:5001
```

Expected comparison:

| Scenario | Local total | Worker total | Match |
|---|---:|---:|---|
| No defence | 100 | 100 | YES |
| Isolate Computer 1 | 1 | 1 | YES |
| Protect Computer 51 | 50 | 50 | YES |

These are the expected results for verification. Execution screenshots
will provide evidence of the actual run.

Restart the worker before each additional coordinator execution,
because it accepts one connection and exits after the batch.

## Invalid Port Checks

Run:

```powershell
java -cp out cybershield.WorkerServer 127.0.0.1 0
java -cp out cybershield.CoordinatorClient 127.0.0.1 abc
```

Each command should print:

```text
Port must be an integer between 1 and 65535.
```

These checks require no running worker.

## Scope and Limitations

Endpoint configuration does not change the task protocol.

The coordinator sends three tasks over one connection and waits for
each response before sending the next task. The worker processes
them sequentially.

This feature does not implement concurrent workers, automatic
discovery, retries, authentication, encryption, or MPI.

The coordinator retains its five-second connection timeout.
Both programs retain ten-second socket read timeouts.
Read timeouts do not limit simulation computation time.
## Custom Port Execution Evidence

![Coordinator verifying three tasks through port 5001](screenshots/socket-custom-port-coordinator.png)

Figure 1: The coordinator connects to 127.0.0.1:5001 and verifies
that worker totals of 100, 1, and 50 match the local results.
This execution uses two Java processes on the same computer.

## Invalid Port Execution Evidence

![Worker and coordinator rejecting invalid ports](screenshots/socket-invalid-port-validation.png)

Figure 2: The worker rejects port 0, and the coordinator rejects
the nonnumeric port abc. Both display the valid port range and
return without starting socket communication.
