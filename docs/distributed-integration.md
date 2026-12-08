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

## Worker contract

Launch Sultan’s `cybershield.WorkerServer` with optional bind address, port, read timeout in milliseconds, and maximum sessions. Defaults are `127.0.0.1 5000 10000 1`. Each accepted connection consumes a session slot. A TCP readiness probe consumes a slot, so use the worker readiness message or report status from an actual run.

A session starts with a signed 32-bit big-endian task count from 1 through 100. Each task supplies four integers in order, namely consecutive one-based task ID, size from 3 through 1000, steps from 0 through 1000, and defence ID from 0 through 2. Each reply returns the same task ID followed by the compromised count. The worker reports failed sessions separately and exits with code 1 if any sessions failed.

Hamza’s legacy `CoordinatorClient` and `WorkerServer` exchange a single task without the count prefix. Keep those existing entry points paired with each other. Select Sultan’s compiled worker classpath explicitly for the distributed dashboard.

## Timing scope

Local computation sums each matching sequential Java simulation after the chain has been constructed. Coordinator process time includes JVM startup, its local reference, dispatch, socket I/O and worker computation. Locally managed worker startup takes place before this measurement. MPI process time includes MPJ and rank startup, the collectives, computation and rank-zero verification. The timer ends when the child process exits.

The pinned collaborator programs expose aggregate task counts. Their outputs do not measure network transit, MPI messaging, or per-worker busy time. Those measurements remain unavailable for this interface. Subtracting sequential compute time from process wall time would combine startup, reference computation, execution and communication in one number.

## Dashboard setup

1. Build Sultan’s sources from the pinned revision in a separate directory. For Java and MPI together, set `MPJ_HOME` and run `./scripts/build-mpj.ps1` from that directory. The build produces core classes in `out` and MPI classes in `out/mpi`.
2. Open **Distributed** in the Hamza application and enter the absolute path to Sultan’s `out` directory.
3. For a local TCP check, retain the three default loopback hosts, select **Launch three local loopback workers for this run**, and select **Run distributed comparison**. If a default port is in use, enter three available ports. The verified table should show 100, 1, and 50 compromised nodes.
4. For existing lab workers, enter the three endpoints supplied by whoever started the workers and clear the local worker checkbox. Ensure each worker has a session available. The two-laptop check is milestone 422 and remains the user’s responsibility.
5. For MPI, launch the application from an environment with `MPJ_HOME` set, select 1–12 ranks, and choose **Run local MPI batch**. The table should show 12 verified tasks distributed across the selected ranks.

Use **Run output** for process diagnostics and **Performance** for the latest verified timing and task distribution. Each run uses a chain of 100 computers and 99 steps. The coordinator schedules three scenarios and MPI schedules 12 scenarios. Compare each with its own matched local reference.

## Reproducible local verification

After compiling the Hamza Java sources into an isolated class directory, run the integration checks with Sultan’s compiled output directory. Add `--mpi` when the MPJ dependencies are installed.

```powershell
java -cp $classes cybershield.DistributedIntegrationChecks $collaboratorClasses
java -cp $classes cybershield.DistributedIntegrationChecks $collaboratorClasses --mpi
```

The tested collaborator snapshot produced matching TCP results in repeat loopback runs. MPJ Express 0.44 verified all 12 tasks at 1, 3, 5, and 12 ranks on one laptop.
