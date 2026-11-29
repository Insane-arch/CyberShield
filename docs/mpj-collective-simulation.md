# MPJ Collective Simulation

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Sultan Majeed — collective communication and simulation result
verification using MPJ Express.

## Purpose

This demonstration uses three collective operations to distribute
CyberShield simulation work:

- Broadcast shares common simulation settings.
- Scatter assigns one scenario to each rank.
- Gather collects simulation results at rank 0.

Exactly three ranks participate. Rank 0 runs a simulation as well
as coordinating configuration and verification.

## Course Concepts

- Collective communication
- Broadcast
- Scatter
- Gather
- MPI integer datatype
- Task parallelism

## Simulation Settings

| Setting | Value |
|---|---|
| Topology | Chain |
| Computers per task | 100 |
| Steps per task | 99 |
| Initially compromised computer | Computer 1 |
| Number of ranks | 3 |
| Root rank | 0 |

## Rank Assignment

| Rank | Scenario ID | Scenario |
|---|---:|---|
| 0 | 0 | No defence |
| 1 | 1 | Isolate Computer 1 |
| 2 | 2 | Protect Computer 51 |

Every rank constructs its own network and runs ScenarioTask.

## Broadcast

Rank 0 initializes a two-integer configuration array:

```text
[100, 99]
```

The values represent computer count and simulation steps.

Every rank calls Bcast with root 0. After the call, each rank has
the same configuration values.

## Scatter

Rank 0 initializes the scenario assignment array:

```text
[0, 1, 2]
```

Every rank calls Scatter. The send count and receive count are
both one integer per rank.

Rank 0 receives scenario 0, rank 1 receives scenario 1, and rank 2
receives scenario 2.

## Simulation Execution

Each rank uses its received settings and assigned scenario to:

1. Create a fresh chain network.
2. Apply the scenario through NetworkFactory.
3. Run the configured simulation steps.
4. Obtain the final compromised-computer total.

The program reuses the existing CyberShield simulation classes.

## Gather

Each rank contributes two integers:

```text
[scenario ID, compromised total]
```

Every rank calls Gather with root 0 and a count of two integers
per rank.

Rank 0 receives six integers in rank order. The verified run
produced:

```text
[0, 100, 1, 1, 2, 50]
```

The pairs correspond to ranks 0, 1, and 2 respectively.
Result placement follows rank order, not completion order.

## Collective Call Order

All ranks call these operations in the same order:

1. Bcast
2. Scatter
3. Gather

The program does not require an additional Barrier for this
workflow. Collective calls should not generally be treated as
interchangeable with a Barrier.

## Compile

Run from the project directory in PowerShell:

```powershell
$env:MPJ_HOME = "D:\Tools\mpj-v0_44"

New-Item -ItemType Directory -Force -Path out\mpi | Out-Null

javac -d out src\cybershield\*.java
```

After the main Java sources compile successfully:

```powershell
javac -cp "$env:MPJ_HOME\lib\mpj.jar;out" -d out\mpi mpi-java\src\cybershieldmpi\CollectiveSimulation.java
```

## Run

```powershell
java -jar "$env:MPJ_HOME\lib\starter.jar" -np 3 -dev multicore -cp "out\mpi;out" cybershieldmpi.CollectiveSimulation
```

## Observed Results

| Rank | Scenario | Local | Gathered | Expected | Check |
|---|---|---:|---:|---:|---|
| 0 | No defence | 100 | 100 | 100 | PASS |
| 1 | Isolate Computer 1 | 1 | 1 | 1 | PASS |
| 2 | Protect Computer 51 | 50 | 50 | 50 | PASS |

Observed completion messages:

```text
All 3 gathered results match local and expected totals.
Rank 0 participates in simulation and result collection.
Execution mode: local multicore; no speedup measured.
```

## Verification

After gathering, rank 0 runs fresh local reference simulations.

For each rank, it checks that:

- The returned scenario identifier matches its assignment.
- The reference total matches the known expected total.
- The gathered total matches the reference total.

These checks verify final totals, not every computer's state or
every intermediate simulation step.

## Scope and Limitations

- This demonstration requires exactly three ranks.
- Settings and scenario assignments are fixed in the source.
- It uses MPJ Express 0.44 in local multicore mode.
- Ranks execute as threads within a local JVM on one computer.
- Cross-computer execution has not been verified.
- No performance measurements or speedup claims are made.
- Automatic retry and rank-failure recovery are not implemented.
- A rank failure before a required collective call may leave
  other ranks waiting.

## Related Documentation

- [MPJ setup](mpj-setup.md)
- [Point-to-point simulation](mpj-point-to-point.md)
- [Multi-rank point-to-point simulation](mpj-multi-rank.md)
## Collective Simulation Screenshot

![CyberShield simulation using MPJ broadcast scatter and gather](screenshots/mpj-collective-simulation.png)

Figure 1: Three ranks execute separate defence scenarios using
broadcast configuration, scattered assignments, and gathered results.
All gathered totals match local and expected values: 100, 1, and 50.
The demonstration uses local multicore mode without performance timing.
