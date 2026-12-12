# Sequential and TCP benchmark

`SocketBatchBenchmark` pairs the local sequential simulator with a TCP run of
the same independent chain tasks. Each warmup and measured trial verifies every
worker result against a fresh local simulation. The measured trials alternate
which mode runs first. CSV output contains the measured trials.

## Reproduce the local comparison

From the project directory, compile and start two workers in separate terminals.

```powershell
javac -d out src/cybershield/*.java
java '-Dcybershield.workerTiming=true' -cp out cybershield.WorkerServer 127.0.0.1 5001 10000 42
java '-Dcybershield.workerTiming=true' -cp out cybershield.WorkerServer 127.0.0.1 5002 10000 42
```

Run the benchmark after both workers are ready. Use a new CSV filename on each
run. For one worker, use a session limit of 84 and supply one host-port pair.

```powershell
java -cp out cybershield.SocketBenchmark 200 199 12 2 5 contiguous out/benchmarks/socket-two-workers.csv 127.0.0.1 5001 127.0.0.1 5002
```

The fixed benchmark CLI uses a 5-second connect timeout, 10-second read timeout
and no retries. The Java API also accepts the retry and timeout options in a
`DistributedBatch.Request`.

## Measured on December 8, 2026

One physical laptop ran a coordinator JVM and either one or two worker JVMs.
Hardware was an Intel Core i7-8850H with six physical cores, 12 logical
processors and 16,958,894,080 bytes of RAM. The system ran Windows 11 Pro
10.0.22631 and Microsoft OpenJDK 25.0.4.1.

Both configurations used 12 tasks, each with 200 computers and 199 steps, and
ran two warmup pairs and five measured pairs. Each of the three scenarios
appeared four times. All results matched their references, and neither run
retried a task.

| Worker JVMs | Sequential mean | TCP mean | TCP median | TCP population SD | Speedup | Efficiency | Tasks/s |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 19.338 ms | 47.110 ms | 43.200 ms | 6.677 ms | 0.410× | 41.05% | 254.72 |
| 2 | 19.274 ms | 28.499 ms | 27.511 ms | 2.531 ms | 0.676× | 33.82% | 421.07 |

Two workers reduced mean TCP time by about 39.5%. Both TCP runs were slower
than the matching sequential run. The reported efficiency is speedup divided
by the configured worker count.

- [One-worker trial data](results/socket-loopback-2026-12-08-workers-1.csv)
- [Two-worker trial data](results/socket-loopback-2026-12-08-workers-2.csv)

## Timing boundaries

- Sequential timing includes fresh chain construction, simulation and result collection.
- TCP end-to-end timing includes coordinator scheduling, TCP requests and result
  aggregation. The benchmark starts after the workers are ready. Process startup,
  correctness comparison and CSV writing are outside the measured interval.
- The optional worker timer covers fresh chain construction and simulation in
  the worker JVM. Averaged over warmups and measured trials, it reported 2.409 ms
  per task with one worker and 3.193 ms and 3.201 ms on the two workers.
- CSV connection, request-write, and response-read fields sum durations across
  completed exchanges. Response-read time can include worker computation. Sums
  can exceed batch elapsed time when requests overlap.
- Failed and retried request durations are also summed per trial. A failed
  retry appears in both columns. Measuring the effect of recovery on wall-clock
  time requires a controlled comparison.

## Connection batching on one laptop

Two warmup and five measured pairs used one worker and the same 12 independent
100-computer, 99-step tasks. The worker JVM was restarted for each condition.

| Maximum tasks per connection | Connections per trial | Mean TCP time | Mean summed connect time |
| --- | ---: | ---: | ---: |
| 1 | 12 | 30.966 ms | 6.972 ms |
| 4 | 3 | 17.653 ms | 2.151 ms |

Start one worker with 21 sessions for the size-four run, or 84 sessions for
the size-one run. Use a fresh output file for each condition.

```powershell
java '-Dcybershield.connectionBatchSize=4' -cp out cybershield.SocketBenchmark 100 99 12 2 5 dynamic out/benchmarks/batch-size-4.csv 127.0.0.1 5001
```

Both measurements verified every result. The sequential averages were 3.244 ms
and 3.466 ms, respectively. [Size-one trials](results/socket-batching-2026-12-08-size-1.csv) · [Size-four trials](results/socket-batching-2026-12-08-size-4.csv)

## Scaling sweeps

Run these commands after building the core and MPJ classes. The socket script
starts and cleans up its loopback workers. The MPJ script uses the verified
local multicore launcher.

```powershell
& ./scripts/run-socket-scaling.ps1 -WorkerCounts 1,2,4 -TaskCounts 12,24
& ./scripts/run-socket-scaling.ps1 -Scaling Weak -WorkerCounts 1,2,4 -TaskCounts 6
& ./scripts/run-mpj-scaling.ps1 -Ranks 1,3,5
```

The socket strong sweep holds task count fixed. In the weak sweep, `TaskCounts`
specifies tasks per worker. Each script writes trial CSVs and a summary under
`out/benchmarks` by default. Ratios use the smallest configured worker or rank
count as the baseline. Strong scaling efficiency divides relative speedup by
relative worker count. Weak scaling efficiency compares elapsed time at the
same number of tasks per worker.

Both sweep scripts accept -ClassDirectory when the build uses an alternate
class output. Pass -OutputDirectory to save a sweep to a fresh evidence
directory. The TCP summary leaves the speedup and efficiency fields blank
when the baseline or the measured case has a zero mean. The MPI summary
checks trial identities, positive timings, and matching workload fields
before comparing rank counts. Each measured case retains its trial CSV.

Four socket workers also verified 24 tasks with 300 computers and 299 steps
each. Across two measured trials on the same laptop, the sequential mean was
132.604 ms and the TCP mean was 69.064 ms. This workload differed from the
one- and two-worker run above. [Four-worker trial data](results/socket-loopback-2026-12-08-workers-4-large.csv)

MPJ Express 0.44 verified 12 tasks of 500 computers and 499 steps on the same
laptop. Six measured pairs followed three warmup pairs at each rank count.
Mean MPJ time was 281.652 ms at one rank, 128.947 ms at three ranks, and
99.782 ms at five ranks. Relative efficiency against the one-rank MPJ time was
72.8% at three ranks and 56.5% at five ranks. [MPJ sweep data](results/mpj-loopback-2026-12-08/scaling-summary.csv)
