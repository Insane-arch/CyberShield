# Sultan's manual integration handover

## Release hardening handover

The sultan-release-hardening branch is based on integrated release checkpoint
d5e3937. The [December 12 verification record](distributed-verification.md#december-12-2026-release-hardening-verification)
lists the observed backend build, full regression and desktop compatibility results.
Use the integrated backend/out output and build the desktop separately.

Physical TCP and MPI checks for this branch remain pending. Preserve the
[December 10 physical MPI evidence](../../docs/testing/final-physical-mpi.md)
as a record of the integrated baseline. Local measurements cover the verified
loopback and MPJ multicore runs. The
[process lifecycle notes](distributed-diagnostics.md#launch-output-and-process-lifecycle)
explain ownership limits for MPJ cleanup.

AI assistance was used to inspect the repository, implement changes, run
verification and draft the hardening documentation.

## Historical engineering checkpoint

The December 9 third plan is complete locally on `sultan-distributed-mpi`. The runtime and test source at `3861d539c32104a946ed3b724e8877376e9b18fa` passed a fresh isolated build and the full regression suite. Hamza's separate application snapshot `b42ca26b09570716b9fb4014869ea8738e674efa` passed its existing TCP and MPI integration paths against that build. The 90 local commits are ready for Sultan's manual push and the team's integration work. [Development checkpoint and commit ledger](sultan-development-progress.md#third-development-plan) [Verification record](distributed-verification.md#third-plan-verification-on-december-9-2026-pkt)

- For TCP, configure legacy or framed mode for the deployed workers, set the connection batch size and optional absolute session deadline, and resume an interrupted batch with the same ordered workload. An ambiguous task can be retried, so use independent tasks that tolerate replay. [Worker protocol](distributed-worker-protocol.md) [Checkpoint configuration](distributed-checkpoints.md)
- For a partitioned graph, use `--verify-steps` for step-level reference checks. Use `--checkpoint DIR INTERVAL` and `--resume DIR` for new-process recovery. Restart can use a different rank count and exchange mode on the same saved workload. `MpjGraphExecution.runWithRankProgress` exposes bounded typed lifecycle events. [MPI graph configuration](mpj-graph-simulation.md)
- Benchmark timing and application call counts describe the local MPJ workload. Runtime overlap, collective-internal traffic and wire bytes remain unmeasured. Physical rank placement and inter-host performance remain for the project members, along with physical LAN integration and final evidence. [Performance evidence](mpi-graph-performance.md)

## Earlier local checkpoint

Local engineering verification was completed on December 8, 2026 PKT. The
project members own the December 10 physical tests, final integration, evidence,
report, presentation, and submission.

## Revisions and responsibilities

| Role | Verified revision |
| --- | --- |
| Sultan's TCP and MPI backend, automation, and tests on `sultan-distributed-mpi` | `2011aa044d22d96535981c9ccd02bb2379e79837` |
| Sultan's local verification record on the same branch | `917c66e67d18f0c78748e046386da1f1ab67145d` |
| Hamza's Swing, CPU and CUDA branch `hamza-parallel-cuda` | `b42ca26b09570716b9fb4014869ea8738e674efa` |

At the pushed verification-record revision, Sultan's branch had 177 reachable
commits, 152 matching his author email. Across both recorded development tips
there were 649 unique reachable commits, including 25 shared ancestors once.
The engineering code was tested at the first listed revision. The later commits
record verification and handover.

Keep the two compiled class directories separate. Hamza's existing GUI consumes
Sultan's compiled worker, coordinator and MPJ programs as separate processes.
The [application contract](distributed-application-contract.md) maps the
configurable Java APIs to the GUI and explains process cancellation and timing.

## Build and validate both laptops

Use Windows PowerShell 5.1, Git and a compatible JDK on both laptops. Local
verification used Microsoft OpenJDK 25.0.4.1. Run from Sultan's checkout on each
computer that will run a worker or an MPJ rank. For TCP only, use the core build.

```powershell
java -version
javac -version
git rev-parse HEAD
& ./scripts/build-mpj.ps1 -CoreOnly
& ./scripts/test-distributed.ps1 -CoreOnly
```

Install the tested MPJ Express 0.44 release and set `MPJ_HOME` when using MPI.
It must contain `lib/mpj.jar` and `lib/starter.jar`, with a writable runtime
`logs` directory. Replace the example path below with the local installation.

```powershell
$env:MPJ_HOME = 'C:\MPJ\mpj-v0_44'
& ./scripts/build-mpj.ps1
& ./scripts/test-distributed.ps1
& ./scripts/run-mpj.ps1 -Program BatchSimulation -Ranks 5 -ProgramArguments @('100','99','12','--structured')
```

The local MPJ run uses 12 tasks across five ranks. Verify its completion line,
twelve task rows, and the reduced sum of 604. See the
[local verification record](distributed-verification.md).

## Two-laptop TCP procedure

In the integrated checkout, enter the backend directory on each laptop before
running the commands below. Its scripts and compiled classes are under
backend/scripts and backend/out, respectively. In the desktop application,
select the absolute backend/out path on the coordinator laptop.

1. Connect both laptops to the same authorized private network. Read the
   active LAN IPv4 addresses with `Get-NetIPConfiguration`. Enter each
   machine's actual LAN address in the commands below.
2. On Sultan's laptop, use administrative PowerShell for the inbound rule if
   the lab requires it. Limit the rule to the private profile, the local LAN
   address, Hamza's peer IP, and the two selected ports.

```powershell
$SultanIp = Read-Host 'Sultan laptop LAN IPv4 address'
$HamzaIp = Read-Host 'Hamza laptop LAN IPv4 address'
New-NetFirewallRule -Name 'CyberShield-Lab-TCP' -DisplayName 'CyberShield lab TCP' -Profile Private -Direction Inbound -Action Allow -Protocol TCP -LocalAddress $SultanIp -RemoteAddress $HamzaIp -LocalPort 5003,5103
```

3. On Sultan's laptop, start the remote worker. On Hamza's laptop, start the
   other two workers in separate terminals from the compiled backend directory.

```powershell
# Sultan laptop
$SultanIp = Read-Host 'Sultan laptop LAN IPv4 address'
& ./scripts/run-socket.ps1 -Mode Worker -BindAddress $SultanIp -Port 5003 -ReadTimeoutMs 10000 -MaxSessions 6 -HealthPort 5103

# Hamza laptop, first worker terminal
& ./scripts/run-socket.ps1 -Mode Worker -Port 5001 -ReadTimeoutMs 10000 -MaxSessions 6

# Hamza laptop, second worker terminal
& ./scripts/run-socket.ps1 -Mode Worker -Port 5002 -ReadTimeoutMs 10000 -MaxSessions 6
```

4. From Hamza's coordinator terminal, check the separate health endpoint before
   sending work. A generic TCP connectivity check belongs on the health port
   so worker simulation sessions remain available.

```powershell
$SultanIp = Read-Host 'Sultan laptop LAN IPv4 address'
Test-NetConnection -ComputerName $SultanIp -Port 5103
& ./scripts/run-socket.ps1 -Mode Coordinator -Endpoints @('127.0.0.1','5001','127.0.0.1','5002',$SultanIp,'5003') -ConnectTimeoutMs 5000 -ReadTimeoutMs 10000 -MaxRetries 1 -RetryDelayMs 250
```

5. Confirm exit code 0 and matching local/worker totals of 100, 1 and 50.
   The last scenario uses Sultan's laptop. Run again to confirm persistent
   session reuse. An accepted TCP retry consumes a session even if it fails.
6. In Hamza's Swing **Distributed** tab, select the absolute `backend/out` path,
   enter the same endpoints, and clear the option to launch local workers
   automatically. Run the comparison and confirm the same three rows.
7. Stop the owned worker consoles after the lab run. Remove the scoped rule
   when finished with the authorized session.

```powershell
Remove-NetFirewallRule -Name 'CyberShield-Lab-TCP'
```

### Start all three TCP workers on one host

On the authorized worker host, open the integrated backend directory.
Use the address of its approved adapter and choose a session budget for the
planned runs. Use 127.0.0.1 when the coordinator runs on the same host.

    & ./scripts/start-lan-workers.ps1 -BindAddress 127.0.0.1 -Sessions 1
    & ./scripts/check-lan-workers.ps1

The launcher waits for its Java processes to listen on ports 5001, 5002
and 5003. Record the three process IDs and log directory it prints. When
checking a running group, compare the reported listener IDs with that
launch record. Pass -ClassDirectory to the launcher when you compiled
the backend into an alternate output directory.

From a terminal with the same backend build, run the validator using the
authorized worker address. The validator compares all three results with
their sequential references.

    & ./scripts/test-lan-coordinator.ps1 -WorkerAddress 127.0.0.1

## Physical MPJ requirements

The verified MPJ mode is `multicore`. For a physical run, MPJ Express 0.44's
installed Windows guide documents the `niodev` cluster device, a machines file
and one daemon on each laptop. Use identical tested JDK/MPJ versions and identical
absolute working and class paths on both hosts. For the integrated checkout
example, use D:\CyberShield on both hosts and build its backend directory.
The working directory is the repository root and both core and MPI class
entries point under backend/out.

Confirm peer addresses and port policy on the authorized network before
launching daemons. The installed configuration used daemon TCP 40055,
port-manager TCP 40052, and launcher TCP 40002. The installed `niodev` source
selects rank ports from 25000 to 40000. Actual configuration and policy
determine which directions are needed. Limit any required rules to the Java
runtime, the paired peer IPs and the private lab profile. See
`%MPJ_HOME%\README-win.txt`, `doc/windowsguide.pdf`, and
`conf/mpjexpress.conf` on each laptop. The separate Microsoft MPI installation
would require the MPJ native binding and its own validation.

On each laptop, start an MPJ daemon using the installed Windows script. On the
launching laptop, create the two-entry machines file and run a rank smoke test
first. These cluster commands are for the manual session.

```powershell
& "$env:MPJ_HOME\bin\mpjdaemon.bat" -boot

# On the launching laptop
Set-Location D:\CyberShield
$SultanIp = Read-Host 'Sultan laptop LAN IPv4 address'
$HamzaIp = Read-Host 'Hamza laptop LAN IPv4 address'
@($SultanIp, $HamzaIp) | Set-Content -Encoding ASCII -LiteralPath .\machines
$starter = Join-Path $env:MPJ_HOME 'lib\starter.jar'
$classPath = 'D:\CyberShield\backend\out\mpi;D:\CyberShield\backend\out'
java -jar $starter -np 2 -dev niodev -machinesfile .\machines -wdir D:\CyberShield -cp $classPath cybershieldmpi.RankDemo
java -jar $starter -np 2 -dev niodev -machinesfile .\machines -wdir D:\CyberShield -cp $classPath cybershieldmpi.BatchSimulation 100 99 12 --structured

# On each laptop after the cluster check
& "$env:MPJ_HOME\bin\mpjdaemon.bat" -halt
```

Save the rank smoke-test output. Check that the two CS_MPI_RANK_HOST_V1
records list rank 0 and rank 1 with size 2. Match each host and IPv4 field
against the active addresses on the two laptops. Use the corresponding
daemon or process logs to confirm placement if a hostname is ambiguous.
For the batch, check 12 verified task rows and aggregate 604.
The [December 10 physical MPI record](../../docs/testing/final-physical-mpi.md)
shows the evidence captured during the integrated release. If cluster setup fails, record the error and keep the verified
local multicore path available for the demonstration.

### MPI hostname checks

If a machines-file entry or daemon log names a host, verify its resolution on
both authorized laptops. Run Resolve-DnsName with the host name and -Type A,
and compare its address with the active interface on that host. If the lab
uses a hosts-file mapping, confirm that both laptops agree on the current
name and address. Refresh the machines file and restart the project daemons
after correcting an obsolete mapping. Rerun RankDemo before the batch.

## Switching authorized networks

1. Stop the project's workers and MPJ daemons on the previous network.
   Remove the lab firewall rules scoped to those addresses.
2. Connect both laptops to the new authorized network. On each laptop,
   use Get-NetIPConfiguration and Get-NetConnectionProfile to confirm the
   active interface, IPv4 address and network profile.
3. Apply the lab's scoped firewall configuration to the new peer addresses.
   Update the worker bind addresses, coordinator endpoint list and MPJ
   machines file. The desktop's Tools > Update network endpoints dialog
   can update its endpoint list and generate a machines file.
4. Restart the worker or daemon processes with the new configuration.
   Check the TCP health port and run the MPI rank smoke test before recording
   a physical result.

## Benchmark commands

Local baselines and raw CSVs are in the [benchmark guide](socket-benchmark.md).
The sweep scripts run on one laptop. For the optional two-laptop TCP benchmark,
start a local worker on port 5001 and Sultan's remote worker on port 5003,
each with a fresh session limit of 42. Run the paired benchmark from Hamza's
copy of Sultan's checkout.

```powershell
$SultanIp = Read-Host 'Sultan laptop LAN IPv4 address'
$csv = "out/benchmarks/two-laptop-$(Get-Date -Format yyyyMMdd-HHmmss).csv"
java -cp out cybershield.SocketBenchmark 200 199 12 2 5 contiguous $csv 127.0.0.1 5001 $SultanIp 5003
```

Check five measured CSV rows and a verified result for every scenario.
Document the two machines, actual endpoints and timing boundaries with the
measurement. Local MPJ benchmarks can be reproduced with
`./scripts/run-mpj-scaling.ps1 -Ranks 1,3,5`.

## Troubleshooting and remaining verification

| Symptom | Check |
| --- | --- |
| Connection refused | Confirm the worker's bind address, port, process log and remaining sessions |
| Health port reachable yet the simulation times out | Confirm the separate simulation port, scoped firewall rule and compatible read timeouts |
| GUI reports incomplete output | Confirm Sultan's compiled `out` was selected and run the matching fixed coordinator or MPJ command directly |
| MPJ hangs or reports no verified completion | Check the installed version, writable MPJ logs, daemon state, machines file, matching working paths and the allowed device ports |

- [ ] Verify physical TCP with the current Sultan build and Hamza's laptop.
- [ ] Verify physical MPJ rank placement and results if the lab permits it.
- [ ] Integrate the selected backend interfaces and verify the application on the agreed branch.
- [ ] Collect evidence and complete the final academic deliverables.

The historical socket test at `e762028` used two laptops. The current socket,
MPJ, integration and benchmark checks were local.

## Advanced extension

Milestone 385 adds optional dynamic connection batching. The default remains
one task per connection. Set the fourth `DistributedBatch.Options` argument,
or set `-Dcybershield.connectionBatchSize` on the socket benchmark. Loopback
trials verified identical results and used 12 versus 3 connections per trial.
The new settings and failure behavior are in the [batch guide](distributed-batch.md).

### Verified advanced build

The extended build and tests passed locally at
`21cbe6c8cfd54196e693a563aae16befaf0fc2e8` on December 9, 2026 PKT.
Use a compatible JDK and MPJ Express 0.44 for the graph and independent MPI
modes. Set `MPJ_HOME` to the installation before building. The core build
also supports legacy TCP, opt-in framed TCP and independent task restart.

```powershell
& ./scripts/build-mpj.ps1 -CoreOnly
& ./scripts/build-mpj.ps1
& ./scripts/test-distributed.ps1
```

Run independent MPI tasks through `BatchSimulation`. Run a single graph
through `GraphSimulation`. The graph automatically partitions contiguous
nodes by rank. The launcher supports 1 to 12 local ranks. Extra ranks are
idle when there are more ranks than nodes.

```powershell
& ./scripts/run-mpj.ps1 -Program BatchSimulation -Ranks 5 -ProgramArguments @('11','8','3','--round-robin')
& ./scripts/run-mpj.ps1 -Program GraphSimulation -Ranks 3 -ProgramArguments @('11','8','0','nonblocking')
& ./scripts/run-mpj.ps1 -Program GraphSimulation -Ranks 5 -ProgramArguments @('11','30','0','blocking','--converge')
```

The first command verifies task totals 9, 1 and 5 in scenario order. The
second verifies a single 11-node chain with partitions of 4, 4 and 3 and
reports 9 compromised computers. The third stops after 11 steps and
reports 11 compromised computers. Other graph exchange modes are
`collective` and `nonblocking`. These commands use local multicore MPJ.

An updated worker accepts both socket formats. The following local
benchmark uses one worker and groups up to four tasks per connection.
Start the worker in its own terminal and run the benchmark once with the
specified session budget. Use a new CSV path for subsequent measurements.

```powershell
java -cp out cybershield.WorkerServer 127.0.0.1 5000 10000 18
java '-Dcybershield.connectionBatchSize=4' '-Dcybershield.workerProtocol=FRAMED_V1' -cp out cybershield.SocketBenchmark 100 99 12 1 5 dynamic out/socket-framed.csv 127.0.0.1 5000
java -cp out cybershield.GraphBenchmark out out/graph-r4.csv 4 96 50 0 NONBLOCKING 1 3
```

The TCP example verifies five measured trials, each using three sessions
for twelve tasks. The graph benchmark verifies a 96-node graph with 51
compromised computers. The committed local comparison includes all three
exchange modes, and all measured MPI processes ran longer end to end
than the sequential references. See the [graph measurements](mpi-graph-performance.md).

For restart, create a dedicated project-owned directory. Pass its path,
save interval in completed tasks and a resume flag to
`CheckpointedBatch.Configuration`, then run
`CheckpointedBatch.run(request, checkpoint, onProgress)`. Resume with
the same ordered tasks. Worker endpoints, timeouts and batch sizes can
change. Results saved before interruption retain their original task IDs.
The restart regression verified one restored result and four pending
tasks against the sequential backend. See the [checkpoint guide](distributed-checkpoints.md).

The optional `BatchDiagnostics` interface exposes TCP lifecycle events
and the graph adapter exposes per-rank metrics. The experiment archive
stores verified benchmark CSVs and supports replay. Hamza's tested
dashboard continues to use the fixed TCP and independent MPJ launchers.
Select framed TCP only when the deployed workers support it. The earlier
checkpoint deferred MPJ graph state persistence and restoration. The current
checkpoint above covers the verified new-process recovery path. See the [application contract](distributed-application-contract.md),
[protocol guide](distributed-worker-protocol.md), and
[experiment guide](distributed-experiments.md).

The physical steps above remain the project members' December 10 checks.
Use the advanced build to verify the selected legacy or framed mode,
worker peer settings, task totals, and normal worker shutdown on the two
laptops. Verify actual rank placement and results when using the lab MPI
configuration. Final branch integration and evidence collection belong
to the project members.
