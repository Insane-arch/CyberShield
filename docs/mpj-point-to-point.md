# MPJ Point-to-Point Simulation

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Sultan Majeed — MPJ task transmission, worker execution, and
result verification.

## Purpose

This program sends one CyberShield simulation task from rank 0
to rank 1 using MPJ messages.

Rank 1 runs the simulation and returns its compromised-computer
total. Rank 0 compares this result with a fresh local simulation
and the known expected total.

## Course Concepts

- Message-passing programming
- Rank identification
- Point-to-point communication
- MPI integer datatype
- Message tags
- Blocking Send and Recv operations

## Rank Responsibilities

| Rank | Responsibility |
|---|---|
| 0 | Send task, receive result, and verify totals |
| 1 | Receive task, run simulation, and return result |

Exactly two ranks are required.

If a different rank count is supplied, rank 0 prints a usage
message and all ranks proceed to finalization without exchanging
simulation messages.

## Simulation Configuration

| Setting | Value |
|---|---|
| Topology | Chain |
| Computers | 100 |
| Steps | 99 |
| Initially compromised | Computer 1 |
| Protected computer | Computer 51 |
| Expected compromised total | 50 |

Protection blocks compromise from reaching Computer 51.
Computers 1 through 50 become compromised.

## Task Message

Rank 0 sends four integers to rank 1 using MPI.INT and tag 100.

| Array position | Meaning | Value |
|---|---|---:|
| 0 | Task ID | 1 |
| 1 | Computer count | 100 |
| 2 | Simulation steps | 99 |
| 3 | Scenario identifier | 2 |

Scenario 2 is NetworkFactory.PROTECTION.

## Result Message

Rank 1 returns two integers to rank 0 using MPI.INT and tag 200.

| Array position | Meaning | Observed value |
|---|---|---:|
| 0 | Task ID | 1 |
| 1 | Compromised total | 50 |

The receive calls specify the expected sender and message tag.
Separate tags distinguish task messages from result messages.

## Execution Flow

1. Both ranks initialize MPJ and check the rank count.
2. Rank 0 sends the task while rank 1 receives it.
3. Rank 1 constructs a fresh network and runs ScenarioTask.
4. Rank 1 sends the result while rank 0 receives it.
5. Rank 0 validates the returned task ID and result range.
6. Rank 0 runs a fresh local simulation.
7. Rank 0 compares both totals with the expected value of 50.
8. Both ranks call MPI.Finalize.

The program reuses CyberShield's NetworkFactory and ScenarioTask
classes rather than introducing a separate propagation algorithm.

## Compile

Run from the project directory in PowerShell:

```powershell
$env:MPJ_HOME = "D:\Tools\mpj-v0_44"

New-Item -ItemType Directory -Force -Path out\mpi | Out-Null

javac -d out src\cybershield\*.java
```

After the main sources compile successfully:

```powershell
javac -cp "$env:MPJ_HOME\lib\mpj.jar;out" -d out\mpi mpi-java\src\cybershieldmpi\PointToPointDemo.java
```

## Run

```powershell
java -jar "$env:MPJ_HOME\lib\starter.jar" -np 2 -dev multicore -cp "out\mpi;out" cybershieldmpi.PointToPointDemo
```

The application classpath contains both the compiled MPJ program
and the existing CyberShield classes.

## Observed Results

```text
Returned task ID: 1
Local total: 50
Worker total: 50
PASS: Worker result matches local and expected totals.
```

The task ID matched, and the worker total matched both the local
simulation and the expected total.

## Scope and Limitations

- This demonstration exchanges one fixed task between two ranks.
- It uses MPJ Express 0.44 in local multicore mode.
- Ranks run as threads within a local JVM, not on separate computers.
- Each simulation constructs its own Network object.
- Verification compares final totals, not every computer's state.
- No performance measurements are collected.
- No automatic retry, timeout, or worker-failure recovery is implemented.
- A failure before a matching communication call can leave another
  rank waiting; try/finally is not distributed fault recovery.

## Related Documentation

- [MPJ setup and rank demonstration](mpj-setup.md)
## Point-to-Point Execution Screenshot

![MPJ worker result matching the local CyberShield simulation](screenshots/mpj-point-to-point-simulation.png)

Figure 1: Rank 0 receives task 1's result from rank 1.
The worker and local simulations both report 50 compromised
computers, matching the expected total in local multicore mode.
## Non-blocking execution

The default run uses `Send` and `Recv`. Pass `--non-blocking` to post an
`Irecv` for the result and an `Isend` for the task. The coordinator computes
the local reference while those requests are outstanding and waits for both
before reading the result. The worker waits for the receive before computing
and for the send before finalizing. Both modes verify the task ID and expected
result of 50 compromised computers.

```powershell
& ./scripts/run-mpj.ps1 -Program PointToPointDemo -Ranks 2 -ProgramArguments @('--non-blocking')
```
