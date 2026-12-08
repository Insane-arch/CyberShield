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
