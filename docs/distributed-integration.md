# CyberShield distributed integration

Sultan’s implementation is represented in this checkout by the read-only `origin/sultan-distributed-mpi` reference at `1c7ad8a72b897785cbc7008948a6bb75a8714a4a`. The integration uses Sultan’s worker and MPI implementations as separately built executables. Hamza’s dashboard configures, launches or connects to them and presents the results.

## Architecture

| Execution path | Work unit | Result available to the dashboard |
| --- | --- | --- |
| TCP coordinator and workers | Independent synthetic chain scenarios assigned to configured worker endpoints | Compromised count per task |
| MPJ Express batch simulation | Independent synthetic chain scenarios assigned to MPI ranks by the launcher and Java batch implementation | Compromised counts with rank-level batch results |
| Local Java simulation | The same supported chain workload and initial state | Independent correctness reference |

The TCP coordinator dispatches whole scenarios. Each worker constructs and simulates its own chain. MPI has separate build and launch scripts under Sultan’s `scripts` directory and separate Java sources under `mpi-java/src/cybershieldmpi`. TCP and MPI each operate on the in-memory synthetic network model.

Build the collaborator implementations from the recorded branch revision or a later revision verified against these contracts. Physical LAN integration belongs to the user under milestone 422.

## Coordinator contract

Sultan’s `cybershield.MultiWorkerCoordinator` accepts exactly three distinct host and port pairs. With no arguments it uses loopback ports 5001 through 5003. Its `cybershield.connectTimeoutMs` and `cybershield.readTimeoutMs` Java properties accept positive millisecond values and default to 5000 and 10000. The dashboard can pass explicit endpoints and read the coordinator as a child process.

The fixed demo runs 100 nodes for 99 steps and dispatches one scenario to each worker concurrently. The local reference counts for defence IDs 0, 1, and 2 are 100, 1, and 50. The final table reports the scenario, endpoint, local count, worker count, and match status. Configuration failures exit with code 2. Execution failures and mismatches exit nonzero. The coordinator has no variable workload arguments or per-task timing fields, so the dashboard can time the whole process and mark unavailable measurements in its results.
