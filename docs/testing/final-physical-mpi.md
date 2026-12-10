# Physical MPI Integration Verification

Developer: Muhammad Hamza Naseer (247121)

Collaborator: Sultan Majeed (247187)

Date: December 10, 2026

## Cluster Environment

| Parameter | Hamza | Sultan |
|---|---|---|
| Hostname | Ghost | Hamza |
| IPv4 | 172.20.10.5 | 172.20.10.2 |
| MPI rank | 0 | 1 |
| Assigned tasks | 6 | 6 |

MPJ Express 0.44 was executed using the niodev
cluster configuration across two physical laptops.

## Rank Placement

Both ranks completed successfully on separate hosts.

![Physical rank placement](../screenshots/final-physical-mpi-rank-placement.png)

## Batch Simulation

| Parameter | Result |
|---|---|
| Computers per task | 100 |
| Steps per task | 99 |
| Simulation tasks | 12 |
| MPI ranks | 2 |
| Passed tasks | 12 |
| Failed tasks | 0 |
| Aggregate compromised count | 604 |
| Exit code | 0 |

All distributed results matched the local reference
and expected simulation totals.

The collective operations included Broadcast,
Scatterv, Gatherv and Reduce.

![Physical MPI batch](../screenshots/final-physical-mpi-batch-verification.png)

## Troubleshooting

Initial cluster attempts failed during MPI initialization.

Successful execution followed alignment of MPJ installation
paths, updated hotspot addresses, IPv4 configuration,
hostname mappings and scoped firewall rules.

The exact individual cause of the earlier failures was
not conclusively isolated.

## Known Limitation

The batch program currently prints a local multicore
execution label even when launched using niodev.

Physical execution was independently established by
launcher host messages and rank placement diagnostics.

No physical MPI speedup is claimed.

## Conclusion

Physical two-machine MPI batch execution was verified
successfully with 12 of 12 matching simulation results.
