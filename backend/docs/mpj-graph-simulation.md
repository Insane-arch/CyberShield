# Partitioned chain simulation with MPJ

`GraphSimulation` runs one synthetic chain across multiple MPI ranks. Each rank
owns a contiguous block of computers and stores its own simulation state.
Global computer IDs start at one. Ranks may be idle when the chain has fewer
computers than ranks.

```powershell
& ./scripts/build-mpj.ps1
& ./scripts/run-mpj.ps1 -Program GraphSimulation -Ranks 3 -ProgramArguments @('11','5','0')
```

The three arguments are computer count, step count and scenario ID. Scenario
IDs 0, 1 and 2 mean no defence, isolate the first computer, and protect the
midpoint computer. The example uses blocks of 4, 4 and 3 computers and reports
6 compromised computers. Each step uses boundary states from the preceding
state, so a newly compromised computer cannot propagate until the next step.
Rank 0 verifies every final state and the reduced count against the existing
sequential simulator.

The bounded MPJ suite checks a single rank, cross-boundary propagation, uneven
blocks, idle ranks, zero steps, isolation and protection. The independent
`BatchSimulation` command still runs separate full-chain scenarios on ranks.

## Boundary exchange

Pass `collective`, `blocking` or `nonblocking` as the fourth launcher
argument. The default collective mode exchanges each rank's edge state for
every step. Blocking mode uses matched send/receive operations with active
neighbours. Non-blocking mode posts receives first, then sends, computes the
local interior, and completes the requests before applying boundary updates.
The step number in each payload is checked before its state is consumed.

Add `--converge` after the exchange mode to stop at the first step with no
changes on any rank. The rank-wide decision uses an all-reduce. The final
state is still compared against the full requested sequential run.

Add `--verify-steps` to compare the complete graph at the initial state
and after each executed step. Rank zero gathers the partitions and checks
each computer against an independent sequential simulation. When a state
differs, the diagnostic identifies the step, global computer ID, owning
rank, expected state and observed state. All ranks receive the failure
decision. The mode works with `--converge` and adds one snapshot check
for each executed step plus the initial state check.

```powershell
& ./scripts/run-mpj.ps1 -Program GraphSimulation -Ranks 5 -ProgramArguments @('11','30','0','nonblocking','--converge')
```

The bounded launcher suite verified all exchange modes on this workload.
They converged at step 11. Both neighbour modes also passed with two idle ranks.

A local MPJ Express 0.44 multicore run used five ranks, 101 computers, 100
steps and no defence. The run rotated mode order and discarded one warmup
per mode. All twelve measured trials verified every state. Mean maximum-rank
propagation time was 5.070 s for collective, 2.053 s for blocking and 1.917 s
for non-blocking. This interval includes the step computation and exchange.
It excludes launcher startup, gathering the final state and verifying the
reference. These aggregate times do not establish how much computation
overlapped communication. See the [raw trials](results/mpi-boundary-exchange-2026-12-09.csv).

## Java integration

Create `MpjGraphExecution.Configuration` with the compiled classes, rank count,
workload, exchange mode, convergence flag and process deadline. Use
`MpjBatchExecution.Environment.discover` to find the installed MPJ runtime.
The graph adapter verifies the structured result and reports launch output
through a bounded callback queue on a separate delivery thread. The synchronous return contains a
run UUID, elapsed launch time and per-rank metrics. Independent MPJ tasks
continue to use the existing `MpjBatchExecution` entry point.

Use the `MpjGraphExecution.Configuration` constructor with
`verifySteps = true` to enable intermediate checks through Java. The
adapter confirms the snapshot count before returning it in
`Run.verifiedSnapshots()`. Existing constructors keep the final-state
verification behavior. The independently measured overhead is in the
[graph performance guide](mpi-graph-performance.md).

The graph launcher and Java adapter also support save-and-stop, periodic
snapshots, and restart in a new MPJ process. A resumed result gives the
absolute completed step and reports the starting step separately. See
[graph checkpoint commands and supported configurations](distributed-checkpoints.md#restarting-a-partitioned-mpi-graph).
## Arbitrary topology ownership and exchange

The arbitrary-graph partition API accepts one owner rank per vertex and
between 1 and 1024 ranks. More ranks than vertices can leave some ranks with
no assigned vertices. The local PowerShell launcher accepts 1 to 12 ranks.
The chain launcher and arbitrary-graph kernel have separate configuration
types.

The sparse plan groups boundary vertices by neighbouring rank. Multiple
cross-partition edges can share a boundary vertex, so each peer payload
includes each relevant vertex once. Ranks with no boundary peers still
participate in collective workload initialization and state reconstruction.

## Arbitrary graph containment

`./scripts/run-mpj.ps1 -Program GraphMpiSimulation -Ranks 4 -ProgramArguments @('grid','12x12','12','DELTA','--isolate-at=2:1,2:12','--verify-steps','--containment')`

The arbitrary graph command accepts a topology, its size or dimensions, step count, and one of `COLLECTIVE`, `BLOCKING`, `NONBLOCKING`, `COMPACT` or `DELTA`. For the binary tree topology the dimension is depth. For the clustered topology it is the number of vertices per cluster. The default compromised vertex is index zero.

Use `--seeds=`, `--protect=`, or `--isolate=` followed by comma-separated zero-based vertex indexes. Use `--isolate-at=` or `--protect-at=` followed by comma-separated `step:vertex` pairs. Scheduled defenses take effect before that one-based step propagates and remain in effect. An isolated vertex keeps its existing state and neither acquires nor transmits a compromise. A protected vertex rejects new compromises. `--scenario-seed=` generates reproducible disjoint initial sets in place of explicit initial selections. Scheduled options can accompany a seed. `--step-stats` reports the state after each completed step.

The four-rank 12 by 12 grid experiment verified all 12 steps of each scenario twice. The undefended grid reached 89 compromised vertices. Isolating the two first-wave vertices before step two reduced that total to 3. Protecting the fourth column reduced it to 35. Relative to the 88 new compromises in the matched undefended case, the reductions were 97.73% and 61.36%. [Raw trials](results/arbitrary-mpi-containment-2026-12-09.csv)
