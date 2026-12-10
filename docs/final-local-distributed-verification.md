# Final Local Distributed Verification

**Developer:** Sultan Majeed (247187)

**Date:** December 10, 2026

**Tested revision:** 6b0b7e3

## Environment

- Intel Core i7-8850H
- 6 physical cores and 12 logical processors
- 15.79 GB available system memory capacity
- OpenJDK 25.0.4.1
- MPJ Express 0.44

## Compilation

| Component | Source files | Result |
|---|---:|---|
| Core Java | 57 | PASS |
| MPJ Java | 31 | PASS |

## Local TCP Verification

Three concurrent worker processes used loopback ports
5001, 5002 and 5003.

| Scenario | Sequential | Distributed |
|---|---:|---:|
| No defence | 100 | 100 |
| Isolation | 1 | 1 |
| Protection | 50 | 50 |

All three results matched. The coordinator exited with code 0.

![TCP verification](screenshots/final-local-multi-worker-verification.png)

## Local MPI Verification

- MPI ranks: 5
- Simulation tasks: 12
- Computers per task: 100
- Steps per task: 99
- Task allocation: 3, 3, 2, 2, 2
- Aggregate compromised count: 604
- Verified results: 12/12
- Exit code: 0

The collective operations included Broadcast, Scatterv,
Gatherv and Reduce.

![MPI verification](screenshots/final-local-mpi-batch-verification.png)

## Limitations

These tests used one physical laptop. Physical LAN
integration and multi-machine MPI verification remain
pending. No MPI speedup was measured in this run.

## Conclusion

The distributed TCP and local MPI backends compiled
and executed successfully with matching reference results.
