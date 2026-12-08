# CyberShield manual integration handover

The final verified engineering commit is `f9e152c7c77619669461ecfff81b408068a24c65` on Hamza’s `hamza-parallel-cuda` branch. The compatible collaborator revision is `1c7ad8a72b897785cbc7008948a6bb75a8714a4a` on Sultan’s `sultan-distributed-mpi` branch. Use Sultan’s separately compiled classes for the coordinator, workers and MPJ. His worker protocol uses a batch header, while Hamza’s legacy standalone socket demo uses a single-task protocol.

| Locally verified on Hamza’s laptop | Result |
| --- | --- |
| Swing application | All six workspaces and the CPU run-to-history-to-export workflow passed |
| Java regressions | 22 native process, 30 environment and 30 GPU information checks passed, along with CPU, CSV, comparison and history suites |
| CUDA `sm_86` build | 88 build checks passed on the GeForce RTX 3060 Laptop GPU, plus 24 propagation, 11 benchmark and 11 CSV checks |
| TCP loopback | One worker verified three tasks over one connection. Three workers matched 100, 1 and 50 on repeated runs |
| MPJ Express 0.44 | All 12 tasks matched using 1, 3, 5 and 12 ranks on one laptop |
| Unified comparison | Seven modes matched the same 12-task workload across three measured trials |

The [local comparison guide](unified-comparison.md) describes the timing scopes and archived measurements. The [development tracker](development-progress.md) records the verification evidence and milestone mapping. Physical milestones 422, 515, and 516 belong to the user during the manual integration period.

## Software and builds

Both laptops need PowerShell and a JDK with `java` and `javac` on PATH. Use JDK 21 or newer for the Hamza desktop. Git is needed to extract the pinned collaborator revision. Hamza’s GPU setup uses the NVIDIA driver, CUDA Toolkit 12.8 and the Visual Studio C++ compiler toolset. The RTX 3060 target is `sm_86`. The worker host only needs the collaborator’s Java classes for TCP. Any laptop hosting MPJ ranks needs the agreed MPJ Express installation and matching Java configuration.

### Hamza desktop

Run from Hamza’s checkout. The Java build uses a fresh output folder.

```powershell
Set-Location -LiteralPath 'D:\pdc-lab-project - Copy (2)'
git branch --show-current
$hamzaClasses = Join-Path ([IO.Path]::GetTempPath()) ('CyberShield-app-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $hamzaClasses | Out-Null
$hamzaSources = @(Get-ChildItem -LiteralPath 'src/cybershield' -Filter '*.java' -File | ForEach-Object FullName)
javac --release 21 -encoding UTF-8 -d $hamzaClasses @hamzaSources
if ($LASTEXITCODE -ne 0) { throw 'CyberShield Java compilation failed.' }
```

The verified local copies of both CUDA executables are under `out`. To generate them from source on a compatible GPU setup, use:

```powershell
cmd.exe /c scripts\build-cuda.cmd sm_86
if ($LASTEXITCODE -ne 0) { throw 'CUDA containment build failed.' }
cmd.exe /c scripts\build-cuda-device-info.cmd sm_86
if ($LASTEXITCODE -ne 0) { throw 'CUDA device information build failed.' }
```

Launch the app from the checkout root so it discovers the CUDA executables and supporting scripts. Launch from a shell with `MPJ_HOME` set when using the dashboard’s MPI action.

```powershell
java -cp $hamzaClasses cybershield.CyberShieldGUI
```

### Sultan’s compatible classes

On each laptop that will run a collaborator Java program, use a repository containing the pinned revision. Fetch `sultan-distributed-mpi` from `origin` if that revision is absent. From that repository, extract an isolated snapshot and compile its Java classes.

```powershell
$sultanRevision = '1c7ad8a72b897785cbc7008948a6bb75a8714a4a'
$sultanRoot = Join-Path ([IO.Path]::GetTempPath()) ('CyberShield-sultan-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $sultanRoot | Out-Null
$archive = Join-Path $sultanRoot 'sultan.zip'
git archive --format=zip -o $archive $sultanRevision src mpi-java scripts
if ($LASTEXITCODE -ne 0) { throw 'Fetch the pinned collaborator revision and retry.' }
Expand-Archive -LiteralPath $archive -DestinationPath $sultanRoot
$sultanClasses = Join-Path $sultanRoot 'out'
$sultanSources = @(Get-ChildItem -LiteralPath (Join-Path $sultanRoot 'src/cybershield') -Filter '*.java' -File | ForEach-Object FullName)
javac --release 21 -encoding UTF-8 -d $sultanClasses @sultanSources
if ($LASTEXITCODE -ne 0) { throw 'Collaborator Java compilation failed.' }
$sultanClasses
```

For MPJ, set `MPJ_HOME` to the directory containing `lib/starter.jar` and `lib/mpj.jar`. Run the collaborator build to generate the core and MPI class directories. On Hamza’s laptop, start the desktop from this environment to inherit `MPJ_HOME`.

```powershell
$env:MPJ_HOME = Read-Host 'Absolute path to MPJ Express'
& (Join-Path $sultanRoot 'scripts/build-mpj.ps1')
if ($LASTEXITCODE -ne 0) { throw 'Collaborator MPJ build failed.' }
```

## Physical TCP check

### IP addresses, port access and connectivity

Connect both laptops to the same lab network. Run `ipconfig` on both and record the IPv4 addresses of their active network adapters. Use Sultan’s current address as the worker bind and coordinator destination. The three worker processes use TCP ports `5001`, `5002` and `5003`. If Sultan’s firewall requires a rule, use an elevated shell on the worker laptop and restrict the inbound rule to Hamza’s address on the lab network’s Private profile.

```powershell
$hamzaIp = Read-Host 'IPv4 address of Hamza laptop on the lab network'
New-NetFirewallRule -DisplayName 'CyberShield lab TCP workers' -Direction Inbound -Action Allow `
    -Protocol TCP -LocalPort 5001,5002,5003 -RemoteAddress $hamzaIp -Profile Private
```

From Hamza’s laptop, check reachability. ICMP requires the worker laptop’s firewall policy to allow ping.

```powershell
$sultanIp = Read-Host 'IPv4 address of Sultan laptop on the lab network'
Test-Connection -ComputerName $sultanIp -Count 2
```

If a port probe is needed, run it against a disposable worker started on the port under test, then restart that worker before the real simulation. `Test-NetConnection` opens a TCP session and consumes one worker session slot.

```powershell
Test-NetConnection -ComputerName $sultanIp -Port 5001 -InformationLevel Detailed
```

### Launch workers and coordinator

On Sultan’s laptop open three terminals. In each, enter the same compiled `out` directory and worker IPv4 address. Enter a different port in each terminal.

```powershell
$sultanClasses = Read-Host 'Absolute path to the compiled collaborator out directory'
$workerIp = Read-Host 'IPv4 address of this worker laptop'
$workerPort = [int](Read-Host 'Worker port, one of 5001, 5002 or 5003')
java -cp $sultanClasses cybershield.WorkerServer $workerIp $workerPort 10000 1
```

Wait for each worker to print **Waiting for coordinator**. On Hamza’s laptop, either run the coordinator command below or open **Distributed**, enter Hamza’s local collaborator class directory, set Sultan’s IPv4 address on each worker row, enter the three ports, and leave **Launch three local loopback workers for this run** clear. Use one coordinator per set of worker sessions.

```powershell
java -cp $sultanClasses cybershield.MultiWorkerCoordinator $sultanIp 5001 $sultanIp 5002 $sultanIp 5003
```

The coordinator compares a 100-computer chain over 99 steps.

| Defence | Local count | Worker count |
| --- | ---: | ---: |
| No defence | 100 | 100 |
| Isolate source | 1 | 1 |
| Protect middle | 50 | 50 |

A successful CLI run reports **All 3 worker totals match local execution.** The worker summaries each show one successful session and one task. The dashboard shows three matching rows. For a unified comparison involving MPI, select a chain of 100 computers, 99 steps and four repetitions. A TCP worker needs four available sessions for that 12-task comparison, so start a fresh worker with final argument `4` for each endpoint.

## MPI check

Use the collaborator batch launcher from a laptop with `MPJ_HOME` configured and the collaborator build complete.

```powershell
& (Join-Path $sultanRoot 'scripts/run-mpj.ps1') -Program BatchSimulation -Ranks 3
& (Join-Path $sultanRoot 'scripts/run-mpj.ps1') -Program BatchSimulation -Ranks 5
```

The dashboard’s **Run local MPI batch** action uses the same batch program. Set the collaborator `out` path, enter the rank count, and run it. The output should report the requested ranks and **All 12 batch results match local and expected totals.** At three ranks, each rank owns four tasks. At five ranks, the first two own three tasks each and the remaining ranks own two each.

The supplied launcher uses MPJ’s multicore device and places ranks on the launch laptop. For milestone 516, agree on the participating hosts and a multi-host MPJ launch configuration with Sultan. Record the rank-to-host allocation, verify the requested rank count, and compare the gathered 100, 1 and 50 totals across all 12 tasks. Follow the port requirements of the multi-host launcher selected for that physical check.

## Reproducing the local release checks

Run from Hamza’s project root with the CUDA binaries built, Sultan’s classes compiled, and `MPJ_HOME` set.

```powershell
.\scripts\check-cuda-application.ps1 -Native -CollaboratorClasses $sultanClasses -Mpi
.\scripts\check-cuda-propagation.ps1
.\scripts\check-cuda-benchmark.ps1
.\scripts\check-cuda-csv.ps1
.\scripts\check-cuda-memory.ps1
.\scripts\check-cuda-memory-comparison.ps1
```

## Troubleshooting and remaining verification

- **Connection refused or timed out.** Check the active adapter’s IPv4 address, the actual bind addresses and port numbers, the worker readiness messages, and Sultan’s inbound firewall rule. Restart any worker whose available sessions were used by a probe or previous run.
- **Coordinator or worker class missing.** Point the dashboard and commands at Sultan’s extracted and compiled `out`. If a worker reports invalid task parameters, verify that both sides came from the same collaborator revision.
- **CUDA unavailable.** Open **CUDA / GPU → GPU information** after building `CudaDeviceInfo.exe`. Check that `CudaContainment.exe` is also under the Hamza checkout’s `out` directory and launch with that checkout as the working directory.
- **MPI launcher failure.** Verify both MPJ jars, rebuild the collaborator classes, check for `out/mpi/cybershieldmpi/BatchSimulation.class`, and relaunch the desktop from the configured shell. Inspect the process output and the complete set of task checks.
- **Timing interpretation.** TCP verifies aggregate worker totals. Coordinator and MPI times include subprocess startup and verification, while CUDA propagation and transfer-inclusive times use separate scopes. The programs expose end-to-end times and task allocation. Separate communication and per-worker busy times are unavailable.

- [ ] 422 — Verify the Hamza dashboard against Sultan’s worker endpoints over the physical LAN.
- [ ] 515 — Repeat the two-laptop TCP workflow, record both IPs and ports, and capture the matching counts and worker session summaries.
- [ ] 516 — Verify the physical MPI configuration, record the rank-to-host mapping and confirm all 12 gathered totals.
