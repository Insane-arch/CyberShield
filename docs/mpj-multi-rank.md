# MPJ Multi-Rank CyberShield Simulation

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Sultan Majeed — task distribution across MPJ worker ranks and
verification of returned simulation totals.

## Purpose

The program assigns three independent CyberShield scenarios to
three worker ranks.

Rank 0 coordinates task distribution, collects results, and compares
them with fresh local simulations and known expected totals.

## Course Concepts

- Task parallelism
- Rank identification
- Point-to-point message passing
- Integer messages using MPI.INT
- Message tags
- Blocking Send and Recv operations

## Rank Assignment

Exactly four ranks are required.

| Rank | Responsibility |
|---|---|
| 0 | Coordinator and result verification |
| 1 | No-defence simulation |
| 2 | Source-isolation simulation |
| 3 | Middle-computer protection simulation |

Each worker creates its own Network object and runs ScenarioTask.
Workers do not jointly update one simulation network.

## Simulation Settings

| Setting | Value |
|---|---|
| Topology | Chain |
| Computers per task | 100 |
| Steps per task | 99 |
| Initially compromised computer | Computer 1 |
| Isolation target | Computer 1 |
| Protection target | Computer 51 |

## Task Messages

Rank 0 sends a four-integer array to each worker using tag 100.

| Array index | Meaning |
|---|---|
| 0 | Task ID |
| 1 | Computer count |
| 2 | Step count |
| 3 | Scenario identifier |

The task ID equals the assigned worker rank.

| Destination rank | Task payload |
|---|---|
| 1 | [1, 100, 99, 0] |
| 2 | [2, 100, 99, 1] |
| 3 | [3, 100, 99, 2] |

Scenario identifiers come from NetworkFactory.

## Result Messages

Each worker returns a two-integer array to rank 0 using tag 200.

| Array index | Meaning |
|---|---|
| 0 | Task ID |
| 1 | Compromised-computer total |

All task and result messages use MPI.INT.

## Execution Order

1. Every rank initializes MPJ and checks the rank count.
2. Rank 0 sends one task to each worker.
3. Each worker receives its task and runs its simulation.
4. Each worker sends its result to rank 0.
5. Rank 0 receives results in worker-rank order.
6. After collecting all results, rank 0 runs local reference simulations.
7. Rank 0 verifies task IDs, result ranges, and totals.
8. Every rank calls MPI.Finalize.

Rank 0 dispatches all tasks before receiving any results.
Worker computation can overlap, but this program does not measure
execution overlap or speedup.

Results are collected using point-to-point Recv calls.
This implementation does not use the MPI Gather collective.

## Compile

Run in PowerShell from the project directory:

```powershell
$env:MPJ_HOME = "D:\Tools\mpj-v0_44"

New-Item -ItemType Directory -Force -Path out\mpi | Out-Null

javac -d out src\cybershield\*.java
```

After the main sources compile successfully:

```powershell
javac -cp "$env:MPJ_HOME\lib\mpj.jar;out" -d out\mpi mpi-java\src\cybershieldmpi\MultiRankSimulation.java
```

## Run

```powershell
java -jar "$env:MPJ_HOME\lib\starter.jar" -np 4 -dev multicore -cp "out\mpi;out" cybershieldmpi.MultiRankSimulation
```

## Observed Results

| Scenario | Worker rank | Local | Worker | Expected | Check |
|---|---:|---:|---:|---:|---|
| No defence | 1 | 100 | 100 | 100 | PASS |
| Isolate Computer 1 | 2 | 1 | 1 | 1 | PASS |
| Protect Computer 51 | 3 | 50 | 50 | 50 | PASS |

Observed completion message:

```text
All 3 MPJ worker results match local and expected totals.
Execution mode: local multicore; no speedup measured.
```

## Verification Rules

A scenario passes when:

- The returned task ID matches the assigned task.
- The worker total is between zero and the computer count.
- The local total matches the known expected total.
- The worker total matches the local total.

Verification checks final totals, not individual computer states
or intermediate simulation steps.

## Scope and Limitations

- Execution was verified with MPJ Express 0.44 in local multicore mode.
- Ranks execute as threads within a local JVM on one computer.
- This is not yet a cross-computer execution demonstration.
- Exactly three fixed simulation tasks are distributed.
- Worker assignments are fixed.
- No automatic retry or worker-failure recovery is implemented.
- A worker failure before sending its result may leave rank 0 waiting.
- The program collects no performance measurements.

## Related Documentation

- [MPJ setup](mpj-setup.md)
- [Two-rank task exchange](mpj-point-to-point.md)
## Multi-Rank Execution Screenshot

![Three MPJ worker ranks returning verified CyberShield results](screenshots/mpj-multi-rank-simulation.png)

Figure 1: Worker ranks 1, 2, and 3 return compromised totals
of 100, 1, and 50. Rank 0 confirms that all results match
local simulations and expected totals. Execution uses local
multicore mode; no speedup is measured.
