# CPU parallelism dashboard

## Parallel and distributed computing concepts

The [execution adapter](../src/cybershield/CpuStepExecution.java) uses the existing target-oriented sequential engine, per-step data-parallel workers, and reusable worker pool. The data-parallel modes divide target indices among workers. A worker reads the current state and records pending changes for its target range. The step joins the workers before applying those changes, preserving the same meaning as the sequential simulation.

The [scenario batch service](../src/cybershield/CpuBatchExecutionService.java) instead runs separate networks as independent tasks. Static workers take fixed cyclic assignments. Dynamic workers pull from the synchronized queue, with larger estimated jobs admitted first. The bounded producer-consumer queue uses blocking coordination and drains on normal closure. Fork/Join recursively divides the task range. Each scheduler finishes before its results are exposed, and the checks compare full node states with an independent CPU reference.

[Step benchmarks](../src/cybershield/CpuBenchmarkService.java) measure time spent executing propagation steps. The scenario-batch benchmark times the scheduler from dispatch through completion and cleanup of its three defence scenarios. Network setup and result verification occur outside the measured intervals. Each family has its own sequential median. Speedup divides that median by the measured mode's median. Efficiency divides speedup by the effective worker count.

## Local CPU observations

The archived benchmark used an Intel Core i7-12700H with 14 cores and 20 logical processors. It ran a 65-computer chain for 32 steps with one warm-up and three measured trials per mode and worker setting. The single-network series used no defence. The scenario batch measured all three defence choices. [Archived measured CPU trials](benchmarks/cpu-parallelism-local.csv)

The single-network sequential median was 0.962800 ms. The quickest measured parallel variant used four pooled workers and took 1.051600 ms. The sequential batch median was 0.557200 ms. The lowest observed scheduler median was 0.242000 ms with one Fork/Join worker. Runs were grouped by mode and used one warm-up. The batch ratio with one worker describes the observed run and can reflect JVM warm-up, scheduling and timer variation.
