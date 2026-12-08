# MPJ Batch Simulation

## Configurable workload

The default is twelve scenarios on chains of 100 nodes for 99 steps. The
launcher also accepts a computer count (3 to 1000), step count (0 to 1000),
and task count (1 to 100) as `-ProgramArguments`. Task order cycles through
no defence, isolation, and protection. Ranks with zero tasks still join
the collectives. For example, this command assigns two tasks to five ranks.

```powershell
& ./scripts/run-mpj.ps1 -Program BatchSimulation -Ranks 5 -ProgramArguments @('3', '0', '2')
```

The launcher verifies the completion message for the requested task count.

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Sultan Majeed — variable task allocation using Scatterv and Gatherv,
with verification against local simulations and expected totals.

## Purpose

BatchSimulation distributes independent CyberShield simulations across a
selectable number of ranks.

The same tasks are executed regardless of rank count, allowing
correctness comparisons across different allocations.

The launcher accepts 1 to 12 ranks. Run with no application arguments for
the default workload, or pass the three workload values shown above.

## Workload

| Setting | Value |
|---|---|
| Simulation tasks | 12 |
| Computers per task | 100 |
| Steps per task | 99 |
| Topology | Chain |
| Initially compromised computer | Computer 1 |

Scenarios repeat in this order four times:

1. No defence: expected total 100.
2. Isolate Computer 1: expected total 1.
3. Protect Computer 51: expected total 50.

Each task constructs a fresh Network object.

## Task Allocation

Tasks are assigned in contiguous blocks by default. Pass `--round-robin` as
the fourth application argument to cycle through ranks in task order.

```powershell
& ./scripts/run-mpj.ps1 -Program BatchSimulation -Ranks 5 -ProgramArguments @('100', '99', '12', '--round-robin')
```

Both policies partition independent simulation tasks. Each task creates
its own full chain.

Each rank receives:

```text
base task count = task count / rank count
```

The first remainder ranks receive one extra task:

```text
remainder = task count % rank count
```

This balances task counts, but does not guarantee equal execution
time because scenarios can require different amounts of work.

Each rank executes its assigned tasks sequentially. Different ranks
can execute their blocks concurrently.

Rank 0 also executes its assigned tasks.

## Collective Communication

### Broadcast

Rank 0 broadcasts six integers:

```text
[status, computer count, step count, task count, round-robin flag, structured-output flag]
```

Unexpected application arguments cause rank 0 to broadcast a
rejection status. All ranks then skip task execution.

The rank-count check occurs before this broadcast. Unsupported
rank counts cause all ranks to proceed to finalization.

### Scatterv

Rank 0 creates zero-based IDs for the configured number of tasks.

Scatterv distributes different numbers of task IDs to different
ranks using task-count and displacement arrays.

Displacements identify positions in the integer buffer, not byte
offsets.

### Gatherv

Each task produces two integers:

```text
[task ID, compromised total]
```

The result count for each rank is twice its task count.
The result displacement is twice its task displacement.

Gatherv collects the pairs at rank 0 in their assigned buffer
positions.

Rank 0 verifies each result against its assigned slot and rejects missing,
duplicate, or unexpected task IDs. Output rows appear in workload order using
one-based task numbers.

### Reduce

Each rank adds its task totals and contributes one integer to `Reduce` with
`MPI.SUM`. Idle ranks contribute zero. Rank 0 checks the reduced sum against
the sum of independent sequential references. The sum covers independent
simulations and can count the same computer ID in several scenarios.

## Verification

After gathering all results, rank 0 runs a fresh local reference
simulation for every task.

A task passes when:

- Its returned task ID matches the expected ID.
- Its local reference total matches the expected total.
- Its gathered total matches the local reference total.

These checks verify final totals, not individual computer states
or intermediate simulation steps.

## Build

From the project directory in PowerShell:

```powershell
$env:MPJ_HOME = "D:\Tools\mpj-v0_44"
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\build-mpj.ps1
```

The observed build compiled 24 core Java sources and 5 MPJ sources.
Both compilation stages passed.

## Verified Run: Three Ranks

```powershell
java -jar "$env:MPJ_HOME\lib\starter.jar" -np 3 -dev multicore -cp "out\mpi;out" cybershieldmpi.BatchSimulation
```

Observed allocation:

| Rank | Tasks |
|---|---:|
| 0 | 4 |
| 1 | 4 |
| 2 | 4 |

All 12 tasks passed verification.

## Verified Run: Five Ranks

```powershell
java -jar "$env:MPJ_HOME\lib\starter.jar" -np 5 -dev multicore -cp "out\mpi;out" cybershieldmpi.BatchSimulation
```

Observed allocation:

| Rank | Tasks |
|---|---:|
| 0 | 3 |
| 1 | 3 |
| 2 | 2 |
| 3 | 2 |
| 4 | 2 |

All 12 tasks passed verification, including the uneven allocation.

## Completion Messages

The default batch now reports the reduced total:

```text
Compromised total across all tasks: 604

All 12 batch results match local and expected totals.
Collectives: Broadcast, Scatterv, Gatherv, Reduce.
Execution mode: local multicore; no speedup measured.
```

## Scope and Limitations

- The workload is fixed at 12 tasks.
- Computer count and step count are fixed in this version.
- Rank counts 3 and 5 have been verified here.
- Other supported rank counts have not yet been verified here.
- MPJ multicore mode executes ranks as threads within a local JVM.
- No cross-computer execution is demonstrated.
- Allocation is static, with no dynamic work queue.
- No performance measurements or speedup claims are included.
- Automatic retry and rank-failure recovery are not implemented.
- Unexpected rank failures may leave other ranks waiting.

## Related Documentation

- [MPJ setup](mpj-setup.md)
- [Collective simulation](mpj-collective-simulation.md)
- [Java and MPJ build script](mpj-build-script.md)
## Three-Rank Batch Screenshot

![Twelve CyberShield simulation tasks distributed across three MPJ ranks](screenshots/mpj-batch-three-ranks.png)

Figure 1: Each of three ranks receives four tasks. All 12 gathered
results match local simulations and expected totals. This verifies
equal task allocation in local multicore mode without measuring speedup.

## Five-Rank Batch Screenshot

![Twelve CyberShield tasks distributed unevenly across five MPJ ranks](screenshots/mpj-batch-five-ranks.png)

Figure 2: Five ranks receive 3, 3, 2, 2, and 2 tasks respectively.
All 12 gathered results match local simulations and expected totals.
This verifies uneven task allocation using Scatterv and Gatherv
in local multicore mode.

## Local MPJ regression

After building, run the bounded MPJ suite from Windows PowerShell 5.1.

```powershell
& ./scripts/test-mpj.ps1
```

The suite exercises rank validation, blocking and non-blocking point-to-point,
zero-step collective execution, uneven batches, idle ranks, and rejection of
invalid workloads. The default timeout is 30 seconds for each invocation.

Append `--structured` to the workload arguments to emit versioned batch rows
alongside the console table. The [application contract](distributed-application-contract.md)
documents the Java adapter and result structure.

The batch result parser can also be checked independently of the launcher.

```powershell
$classPath = "out\mpi;out;$env:MPJ_HOME\lib\mpj.jar"
javac -cp $classPath -d out\mpi tests/cybershieldmpi/BatchResultChecks.java
java -cp $classPath cybershieldmpi.BatchResultChecks
```
