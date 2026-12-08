# Unified performance comparison

Open **Performance comparison**, set the topology, computer count, step count and scenario repetitions, and select the modes to run. Every repetition runs no defence, source isolation and middle-node protection in that order. The sequential Java reference is always included. The CPU worker control applies to the three parallel Java modes. Static scenario threading uses at most one worker per task. CUDA uses the selected block size.

Chain, ring and star workloads are available on CPU. CUDA accepts chains. TCP and MPI require a 100-computer chain with 99 steps. MPI additionally requires four repetitions to match its fixed 12-task batch. Configure the collaborator classpath, TCP endpoints and MPI ranks in **Distributed**. For repeated TCP groups, externally managed endpoints each need one available session per group. The local checkbox starts separate loopback workers for each group.

| View | Timing scope |
| --- | --- |
| CPU and GPU | CPU scenario or step computation and CUDA propagation for the same three scenarios per repetition |
| CUDA total | The native per-scenario GPU total including transfers |
| Distributed and MPI | Coordinator or MPJ process wall time and the matched Java subprocess reference |

The native CUDA program also produces a middle-isolation row. This view excludes that row from the sample counts and sums only the matching scenarios. The CPU computation values exclude network construction. Static CPU timing includes scheduling of the prepared batch, and the step-based CPU timing sums the timed step calls. The distributed process values include program launch and internal verification. The TCP value sums the coordinator process time for each group, and excludes startup of separately managed workers. The MPI value measures one process for the batch. Speedup divides the reference time by the measured time within a single scope. Efficiency divides speedup by the recorded number of workers or ranks. CUDA has no worker or rank efficiency value.

The results table distinguishes verified final Java states, native state agreement with independently verified totals, and verified totals from collaborator programs. Mismatches and failed modes are retained in the table with their diagnostics. Charts and the fastest indicator use verified timings. A winner describes the selected modes in a single run and scope. Small batches and process startup can dominate the result.

## Local evidence

The [raw comparison CSV](benchmarks/unified-comparison-local.csv) records three consecutive trials. Each mode executed the same 12 tasks. CPU used an Intel Core i7-12700H and four configured workers, CUDA used an NVIDIA GeForce RTX 3060 Laptop GPU and 128 threads per block, TCP used three loopback workers, and MPJ Express 0.44 used three ranks on the same laptop.

| Mode | Scope | Median ms |
| --- | --- | ---: |
| Sequential CPU | Computation | 2.777 |
| Multithreaded CPU | Computation | 1.357 |
| Data-parallel CPU | Computation | 249.778 |
| Thread-pool CPU | Computation | 87.353 |
| CUDA GPU | Propagation | 11.750 |
| CUDA GPU | Including transfers | 14.902 |
| Sequential CPU | Subprocess wall | 100.667 |
| TCP workers | Subprocess wall | 562.703 |
| Local MPI ranks | Subprocess wall | 420.185 |

For this run series, static scenario threading had the lowest median computation time. The sequential Java subprocess had the lowest median wall time. TCP and MPI measurements represent one laptop.

## Verification

Compile the Java sources with JDK 21 or newer into a fresh classes directory. Run `cybershield.ComparisonChecks` and `cybershield.ComparisonIntegrationChecks`. Pass the root of a built CUDA checkout and the collaborator's `out` class directory to the integration check to exercise all seven modes. See [distributed integration](distributed-integration.md) for the collaborator build requirements.
