# Sultan implementation prompt and worker deployment specification

**SULTAN · proposed work, not implemented by the desktop branch**

Work as Sultan Majeed (247187) in a separate verified development worktree and under your own authorized identity. Fetch first. Compare the integrated backend at `origin/sultan-release-hardening` (inspected at f5a7862) with `origin/sultan-distributed-mpi` (7d89ad1). Confirm the intended backend revision with the team before changing the protocol. Keep Hamza's desktop and the backend on separate classpaths.

## Desktop contract verified by Hamza

- The desktop uses the compiled backend directory, normally `backend/out`, as a child process classpath. The Java runtime must accept the backend bytecode. Test on the same supported JDK as both hosts. The desktop targets Java 21 and the collaborator build script targets 25.
- Run the following commands from the backend root or a package with a matching `out` directory. Use three terminals for these loopback workers. The last values are optional dedicated health ports. Each worker admits five task sessions.

```powershell
java -cp out cybershield.WorkerServer 127.0.0.1 5001 10000 5 6001
java -cp out cybershield.WorkerServer 127.0.0.1 5002 10000 5 6002
java -cp out cybershield.WorkerServer 127.0.0.1 5003 10000 5 6003
java -cp out cybershield.MultiWorkerCoordinator 127.0.0.1 5001 127.0.0.1 5002 127.0.0.1 5003
```

- Arguments are bind IPv4, task port, read timeout in ms, maximum sessions and optional health port. WorkerProtocol defines CSWP v1 (0x43535750), capability negotiation, task bounds and rejection handling. Keep task exchange inside the matching coordinator. Opening the task socket consumes a session. Health is separate. Write big-endian integers 0x4353484c and 1, then read the same pair and state 1 (ready) or 2 (busy). Health alone does not verify work or authenticate a peer.
- The integrated TCP comparison uses a 100-node chain and 99 steps. It parses one line per defence with endpoint, local count, worker count and YES. Counts must be 100 for no defence, 1 for source isolation and 50 for midpoint protection. Maintain the human-readable rows alongside optional structured diagnostics.
- MPJ Express requires MPJ_HOME with lib/starter.jar and lib/mpj.jar. Compile `cybershieldmpi.BatchSimulation` in out/mpi and core ScenarioTask in out. Launch starter.jar with -np 1–12, -dev multicore or niodev, -cp "out/mpi;out" and the batch class. Physical mode needs IPv4, -machinesfile and -wdir, running daemons and compatible matching paths. Preserve the 12 task rows with task ID, rank, defence, three numeric fields and PASS/FAIL. Verify counts and rank assignments against MpjExecutionService. The comparison workspace requires four repetitions for MPI. Custom graphs stay local to Java.
- Desktop verification commands from the project root are in [the release guide](obsidian.md). Retest the matching coordinator and both health replies using ClusterChecks after backend changes.

## Worker application and portable package acceptance

1. Build a small Swing launcher with the same graphite and warm white themes. Enumerate active local IPv4 adapters, require explicit selection of the bind address, validate distinct task and health ports and persist settings per user. Display observed worker state, PID, bounded output, port conflicts and last error. Validate runtime and machines files. Never silently open firewall ports.
2. Use ProcessBuilder argument lists and track only child processes created by the launcher. Wait for listener readiness, enforce bounded deadlines, handle partial launch failures, and stop owned children on request and shutdown. Report ambiguous task completion. Do not replay non-idempotent requests. Exercise repeated start/stop, stale addresses, exhausted sessions, malformed frames, disconnects, timeout and recovery.
3. Package a versioned ZIP with launcher, out/ classes and optional out/mpi, relative-path scripts Start-Worker.cmd, Check-Worker.ps1 and Verify-Loopback.ps1, example config with loopback defaults, setup guide and SHA-256 manifest. Resolve scripts relative to their directory. Keep mutable files in the user's local application data. Require an external compatible Java installation and optional user-provided MPJ unless redistribution permission and notices have been verified. Avoid saved LAN addresses and development paths.
4. Extract to a clean directory with spaces on a second laptop without a clone. Check the manifest, Java version, class availability, health and repeated loopback sessions. Record package revision and results. On an authorized shared network verify adapter selection, three workers, task aggregation, local and physical MPI, actual host/rank placement, cancellation, port reuse and IP change recovery. Capture logs from both hosts and check that owned processes exit.

**Pending** Worker desktop, portable ZIP, clean-machine deployment and all two-host tests require Sultan's implementation and physical verification. No such package or physical result is claimed here.
