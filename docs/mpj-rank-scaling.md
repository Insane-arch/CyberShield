# MPJ Rank Scaling Results

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Sultan Majeed — rank-count experiments and performance analysis.

## Purpose

Compare the observed performance of the same simulation batch using
one, three, and five MPJ ranks.

## Common Configuration

- Twelve chain-network simulation tasks.
- Five hundred computers per task.
- Four hundred and ninety-nine steps per task.
- Four tasks each for no defence, isolation, and protection.
- Three warm-up pairs and six measured pairs per session.
- Alternating sequential and MPJ execution order.
- Java 25.0.4.1.
- Twelve available JVM processors.
- MPJ Express local multicore execution on one computer.

Each task receives a fresh network.

The timing methodology is described in
[MPJ Batch Performance Benchmark](mpj-batch-benchmark.md).

## Summary

| Ranks | Task allocation | Sequential average (ms) | MPJ average (ms) | Speedup | Efficiency |
| --- | --- | ---: | ---: | ---: | ---: |
| 1 | 12 | 345.143 | 349.109 | 0.99x | 98.86% |
| 3 | 4, 4, 4 | 357.517 | 155.041 | 2.31x | 76.86% |
| 5 | 3, 3, 2, 2, 2 | 339.933 | 98.360 | 3.46x | 69.12% |

Each speedup uses the sequential average from its own session.
Efficiency is speedup divided by the number of ranks, expressed
as a percentage. It is not CPU utilization.

## One-Rank Measurements

| Run | First mode | Sequential (ms) | MPJ (ms) |
| --- | --- | ---: | ---: |
| 1 | MPJ | 336.619 | 355.044 |
| 2 | Sequential | 340.608 | 342.042 |
| 3 | MPJ | 347.514 | 350.551 |
| 4 | Sequential | 341.273 | 346.930 |
| 5 | MPJ | 352.978 | 350.512 |
| 6 | Sequential | 351.863 | 349.575 |

All twelve task totals passed verification in every warm-up and
measured mode. Process exit code: 0.

## Five-Rank Measurements

| Run | First mode | Sequential (ms) | MPJ (ms) |
| --- | --- | ---: | ---: |
| 1 | MPJ | 339.785 | 101.434 |
| 2 | Sequential | 335.645 | 95.318 |
| 3 | MPJ | 340.183 | 100.922 |
| 4 | Sequential | 341.532 | 90.774 |
| 5 | MPJ | 340.325 | 112.129 |
| 6 | Sequential | 342.129 | 89.582 |

All twelve task totals passed verification in every warm-up and
measured mode. Process exit code: 0.

The three-rank measurements are recorded in the linked benchmark document.

## Interpretation

### One Rank

One rank executes all twelve tasks consecutively, so there is no
parallel execution between ranks.

MPJ averaged 349.109 ms compared with 345.143 ms for the sequential
baseline. The small difference includes runtime variation and
communication-path overhead; it does not isolate pure MPJ overhead.

### Three and Five Ranks

Five ranks produced the lowest observed MPJ average: 98.360 ms.

Its efficiency was lower than the three-rank result, but its absolute
execution time was also lower. Higher efficiency and shorter execution
time are different measures.

Possible scaling limits include communication, synchronization,
uneven task allocation, and different computation costs among scenarios.
These experiments do not isolate the contribution of each factor.

## Reproduction Commands

Run from the repository root in PowerShell:

```powershell
$env:MPJ_HOME = "D:\Tools\mpj-v0_44"

java -jar "$env:MPJ_HOME\lib\starter.jar" -np 1 -dev multicore -cp "out\mpi;out" cybershieldmpi.BatchSpeedupBenchmark

java -jar "$env:MPJ_HOME\lib\starter.jar" -np 3 -dev multicore -cp "out\mpi;out" cybershieldmpi.BatchSpeedupBenchmark

java -jar "$env:MPJ_HOME\lib\starter.jar" -np 5 -dev multicore -cp "out\mpi;out" cybershieldmpi.BatchSpeedupBenchmark
```

## Limitations

- Rank counts were tested in separate sessions.
- Each session contains only six measured pairs.
- System conditions and JVM behaviour may differ between sessions.
- Results do not establish an optimal rank count for every workload.
- No multi-computer performance was measured.
- Final totals and task IDs were verified, not every intermediate state.
- The measurements do not establish statistical significance.
## One-Rank Execution Screenshot

![MPJ batch benchmark using one local rank](screenshots/mpj-batch-benchmark-one-rank.png)

Figure 1: One rank executes all twelve tasks. All result checks pass.
Sequential execution averages 345.143 ms and MPJ execution averages
349.109 ms, giving 0.99x speedup and 98.86% efficiency.
The process exits with code 0.

## Five-Rank Execution Screenshot

![MPJ batch benchmark using five local ranks](screenshots/mpj-batch-benchmark-five-ranks.png)

Figure 2: Twelve tasks are allocated across five ranks as 3, 3, 2, 2,
and 2 tasks. All result checks pass. Sequential execution averages
339.933 ms and MPJ execution averages 98.360 ms, giving 3.46x speedup
and 69.12% efficiency. The process exits with code 0.
This run uses local multicore execution on one computer.
