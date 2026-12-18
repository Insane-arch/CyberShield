# CyberShield

## Network Attack Containment Simulator

**Parallel and Distributed Computing — Fall 2026**

Air University, Kharian Campus

![Java](https://img.shields.io/badge/Java-25%2B-orange)
![CUDA](https://img.shields.io/badge/CUDA-NVIDIA-76B900)
![MPI](https://img.shields.io/badge/MPI-MPJ%20Express-blue)
![TCP](https://img.shields.io/badge/TCP-Distributed-0891b2)
![Platform](https://img.shields.io/badge/Platform-Windows-64748b)

---

## Development Team

| Student | Registration Number | Responsibilities |
|---|---|---|
| Muhammad Hamza Naseer | 247121 | CPU parallelism, CUDA, GUI and application integration |
| Sultan Majeed | 247187 | Distributed TCP, MPI, worker management and distributed reliability |

## Obsidian 3.0 desktop

[Launch and package CyberShield](docs/obsidian-3.md) · [Development tracker](docs/obsidian-roadmap.md) · [Worker handoff](docs/sultan-worker-handoff.md)

Press **Ctrl+K** to search commands, **Ctrl+L** for the scenario laboratory, or **Ctrl+Shift+P** to present the current run.

## Overview

CyberShield is an educational desktop simulation platform
that demonstrates parallel and distributed computing using
network attack propagation and containment scenarios.

It provides sequential, multithreaded, GPU-accelerated and
distributed implementations within a unified Java desktop
application.

All attack propagation is simulated. CyberShield does not
execute malware or attack real computer systems.

## Objectives

- Model network attack propagation.
- Evaluate different containment strategies.
- Implement sequential and parallel execution.
- Demonstrate GPU acceleration using CUDA.
- Distribute simulation workloads using TCP sockets.
- Implement MPI-based parallel and distributed execution.
- Verify physical execution across two laptops.
- Compare execution correctness and performance.

## Architecture

```mermaid
flowchart TD
    GUI[CyberShield Desktop Application]

    GUI --> CPU[CPU Simulation]
    GUI --> GPU[CUDA GPU]
    GUI --> TCP[TCP Distributed Computing]
    GUI --> MPI[MPI Computing]

    CPU --> SEQ[Sequential]
    CPU --> PAR[Multithreaded]

    TCP --> COORD[Coordinator]
    COORD --> W1[Worker 1]
    COORD --> W2[Worker 2]
    COORD --> W3[Worker 3]

    MPI --> LOCAL[Local Multicore]
    MPI --> CLUSTER[Physical Cluster]

    CLUSTER --> R0[Rank 0]
    CLUSTER --> R1[Rank 1]

    SEQ --> RESULTS[Verified Results]
    PAR --> RESULTS
    GPU --> RESULTS
    W1 --> RESULTS
    W2 --> RESULTS
    W3 --> RESULTS
    LOCAL --> RESULTS
    R0 --> RESULTS
    R1 --> RESULTS

    RESULTS --> REPORTS[Performance History and Reports]
```

## Application Features

### Network Simulation

- Chain, ring and star topologies.
- Interactive network visualization.
- Step-by-step propagation.
- Sequential and pooled parallel execution.
- Computer isolation and protection.

### CPU Parallelism

- Java multithreading.
- Thread pools.
- Static and dynamic scheduling.
- Producer-consumer implementation.
- Fork/join execution.
- Synchronization and correctness verification.
- Performance and efficiency measurements.

### CUDA GPU Computing

- Native CUDA C++ implementation.
- GPU-based propagation.
- Configurable threads per block.
- CPU and GPU result verification.
- GPU information and diagnostics.
- Memory optimization experiments.
- Benchmarking and CSV export.

### TCP Distributed Computing

- Coordinator-worker architecture.
- Concurrent worker execution.
- Persistent worker sessions.
- Configurable network endpoints.
- Worker health monitoring.
- Timeout and recovery handling.
- Distributed task scheduling.
- Checkpoint and durable task handling.
- Physical two-laptop execution.

### MPI Computing

- MPJ Express 0.44.
- Local multicore execution.
- Physical cluster execution using niodev.
- Point-to-point communication.
- Broadcast, Scatterv, Gatherv and Reduce.
- Batch simulation.
- Graph partitioning and boundary exchange.
- MPI rank diagnostics.
- Distributed result validation.

### Desktop Application

- Professional sidebar navigation.
- Hardware and dependency overview.
- CPU, CUDA and distributed workspaces.
- Network endpoint configuration.
- Local IPv4 address detection.
- MPI machines-file generation.
- Built-in testing instructions.
- Performance comparison.
- Simulation history and report export.

## Containment Strategies

| Strategy | Description |
|---|---|
| No defence | Propagation proceeds without containment |
| Isolation | Isolates the initial compromised computer |
| Protection | Protects a selected computer to restrict propagation |

## Verified Experimental Results

### Physical TCP

The coordinator and worker processes were executed on
two separate laptops over a wireless network.

Configuration: 100 computers and 99 simulation steps.

| Scenario | Local | Remote | Result |
|---|---:|---:|---|
| No defence | 100 | 100 | PASS |
| Isolation | 1 | 1 | PASS |
| Protection | 50 | 50 | PASS |

All three worker results matched the local reference.

![Physical TCP coordinator](docs/screenshots/final-physical-tcp-coordinator.png)

![Physical TCP workers](docs/screenshots/final-physical-tcp-workers.png)

### Physical MPI

| Parameter | Verified Result |
|---|---|
| Runtime | MPJ Express 0.44 |
| Execution device | niodev |
| Physical laptops | 2 |
| MPI ranks | 2 |
| Simulation tasks | 12 |
| Tasks per rank | 6 |
| Computers per task | 100 |
| Steps per task | 99 |
| Matching tasks | 12/12 |
| Aggregate compromised count | 604 |
| Exit code | 0 |

![MPI rank placement](docs/screenshots/final-physical-mpi-rank-placement.png)

![MPI GUI execution](docs/screenshots/final-physical-mpi-gui.png)

### CUDA Verification

Hardware used for GPU testing:

- NVIDIA GeForce RTX 3060 Laptop GPU.
- 6 GB GPU memory.
- Compute capability 8.6.

| Verification Suite | Passed Checks |
|---|---:|
| Native CUDA build verification | 88 |
| Propagation regression | 24 |
| Benchmark regression | 11 |
| CSV regression | 11 |

The counts describe the respective verification suites
and are not necessarily unique tests.

### Performance Observations

Parallel and distributed execution does not guarantee
a speedup for every workload.

Small workloads may be slower on GPU or distributed
architectures due to kernel launches, data transfers,
process startup and network communication.

Execution timing and computation timing are distinguished
where supported. Physical MPI speedup has not been
established through a controlled scaling experiment.

## Technology Stack

| Technology | Application |
|---|---|
| Java | Core simulation |
| Java Swing | Desktop GUI |
| Java concurrency utilities | CPU parallelism |
| CUDA C++ | GPU computing |
| Java sockets | TCP distributed computing |
| MPJ Express | MPI communication |
| PowerShell | Build and verification automation |
| Git and GitHub | Version control |
| Markdown | Technical documentation |

## Repository Structure

```text
CyberShield/
├── src/
│   └── cybershield/
├── cuda/
├── scripts/
├── backend/
│   ├── src/
│   ├── mpi-java/
│   ├── scripts/
│   ├── tests/
│   └── docs/
├── docs/
│   ├── testing/
│   ├── results/
│   └── screenshots/
├── AGENTS.md
└── README.md
```

The desktop application and distributed backend are
compiled separately to preserve their execution contracts.

Both implementations are included in this repository.

## System Requirements

- Windows 10 or Windows 11.
- JDK 25 or newer recommended.
- Git and PowerShell.
- NVIDIA GPU and CUDA Toolkit for GPU execution.
- Visual Studio C++ compiler tools for CUDA compilation.
- MPJ Express 0.44 for MPI execution.
- Authorized private network for physical distributed tests.

## Installation

Clone the repository:

```powershell
git clone https://github.com/Insane-arch/CyberShield.git
Set-Location CyberShield
```

### 1. Build the Desktop Application

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\build-desktop.ps1
```

### 2. Build CUDA Executables

For an RTX 3060:

```powershell
cmd.exe /c scripts\build-cuda.cmd sm_86
cmd.exe /c scripts\build-cuda-device-info.cmd
```

Choose a supported architecture for other GPU models.

### 3. Configure MPI

Set MPJ_HOME to the location of your MPJ Express
installation.

Example:

```powershell
$env:MPJ_HOME = "D:\mpj-v0_44\mpj-v0_44"
```

Confirm that lib/mpj.jar and lib/starter.jar exist.

### 4. Build Distributed Backend

From the repository root:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\backend\scripts\build-mpj.ps1
```

The compiled backend is generated in backend/out.

### 5. Launch CyberShield

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\run-desktop.ps1
```

In the Distributed workspace, select the absolute path
to the backend/out directory.

## Application Workspaces

| Workspace | Purpose |
|---|---|
| Network simulation | Interactive propagation simulation |
| CUDA / GPU | Native GPU simulation and benchmarking |
| CPU parallelism | Parallel computing experiments |
| Distributed | TCP workers and MPI execution |
| Performance comparison | Execution timing and comparison |
| History and reports | Saved results and report export |

## Physical Distributed Deployment

For physical TCP and MPI execution:

1. Connect both laptops to an authorized private network.
2. Compile the distributed backend on both machines.
3. Use compatible Java versions.
4. Configure the current IP addresses.
5. Start TCP workers for socket execution.
6. Configure MPI daemons for cluster execution.
7. Apply appropriately scoped firewall rules.
8. Verify connectivity before starting the simulation.

MPI deployment requires consistent backend paths and
compatible MPJ Express installations across the machines.

## Switching Networks

The application provides a network configuration dialog
under Tools > Update network endpoints.

The dialog supports:

- Detecting local IPv4 addresses.
- Entering the remote laptop address.
- Updating TCP worker endpoints.
- Generating an MPI machines file.
- Preparing two-rank cluster configuration.

Operating-system firewall rules, worker processes,
hostname mappings and MPI daemons still require
appropriate manual configuration.

## Built-in Instructions

Press F1 or open Help > Test guide.

The guide explains application setup, CPU and CUDA
execution, TCP worker deployment, local and physical MPI,
network changes, performance comparison and reporting.

## Verification Commands

Desktop regression tests:

```powershell
$desktop = (Get-ChildItem out -Directory -Filter "desktop-*" | Sort-Object LastWriteTime -Descending | Select-Object -First 1).FullName
java -cp "$desktop" cybershield.LocalApplicationChecks
java -cp "$desktop" cybershield.DesktopNetworkChecks
```

Distributed compatibility:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\test-collaborator-compatibility.ps1 -BackendClasses .\backend\out -Mpi
```

Distributed regression suite:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\backend\scripts\test-distributed.ps1
```

## Documentation

### CPU and CUDA

- [CPU parallelism dashboard](docs/cpu-parallelism-dashboard.md)
- [CUDA application](docs/cuda-application.md)
- [CUDA timing](docs/cuda-performance-timing.md)
- [CUDA memory optimization](docs/cuda-memory-optimization.md)
- [CUDA benchmark export](docs/cuda-benchmark-export.md)

### Distributed Computing

- [Socket communication](backend/docs/socket-communication.md)
- [Distributed batch processing](backend/docs/distributed-batch.md)
- [Persistent workers](backend/docs/persistent-worker-server.md)
- [MPI batch simulation](backend/docs/mpj-batch-simulation.md)
- [Distributed verification](backend/docs/distributed-verification.md)
- [Physical MPI verification](docs/testing/final-physical-mpi.md)

## Development History

| Branch | Purpose |
|---|---|
| hamza-parallel-cuda | CPU, CUDA, GUI and desktop integration |
| sultan-distributed-mpi | TCP, MPI and distributed infrastructure |
| final-integration | Integrated project release |
| main | Submission branch |

The original Git history preserves both members'
implementation and collaboration records.

## Limitations

- CUDA requires compatible NVIDIA hardware.
- Physical distributed computing requires suitable
  network and runtime configuration.
- Small workloads may not benefit from parallel execution.
- MPI cancellation may require remote process cleanup.
- The unified comparison workspace uses local MPI.
- Physical MPI is available in the Distributed workspace.
- The project models synthetic attack propagation rather
  than real-world malware execution.

## Conclusion

CyberShield demonstrates sequential computing, CPU
parallelism, GPU computing, TCP distributed execution
and MPI through a unified educational simulation.

The project highlights both the capabilities and practical
overheads of parallel and distributed computing.

---

**Muhammad Hamza Naseer — 247121**

**Sultan Majeed — 247187**

Department of Cyber Security

Air University, Kharian Campus

Fall 2026