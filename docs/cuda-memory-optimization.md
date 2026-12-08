# CUDA memory optimization

## Baseline allocation and lifetime

In the original [native simulator](../cuda/CudaContainment.cu), each scenario allocates four device arrays of `N × sizeof(int)` bytes. Two arrays hold the current and next states. The other two hold isolation and protection flags. Ordered launches in the default stream alternate the state buffers by swapping host pointers. Each thread writes the next state for its own computer, so the scratch array requires no initial upload.

The scenario releases all four arrays after the final state download. The four standard scenarios therefore perform 16 allocations and 16 frees in one executable run. Peak live payload is 16 bytes per computer, or 160,000 bytes for 10,000 computers with the Windows CUDA build. CUDA driver metadata and allocation granularity are separate from these payload sizes.

## Host-to-device inputs

The original scenario uploads three synchronous integer arrays before its first kernel. They hold the initial compromise, isolation flags and protection flags, respectively. The combined payload per scenario is 12 bytes per computer, or 120,000 bytes at the maximum chain size. Across all scenarios the original executable uploads 48 bytes per computer. The next-state buffer is written by the kernel.

The initial state always represents a compromise at Computer 1. The simulator accepts a single isolated computer ID and a single protected computer ID per scenario. A zero ID disables that defence. These invariants make the three uploads candidates for compact device initialization, subject to state-by-state verification and measured timing.

## Measuring memory overhead

Build the native simulator with `CYBERSHIELD_PROFILE_MEMORY` defined to report host-observed allocation, input transfer, final-state transfer and release intervals for each verified scenario. It also prints the existing CUDA propagation event interval and wall-clock GPU total. The diagnostic clock observations introduce some overhead, so both baseline and candidate use the same profiling build configuration when comparing these categories.

A zero-step run isolates setup, memory operations and cleanup from propagation. GPU total minus propagation in the normal output is a residual that includes several host and CUDA runtime operations. The diagnostic build measures those memory operations separately.

## Reproduce the original memory profile

The archived baseline instrumented [commit `aa07755`](../cuda/CudaContainment.cu) on the RTX 3060 Laptop GPU using CUDA 12.8.93 and the MSVC 14.44 toolset. It covers 129 and 1,000 computers at zero steps and the full propagation budget, with 128 threads per block. Every configuration has one warm-up and three measured trials, and each trial verifies all four scenarios. [Baseline measurements](benchmarks/cuda-memory-baseline.csv)

```powershell
.\scripts\measure-cuda-memory.ps1 -OutputCsv 'out\memory-profile.csv'
```

The command builds a profiling executable in a fresh temporary directory using the selected source. For historical source, pass `-SourceDirectory` with the baseline CUDA sources and headers. The CSV records the SHA-256 of the source, architecture, workload, scenario, execution number, measured intervals and correctness.

## Allocation reuse decision

Across the original 129-computer zero-step scenarios, mean allocation took 0.154508 ms and mean release took 0.361592 ms. With 1,000 computers and 999 steps, those means were 0.184525 ms and 0.555333 ms. These are observed scenario means across the three measured repetitions. Every case in one run uses the same chain size and executes serially, so it can reuse device capacity. The four verified scenarios still need independent input state and a complete final-state download.

The reuse design charges allocation to the first scenario and release to the last. The combined GPU total therefore measures the whole sequence's allocation, transfers, propagation and cleanup. The resulting per-scenario totals carry these different lifetime costs.

## Implemented changes

- The four sequential scenarios share two device arrays and two host staging vectors. Each scenario re-uploads its initial state and downloads its complete result before either device array is reused.
- The propagation kernel receives the two defence IDs as scalar indices. This removes the two original flag arrays and their uploads. The original sequential CPU reference retains its defence masks.
- Binary GPU state uses one byte per computer. Its active and scratch buffers occupy two bytes per computer together. The host converts values through comparison with the integer CPU reference and independent expected-state vectors.
- Threads use disjoint current and next buffers. The kernel reads its current state, checks permissible neighbours, and writes one result per active thread.
- Device memory and event owners unwind on CUDA errors. Normal teardown attempts all releases before reporting the first error, and ownership is cleared when a release is attempted.

The four-scenario run now makes two device allocations and two frees, with peak state payload of 20,000 bytes at 10,000 computers. It uploads one byte per computer per scenario and downloads one byte per computer per scenario. These are payload counts. Actual timings include CUDA runtime and host scheduling overhead. [Verified comparison export](benchmarks/cuda-memory-comparison.csv)

## Candidate correctness

The original and optimized profiles both passed the four complete state comparisons at 129 and 1,000 computers, using zero steps and full propagation. The comparison matched all 16 workload/scenario pairs. For each pair, the executable compares the complete GPU state array with the sequential CPU outcome and independently calculated expected state. The optimized implementation reuses capacity, passes defence IDs to the kernel, and downloads one byte per simulated computer.

The normal CUDA build passed at zero steps, minimum size, a partial block, and the 10,000-computer and 10,000-step limits. It rejected 10,001 steps, 10,001 computers, and a 48-thread block. These checks used an isolated compiler output directory.

## Repeated transfer measurements

The repeated comparison used two warm-ups and seven measured trials for each of four workloads on the same RTX 3060. For each trial, the script sums the measured intervals across four verified scenarios and then compares the medians of those sums. Upload volume fell from 12 bytes per computer per scenario to one byte. Download volume fell from four bytes per computer to one. The observed transfer times also include CUDA runtime and host scheduling overhead. [Repeated baseline](benchmarks/cuda-memory-baseline-repeated.csv) · [Optimized measurements](benchmarks/cuda-memory-optimized.csv)

| Computers | Steps | Interval | Baseline median (ms) | Optimized median (ms) | Reduction |
| ---: | ---: | --- | ---: | ---: | ---: |
| 129 | 0 | Upload | 0.839100 | 0.053800 | 93.59% |
| 129 | 0 | Download | 0.135200 | 0.311800 | -130.62% |
| 129 | 128 | Upload | 0.991100 | 0.098500 | 90.06% |
| 129 | 128 | Download | 0.126100 | 0.193100 | -53.13% |
| 1000 | 0 | Upload | 0.895700 | 0.082200 | 90.82% |
| 1000 | 0 | Download | 0.118500 | 0.312500 | -163.71% |
| 1000 | 999 | Upload | 1.440400 | 0.204400 | 85.81% |
| 1000 | 999 | Download | 0.214600 | 0.208700 | 2.75% |

## Overall timing

| Computers | Steps | Interval | Baseline median (ms) | Optimized median (ms) | Reduction |
| ---: | ---: | --- | ---: | ---: | ---: |
| 129 | 0 | Propagation | 0.000000 | 0.000000 | Unavailable |
| 129 | 0 | GPU total | 1.865900 | 0.675300 | 63.81% |
| 129 | 128 | Propagation | 6.297600 | 5.624576 | 10.69% |
| 129 | 128 | GPU total | 8.559700 | 6.611800 | 22.76% |
| 1000 | 0 | Propagation | 0.000000 | 0.000000 | Unavailable |
| 1000 | 0 | GPU total | 1.858600 | 0.748700 | 59.72% |
| 1000 | 999 | Propagation | 50.001664 | 46.750784 | 6.50% |
| 1000 | 999 | GPU total | 53.631900 | 48.617500 | 9.35% |

GPU total includes allocation, transfers, propagation and release. Propagation is the CUDA event interval, so zero-step runs report zero and their relative propagation reduction is undefined. The shared allocation and release are charged to the first and last scenarios respectively. Each whole-trial sum includes both costs.

## Limitations and reproducibility

The compact state and scalar defence inputs apply to this chain simulator's binary state and one optional isolated and protected computer per case. The baseline and optimized measurements used the same RTX 3060, block size, workload grid, warm-ups, trial count, compiler and profiling settings. They ran in separate batches and used a fresh native process for each trial. The observed results describe this environment and run order.

All four profiled workloads had lower median GPU total time. Download medians rose in three of four despite reduced payload. For short synchronous copies, launch, runtime and scheduling cost can dominate payload effects. The positive-step propagation medians improved in this sweep. The reported ranges describe seven repeated runs per workload.

```powershell
.\scripts\compare-cuda-memory.ps1 'docs\benchmarks\cuda-memory-baseline-repeated.csv' 'docs\benchmarks\cuda-memory-optimized.csv'
.\scripts\check-cuda-memory-comparison.ps1
```

Use matching settings with [the measurement command](#reproduce-the-original-memory-profile) to capture another pair. A normal [CUDA application build](cuda-application.md#launch-from-powershell) uses the optimized source and leaves the diagnostic profile records disabled.

## Reading the dashboard

Select **CUDA / GPU**, **Benchmarks**, and **Memory optimization**, then choose **Open RTX 3060 report**. The default metric shows end-to-end GPU execution. Select **GPU propagation** for event time or **Host to device** and **Device to host** for the measured transfer intervals. Each row compares one chain size, step count and block size under the same repetition settings.

For the 129-computer full-propagation workload, the table shows 8.559700 ms before and 6.611800 ms after, or a 22.76% reduction. The corresponding 1,000-computer figures are 53.631900 ms and 48.617500 ms, a 9.35% reduction. Switching to **Device to host** shows negative savings for three workloads. The acceleration column divides the baseline median by the optimized median for the selected interval. A ratio of 1 means equal medians. Zero-time denominators appear as unavailable. Hover over the deviation bars for the minimum, maximum and measured trial count.

The archived timings and their variation apply to the measured device, compiler, workloads and run order. Bars share a scale within a selected interval. Use the numeric values when moving between intervals.

## Dashboard data flow

Use **Select baseline profile** and **Select optimized profile** to compare a new pair. **Compare memory profiles** loads both raw measurement files in a background worker. [Profile validation](../src/cybershield/CudaMemoryProfilePair.java) checks the chain sizes, steps, block sizes, warm-ups, architecture and measured trial sequences. The [comparison service](../src/cybershield/CudaMemoryComparisonService.java) runs the same [PowerShell comparison script](../scripts/compare-cuda-memory.ps1) used to export the archive. It validates the resulting CSV before handing typed intervals to [the Swing table](../src/cybershield/CudaMemoryTimingTable.java).

The Windows dashboard needs PowerShell to compare a new pair of raw profile files. Opening its archived comparison only requires the bundled CSV. Run `java -cp $classes cybershield.CudaMemoryDashboardChecks` to check malformed CSV handling and the reproducible comparison, then `java -cp $classes cybershield.CudaApplicationChecks memory` to exercise profile selection and the archive in the unified application. These checks use existing measurement files and can run without an active CUDA device.

## Repeated-run variation

| Computers | Steps | Baseline GPU total range (ms) | Baseline population SD (ms) | Optimized GPU total range (ms) | Optimized population SD (ms) |
| ---: | ---: | ---: | ---: | ---: | ---: |
| 129 | 0 | 1.6781–2.4927 | 0.2983 | 0.5822–1.2555 | 0.2133 |
| 129 | 128 | 7.8743–13.4133 | 1.7908 | 4.4539–7.6862 | 1.0134 |
| 1000 | 0 | 1.5712–4.6294 | 1.0010 | 0.6481–0.8847 | 0.0800 |
| 1000 | 999 | 43.0018–57.2993 | 5.5801 | 41.3551–51.9533 | 3.7056 |

The seven measurements per configuration describe variation in this session. Baseline and optimized phases ran in separate batches, so device clocks and host load may contribute to the ranges.

## Native memory verification

```powershell
.\scripts\check-cuda-memory.ps1
.\scripts\check-cuda-memory.ps1 -NativeRegression
```

The first command exercises the shared-buffer lifecycle with isolated builds. The second also runs the full native build and propagation regression from a temporary copy of the sources and scripts. The checkout's existing native binaries stay available for the original application and historical benchmarks.

## Device-to-host result

Each scenario downloads the final current-state array once, at 4 bytes per computer in the original build. The propagation end event establishes completion when the step count is positive. At zero steps, the original current buffer still holds the initial uploaded state. The CPU then compares every returned state against the sequential reference and an independently calculated expected mask.

Downloading only the compromised count would lose the position checks. Because native GPU states are binary, a narrower representation could reduce payload while retaining the same per-position comparison. The host also checks the expected state independently of the GPU representation.

The host also creates initial state, defence flags, GPU result, CPU result and independent expected-state vectors. Two CUDA events measure the propagation interval. The existing GPU total-time clock starts after event creation and stops before event destruction.
