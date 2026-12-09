# Local MPI graph performance

The December 9, 2026 runs used one Windows machine with an Intel Core
i7-8850H, 6 physical cores, 12 logical processors and 16,958,894,080 bytes
of reported physical memory. The runtime was Microsoft OpenJDK 25.0.4.1
and MPJ Express 0.44 in multicore mode. Every case discarded one warmup
launch and retained three measured launches. Each launch used a fresh
JVM and verified every graph state against the sequential simulator.

Run a case from the repository root after building MPI classes.

```powershell
java -cp out cybershield.GraphBenchmark out out/graph-r4.csv 4 96 50 0 NONBLOCKING 1 3
```

The arguments after the output path specify ranks, computers, steps,
scenario, exchange mode, warmups and trials. The CLI reports mean,
median, minimum, maximum and population standard deviation for each
duration. CSV export preserves existing files.

## Measured cases

All cases used 50 steps. Values are means in milliseconds. Each row links
to the individual trials and timings.

| Case | Ranks | Graph nodes | Sequential steps | Max rank propagation | MPI process | Raw trials |
| --- | ---: | ---: | ---: | ---: | ---: | --- |
| Strong, non-blocking | 1 | 96 | 5.696 | 1.343 | 470.000 | [CSV](results/mpi-graph-2026-12-09-strong-r1.csv) |
| Strong, non-blocking | 2 | 96 | 6.150 | 149.691 | 721.654 | [CSV](results/mpi-graph-2026-12-09-strong-r2.csv) |
| Strong, non-blocking | 4 | 96 | 9.351 | 493.941 | 1,116.833 | [CSV](results/mpi-graph-2026-12-09-strong-r4.csv) |
| Weak, non-blocking | 1 | 24 | 1.235 | 1.002 | 500.998 | [CSV](results/mpi-graph-2026-12-09-weak-r1.csv) |
| Weak, non-blocking | 2 | 48 | 3.596 | 151.948 | 759.032 | [CSV](results/mpi-graph-2026-12-09-weak-r2.csv) |
| Uneven, non-blocking | 3 | 97 | 6.083 | 254.438 | 802.931 | [CSV](results/mpi-graph-2026-12-09-uneven-r3.csv) |
| Strong, blocking | 4 | 96 | 6.320 | 511.061 | 1,183.270 | [CSV](results/mpi-graph-2026-12-09-blocking-r4.csv) |
| Strong, collective | 4 | 96 | 6.317 | 1,005.864 | 1,647.246 | [CSV](results/mpi-graph-2026-12-09-collective-r4.csv) |
| Protection, non-blocking | 4 | 96 | 7.515 | 562.061 | 1,235.602 | [CSV](results/mpi-graph-2026-12-09-protected-r4.csv) |

Strong scaling keeps the 96-node chain fixed. The weak sweep uses one,
two and four ranks at 24 nodes per rank, with the four-rank strong case
also supplying the last weak-scaling point. Partition size alone does not
keep communication constant. The weak sweep adds one and then three
boundary edges. All ranks owned work in the nine benchmark cases. The
uneven case assigned 33, 32 and 32 nodes and created two boundaries.
Protection reduced the verified compromised total from 51 to 48 in the
equivalent four-rank cases.

## Timing and communication

Sequential time covers the reference simulator's steps. MPI propagation
uses the slowest measured rank and includes local computation and MPI
calls during those steps. Process time also includes launcher startup,
setup, gathering, comparison and shutdown. Per-rank computation measures
the local state updates. Exchange measures wall time around the MPI
calls and some local message preparation. Optional convergence time
measures the separate all-reduce. Timings include instrumentation overhead.

At four ranks with no defence, mean maximum per-rank exchange time was
493.324 ms for non-blocking, 510.557 ms for blocking and 1,005.249 ms for
collective. Mean maximum per-rank computation was at most 0.422 ms
across those cases. Each neighbour-mode run sent 300 application
payloads of eight bytes across three boundaries and 50 steps. The
collective supplied 200 twelve-byte rank contributions. That count
describes application data. The MPJ runtime controls underlying messages
and wire traffic. The sample covers time spent in exchange calls and
does not establish actual overlap.

Speedup divides the mean sequential step time by mean maximum-rank
propagation. Efficiency divides that ratio by rank count. At four
non-blocking ranks, speedup was 0.01893 and efficiency 0.00473.
The one-rank step interval benefits from the compact MPI graph state
representation and excludes process launch. With all launch costs included,
every MPI case took substantially longer than its sequential reference.

With a hypothetical serial fraction of 10%, Amdahl's formula predicts
3.077× for four ranks under its no-added-overhead assumptions. The measured
case took about 53 times the sequential step time. Its Karp–Flatt value
of 70.10 reflects the strong overhead in this workload. Values above one
should be read as evidence of slowdown in this model. The implementation
omits Karp–Flatt for one rank, zero time ratios and non-finite inputs.

## Cost of verifying intermediate graph states

On the same local Windows and MPJ Express 0.44 environment, three ranks
ran a 49-computer chain for 24 steps with no defence and non-blocking
exchange. Both modes verified the final 25 compromised computers.
Step verification also compared all 25 snapshots from step 0 through
step 24. Each mode used one discarded warmup and four measured fresh JVM
launches. The order alternated between pairs.

```powershell
& ./scripts/run-mpj.ps1 -Program GraphSimulation -Ranks 3 -ProgramArguments @(49,24,0,'nonblocking')
& ./scripts/run-mpj.ps1 -Program GraphSimulation -Ranks 3 -ProgramArguments @(49,24,0,'nonblocking','--verify-steps')
```

Mean maximum-rank propagation rose from 143.693 ms to 269.829 ms with
step verification. Mean command wall time rose from 733.555 ms to 866.302
ms. The propagation interval includes snapshots, MPI collection and
verification when enabled. The command duration also includes launching
the JVM and capturing output. The 126.136 ms propagation difference is
specific to this run and workload. [Raw measurements](results/mpi-step-verification-2026-12-09.csv)

### Non-blocking interior ordering control

The default non-blocking strategy computes the interior between posting
requests and waiting for their completion. The experimental
`--wait-before-compute` flag reverses that order on each rank while
keeping the same requests, payload and state updates.

```powershell
& ./scripts/run-mpj.ps1 -Program GraphSimulation -Ranks 4 -ProgramArguments @(401,30,0,'nonblocking','--wait-before-compute')
```

All eight measured runs verified 31 compromised computers after 30
steps. The four-rank cases alternated order after one warmup pair.
Mean maximum-rank propagation was 329.029 ms with interior computation
before the wait and 294.749 ms with computation after the wait. Mean
maximum per-rank wait time was 226.122 ms and 200.292 ms respectively.
These intervals include MPJ calls and synchronization. The local
runtime exposes no independent transport progress measurement, so the
experiment establishes a timing comparison for these orderings.
[Raw trials](results/mpi-interior-order-2026-12-09.csv)

### Rank utilization and transport accounting

The CSV column `application_payload_bytes` sums logical integer payloads at the MPI API boundary. It includes each rank's contribution to `Allgather` once per step, or each boundary message sent in point-to-point modes. The `runtime_transport_bytes` column is blank on MPJ multicore because this adapter has no measured transport byte counter. MPI call counts do not include internal collective messages, headers, copies, or runtime traffic.

Per-rank computation fraction divides time inside the graph computation by that rank's propagation time. Overall computation occupancy divides summed computation time by rank count times maximum rank propagation time. Empty timing denominators leave the associated fields blank. Active partition fraction counts nonempty partitions and divides by rank count. These fractions describe application phases and data distribution. They do not sample operating-system CPU use.

### Controlled boundary cost

`BoundaryCostExperiment` held the four-rank communicator, 96-node chain, 30 steps, and non-blocking exchange fixed. It assigned ownership to one, two, or four ranks, yielding zero, one, or three boundary edges. Each arrangement had one discarded warmup and three measured launches. Every launch checked the full final state and the number of boundary calls.

The mean maximum rank exchange time was 0 ms with no boundary, 217.025 ms with one, and 511.176 ms with three. The maximum rank time includes posting, waiting, and synchronization effects of local MPJ execution. Changing owner count also changes the amount of computation assigned to each owner rank. The measurements cover this chain and local runtime and give no per-edge network latency estimate. [Raw trials](results/mpi-boundary-cost-2026-12-09.csv)
### Modeled and measured speedup

The benchmark reports observed speedup as mean sequential time divided by mean maximum rank propagation time. Amdahl's model uses `1 / (s + (1-s)/p)` for rank count `p` and the assumed serial fraction `s`. Set `-Dcybershield.amdahlSerialFraction` before the main class to change the default assumption of 0.10. Karp–Flatt uses `(1/S - 1/p) / (1 - 1/p)` for measured speedup `S`. Slowdowns can produce values above one, and speedups above `p` can produce negative values. The effective fraction includes overhead and can be unavailable when `p` is one or `S` is invalid.

### Matched blocking and non-blocking workload

The local multicore build from `a072881` ran a 49-computer chain for 30 steps on three ranks, with scenario 0 and convergence disabled. Each mode used one discarded warmup and three measured fresh processes. Every measured run matched the sequential reference and finished with 31 compromised computers.

| Exchange | Mean maximum rank propagation | Mean process duration | Observed speedup | Karp–Flatt |
|---|---:|---:|---:|---:|
| Blocking | 261.858 ms | 1,176.481 ms | 0.009109× | 164.178869 |
| Non-blocking | 288.452 ms | 1,404.619 ms | 0.016692× | 89.361732 |

The blocking launches had the lower propagation mean. Sequential reference time also varied between the groups, so the resulting speedup ratios use different measured baselines. Both modes took longer than the reference on this small workload. These six trials support a local comparison and leave runtime overlap, multi-machine scaling, and wire traffic unmeasured. [Blocking trials](results/mpi-matched-blocking-2026-12-09.csv) [Non-blocking trials](results/mpi-matched-nonblocking-2026-12-09.csv)
### Arbitrary graph exchange on December 9, 2026

The local MPJ multicore comparison used a 17 by 17 grid, four ranks, round-robin ownership, and 20 synchronous steps. Each strategy discarded one warmup and retained three fresh JVM runs. All runs verified the final state node by node against the sequential reference and reported 211 compromised vertices. Per-step diagnostics were disabled for measurement.

| Strategy | Mean maximum rank loop time | Logical 32-bit words submitted |
| --- | ---: | ---: |
| Collective | 244.426 ms | 23,120 |
| Blocking | 344.094 ms | 11,680 |
| Nonblocking | 346.859 ms | 11,680 |
| Compact | 354.755 ms | 640 |
| Delta | 391.686 ms | 1,130 |

Maximum rank loop time includes propagation and its exchange calls. It excludes process startup, final reconstruction, and final reference verification. Logical words include sparse message step headers and collective application contributions. This local run showed reduced logical payload and higher loop time for the sparse modes. The measurement provides no wire byte or runtime overlap estimate. [Raw trials](results/arbitrary-mpi-exchange-2026-12-09.csv)
