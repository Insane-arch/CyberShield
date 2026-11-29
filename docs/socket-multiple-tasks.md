# Multiple Simulation Tasks over TCP

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Sultan Majeed — multiple-task socket communication and result verification.

## Purpose

The coordinator sends three independent simulation tasks to a worker
through one TCP connection.

The worker runs each task and returns its compromised-computer total.
The coordinator compares each returned total against a fresh local
execution.

## Course Concepts

- Distributed systems communication
- Client-server communication using sockets
- Message exchange
- Independent simulation tasks
- Result verification

## Execution Setup

| Setting | Value |
|---|---|
| Worker address | 127.0.0.1 |
| Worker port | 5000 |
| Computers per task | 100 |
| Simulation steps per task | 99 |
| Tasks | 3 |
| Network topology | Chain |
| Initially compromised computer | Computer 1 |

The coordinator and worker run in separate Java processes on the same
computer. The loopback address does not demonstrate communication
between two physical computers.

## Communication Protocol

Java DataInputStream and DataOutputStream exchange integer values.

The coordinator first sends the number of tasks.

For each task, it sends these four integers in order:

1. Task ID
2. Number of computers
3. Number of simulation steps
4. Scenario identifier

The worker returns two integers:

1. Task ID
2. Compromised-computer total

The coordinator waits for each response before sending the next task.
Both programs must use the same protocol and field order.

## Scenarios

| ID | Scenario | Expected compromised total |
|---|---|---:|
| 0 | No defence | 100 |
| 1 | Isolate Computer 1 | 1 |
| 2 | Protect Computer 51 | 50 |

Without defence, compromise spreads throughout the chain.

Isolating Computer 1 prevents the initial compromised computer from
spreading compromise.

Protecting Computer 51 blocks further propagation along the chain,
leaving Computers 1 through 50 compromised.

## Execution Steps

Run these commands in PowerShell from the project directory:

```powershell
New-Item -ItemType Directory -Force -Path out | Out-Null
javac -d out src\cybershield\*.java
## Worker Execution Screenshot

![Worker processing three simulation tasks over one TCP connection](screenshots/socket-multiple-tasks-worker.png)

Figure 1: The worker receives three tasks, returns compromised totals
of 100, 1, and 50, and exits after processing all declared tasks.

## Coordinator Execution Screenshot

![Coordinator comparing local and worker totals for three tasks](screenshots/socket-multiple-tasks-coordinator.png)

Figure 2: The coordinator confirms that worker totals of 100, 1,
and 50 match local executions for all three scenarios over one
TCP connection.
