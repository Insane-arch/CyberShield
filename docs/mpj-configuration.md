# Configurable MPJ Collective Simulation

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Sultan Majeed — command-line configuration, shared validation
decisions, and verification of configurable MPJ simulations.

## Purpose

CollectiveSimulation accepts a computer count and simulation
step count without requiring source-code changes.

The program continues to use three ranks, one per defence scenario.

## Arguments

```text
CollectiveSimulation [computers] [steps]
```

Supply both arguments or neither.

| Setting | Default | Allowed range |
|---|---:|---|
| Computers | 100 | 3 to 1000 |
| Steps | 99 | 0 to 1000 |
| Ranks | 3 | Exactly 3 |

Use --help alone to display usage information.

## Configuration Broadcast

The program uses the application arguments returned by MPI.Init.

Rank 0 parses the arguments and creates a three-integer array:

```text
[status, computers, steps]
```

Status values:

| Status | Meaning |
|---|---|
| 1 | Execute simulations |
| 0 | Display help and finish |
| -1 | Reject invalid arguments |

Every rank participates in Bcast before checking the status.

If the configuration is invalid, all ranks skip Scatter,
simulation execution, and Gather, then call MPI.Finalize.

This avoids a normal validation path where one rank exits while
other ranks wait for a collective operation it will never call.

Invalid configuration is reported through console messages.
The program does not explicitly set a nonzero exit code for it.

## Scenario Assignment

| Rank | Scenario |
|---|---|
| 0 | No defence |
| 1 | Isolate Computer 1 |
| 2 | Protect the middle computer |

Rank 0 also performs a simulation.

The protection target follows NetworkFactory's Java rule:

```text
protectedId = computers / 2 + 1
```

Division is integer division. For eight computers, the protected
computer is Computer 5.

## Expected Totals

Let N be the computer count, S the step count, and P the
protected computer ID.

| Scenario | Expected compromised total |
|---|---|
| No defence | min(N, S + 1) |
| Isolate Computer 1 | 1 |
| Protect Computer P | min(P - 1, S + 1) |

These formulas apply to this chain network, with Computer 1
initially compromised and propagation advancing at most one
connection per simulation step.

With zero steps, Computer 1 remains compromised in every scenario.

## Compile

Run from the project directory in PowerShell:

```powershell
$env:MPJ_HOME = "D:\Tools\mpj-v0_44"

New-Item -ItemType Directory -Force -Path out\mpi | Out-Null

javac -d out src\cybershield\*.java
```

After the main sources compile successfully:

```powershell
javac -cp "$env:MPJ_HOME\lib\mpj.jar;out" -d out\mpi mpi-java\src\cybershieldmpi\CollectiveSimulation.java
```

## Check 1: Eight Computers and Seven Steps

```powershell
java -jar "$env:MPJ_HOME\lib\starter.jar" -np 3 -dev multicore -cp "out\mpi;out" cybershieldmpi.CollectiveSimulation 8 7
```

Observed protection target: Computer 5.

| Scenario | Local | Gathered | Expected | Check |
|---|---:|---:|---:|---|
| No defence | 8 | 8 | 8 | PASS |
| Isolate Computer 1 | 1 | 1 | 1 | PASS |
| Protect Computer 5 | 4 | 4 | 4 | PASS |

## Check 2: Zero Steps

```powershell
java -jar "$env:MPJ_HOME\lib\starter.jar" -np 3 -dev multicore -cp "out\mpi;out" cybershieldmpi.CollectiveSimulation 8 0
```

| Scenario | Local | Gathered | Expected | Check |
|---|---:|---:|---:|---|
| No defence | 1 | 1 | 1 | PASS |
| Isolate Computer 1 | 1 | 1 | 1 | PASS |
| Protect Computer 5 | 1 | 1 | 1 | PASS |

The initial compromise is preserved without performing propagation
steps.

## Check 3: Invalid Computer Count

```powershell
java -jar "$env:MPJ_HOME\lib\starter.jar" -np 3 -dev multicore -cp "out\mpi;out" cybershieldmpi.CollectiveSimulation 2 7
```

Observed messages included:

```text
Configuration is outside the allowed range.
No simulation tasks were executed.
```

The launcher returned to the PowerShell prompt.

## Result Verification

After Gather completes, rank 0 checks:

- Each returned scenario ID matches its assignment.
- Each fresh local simulation matches the expected-total formula.
- Each gathered total matches the local simulation.

This verifies final compromised totals rather than individual
computer states or intermediate simulation steps.

## Scope and Limitations

- The topology remains a chain.
- Scenario assignment remains fixed.
- Exactly three ranks are required.
- Verification was performed in local multicore mode on one computer.
- No timing measurements or speedup claims are included.
- Broadcasting a validation decision does not provide recovery
  from unexpected rank failures.

## Related Documentation

- [Collective communication workflow](mpj-collective-simulation.md)
- [MPJ setup](mpj-setup.md)
## Eight-Computer Execution Screenshot

![Configurable MPJ simulation with eight computers and seven steps](screenshots/mpj-configuration-eight-computers.png)

Figure 1: With eight computers and seven steps, the protection
target is Computer 5. Gathered totals of 8, 1, and 4 match
the local simulations and expected values for all three scenarios.

## Zero-Step Execution Screenshot

![MPJ simulation preserving the initial compromise with zero steps](screenshots/mpj-configuration-zero-steps.png)

Figure 2: With eight computers and zero propagation steps,
all three scenarios return one compromised computer.
The gathered totals match local and expected values, confirming
that the initial compromise is preserved.

## Invalid-Size Execution Screenshot

![MPJ collective simulation rejecting a network size below the allowed minimum](screenshots/mpj-configuration-invalid-size.png)

Figure 3: A two-computer configuration is rejected because the
minimum supported size is three. Rank 0 broadcasts the rejection
decision, all ranks skip simulation work, and execution returns
to the PowerShell prompt.
