# CUDA block-size benchmark

## Run from Swing

Open **CUDA / GPU**, then **Benchmarks**, then **Block sizes**. Enter one or more chain sizes separated by commas and select the thread-block sizes to compare. The default sweep uses a 129-computer chain with one warm-up and three measured trials per block size. **Run block-size sweep** checks the selected workloads against the active CUDA device before it starts. Use **Cancel sweep** to stop an active sweep. The workspace reports each completed warm-up and measured trial.

The results table includes CPU median, GPU propagation median, GPU total median, CPU/GPU speedup, and launch geometry. Timing bars scale within each chain workload. For the speedup column, a ratio of 1 means equal CPU and GPU total time. The last column marks lowest measured GPU total or propagation medians, including ties. The launch columns show blocks, configured threads, active threads, and unused thread positions.

**Export CSV bundle** saves both result files together in a new directory. Choose **Import CSV bundle** and select a directory containing those files to reopen the same results. The [archived RTX 3060 sweep](benchmarks/rtx3060-block-size-sweep) can be opened this way. When a sweep or a file operation fails, the status and details explain the failure while preserving the last verified table.

The full [application verification](cuda-application.md#verification) runs the Swing sweep on the local RTX 3060, verifies launch geometry, and checks that exporting and re-importing the bundle restores the same table.

## Run the benchmark

Build CUDA and compile the Java frontend as described in [CUDA application](cuda-application.md). From the project directory, run the following command using the class directory from that guide and an unused output directory whose parent already exists.

```powershell
java -cp $classes cybershield.CudaBlockBenchmark '129,1000' all 1 3 'out\block-sweep-local'
```

The first argument lists chain sizes. The second accepts a comma-separated list of CUDA block sizes or `all` to use the device's supported sizes. The remaining arguments give the warm-up count, measured trial count, and new output directory. Import `trials.csv` and `summary.csv` from that directory into the CUDA benchmark workspace.

[Configuration](../src/cybershield/CudaBlockSweepConfig.java) generates an equal-step workload for every selected size and block. The [execution plan](../src/cybershield/CudaBlockSweepPlan.java) checks each case against the active GPU's block and grid limits. The [sweep service](../src/cybershield/CudaBlockSweepService.java) runs native subprocesses sequentially, discards warm-up timings, and verifies every case's containment results before retaining its measurements. [Sweep results](../src/cybershield/CudaBlockSweepResult.java) distinguish launch geometry, propagation time, GPU total time and CPU/GPU speedup. [Timing comparisons](../src/cybershield/CudaBlockTimingComparison.java) rank end-to-end GPU medians within each chain and propagation budget, separately identifying ties and fastest propagation. The exporter publishes both verified CSV formats to a new directory.

Run `java -cp $classes cybershield.CudaBlockSweepChecks` for configuration boundaries, repeated execution, failure propagation, winner selection, and CSV collision checks.

## Measured performance

The sweep ran on an NVIDIA GeForce RTX 3060 Laptop GPU with 6 GiB of memory, compute capability 8.6, and CUDA runtime 12.8. It measured chain networks with 129 and 1,000 computers. Each chain used its complete propagation budget and ran with 32, 64, 128, 256, 512 and 1,024 threads per block in that order. Each configuration had one warm-up and three measured trials. All 36 measured trials passed CPU/GPU and expected-state verification. [Measured trials](benchmarks/rtx3060-block-size-sweep/trials.csv) · [Statistical summaries](benchmarks/rtx3060-block-size-sweep/summary.csv)

| Computers | Steps | Threads per block | CPU median (ms) | GPU propagation median (ms) | GPU total median (ms) | GPU total population SD (ms) | Median-based GPU speedup |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 129 | 128 | 32 | 0.8433 | 8.9181 | 14.9650 | 1.2786 | 0.0564× |
| 129 | 128 | 64 | 0.7878 | 7.3267 | 12.0626 | 0.7520 | 0.0653× |
| 129 | 128 | 128 | 0.7448 | 6.9133 | 11.4330 | 1.4060 | 0.0651× |
| 129 | 128 | 256 | 0.7823 | 7.2609 | 11.9594 | 0.3604 | 0.0654× |
| 129 | 128 | 512 | 0.7890 | 7.1823 | 11.8732 | 0.6121 | 0.0665× |
| 129 | 128 | 1024 | 0.7590 | 7.3820 | 12.2256 | 1.6405 | 0.0621× |
| 1000 | 999 | 32 | 40.9503 | 56.0698 | 61.7557 | 4.8770 | 0.6631× |
| 1000 | 999 | 64 | 40.8518 | 56.4529 | 63.2336 | 1.8192 | 0.6460× |
| 1000 | 999 | 128 | 40.9914 | 57.1873 | 63.0385 | 0.6773 | 0.6503× |
| 1000 | 999 | 256 | 40.4612 | 57.9353 | 63.3909 | 1.1965 | 0.6383× |
| 1000 | 999 | 512 | 41.4358 | 57.1678 | 62.8755 | 0.8432 | 0.6590× |
| 1000 | 999 | 1024 | 41.9701 | 60.1385 | 67.2812 | 1.8201 | 0.6238× |

- 129 computers and 128 steps. The lowest GPU total median was 11.4330 ms with 128 threads per block. The lowest propagation median was 6.9133 ms with 128 threads per block.
- 1000 computers and 999 steps. The lowest GPU total median was 61.7557 ms with 32 threads per block. The lowest propagation median was 56.0698 ms with 32 threads per block.

The rankings apply to the recorded workloads, device and run order. GPU total includes process-local CUDA work such as allocation and copies, while propagation comes from CUDA event measurements. The reported speedup divides the CPU median by the GPU total median. The result table shows variation across three replicates. A larger or interleaved sweep can characterize repeatability under changing device clocks and system load.
