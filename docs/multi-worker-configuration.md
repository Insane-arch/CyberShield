# Configurable Multi-Worker Endpoints

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Sultan Majeed — individual worker endpoint configuration and validation.

## Purpose

The multi-worker coordinator accepts a separate host and port for
each of its three workers.

This allows changing worker locations without editing Java code.
Scenario assignment remains fixed.

## Command Format

```text
java -cp out cybershield.MultiWorkerCoordinator [host1 port1 host2 port2 host3 port3]
```

Supply either no arguments or exactly six arguments.

With no arguments, the defaults are:

| Worker | Host | Port | Scenario |
|---|---|---:|---|
| 1 | 127.0.0.1 | 5001 | No defence |
| 2 | 127.0.0.1 | 5002 | Isolate Computer 1 |
| 3 | 127.0.0.1 | 5003 | Protect Computer 51 |

Display help with:

```powershell
java -cp out cybershield.MultiWorkerCoordinator --help
```

## Validation

Before running simulations or opening worker connections, the
coordinator checks:

- The argument count is zero or six.
- Each supplied host is nonblank.
- Each port is an integer between 1 and 65535.
- Each host resolves to an address.
- No two resolved socket endpoints are equal.

Configuration errors print a message and usage instructions, then
exit with code 2.

The duplicate check compares the resolved address and port.
It does not discover whether different network addresses belong
to the same physical computer.

## Custom Endpoint Execution

Start each worker in a separate terminal from the project directory:

```powershell
java -cp out cybershield.WorkerServer 127.0.0.1 5101
```

```powershell
java -cp out cybershield.WorkerServer 127.0.0.1 5102
```

```powershell
java -cp out cybershield.WorkerServer 127.0.0.1 5103
```

After all workers display their waiting messages, run the coordinator
in a fourth terminal:

```powershell
java -cp out cybershield.MultiWorkerCoordinator 127.0.0.1 5101 127.0.0.1 5102 127.0.0.1 5103
$LASTEXITCODE
```

## Observed Successful Results

The run used 100 computers and 99 simulation steps per scenario.

| Scenario | Endpoint | Local total | Worker total | Match |
|---|---|---:|---:|---|
| No defence | 127.0.0.1:5101 | 100 | 100 | YES |
| Isolate Computer 1 | 127.0.0.1:5102 | 1 | 1 | YES |
| Protect Computer 51 | 127.0.0.1:5103 | 50 | 50 | YES |

All three worker totals matched local execution.
The observed successful-run exit code was 0.

## Duplicate Endpoint Check

Run without starting any workers:

```powershell
java -cp out cybershield.MultiWorkerCoordinator 127.0.0.1 5101 127.0.0.1 5101 127.0.0.1 5103
$LASTEXITCODE
```

Observed rejection message:

```text
Configuration error: Each worker must have a distinct endpoint.
```

The expected exit code is 2. Use the complete PowerShell variable
name $LASTEXITCODE immediately after the Java command to verify it.

## Scope

The coordinator starts three communication threads, each with its
own socket and result slot, and joins them before comparing results.

Each worker receives one independent simulation task. Each worker
must be restarted before another coordinator run.

The demonstrated endpoints use loopback addresses, so this execution
uses separate processes on one physical computer.

Supplying network addresses enables configuration for other computers,
but cross-computer execution has not yet been verified.

Endpoint configuration does not add automatic retry, worker discovery,
dynamic scheduling, or MPI. No speedup claim is made by this check.

## Related Documentation

- [Concurrent socket workers](socket-multiple-workers.md)
- [Worker and single-coordinator configuration](socket-configuration.md)
## Custom Endpoint Screenshot

![Three workers returning matching results through custom endpoints](screenshots/socket-custom-worker-endpoints.png)

Figure 1: The coordinator uses supplied endpoints on ports 5101,
5102, and 5103. Worker totals of 100, 1, and 50 match local
execution, and the coordinator exits with code 0.
All endpoints in this run are on the same computer.

## Duplicate Endpoint Screenshot

![Coordinator rejecting repeated worker endpoints with exit code 2](screenshots/socket-duplicate-endpoint-validation.png)

Figure 2: Workers 1 and 2 are assigned the same endpoint,
127.0.0.1:5101. The coordinator rejects this configuration
before dispatching tasks and exits with code 2.
