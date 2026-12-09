# MPJ runtime measurements

## Installed runtime inspection

The December 9, 2026 verification used MPJ Express 0.44 in multicore mode. The installed `mpj.jar` has SHA-256 `026679d0a0b6ef90763d66403056b9fb49f3d0ac2b486111ef31081052d84b78`. The installed `smpdev.jar` has SHA-256 `0275600da2534920290e2cd06c082da46a4ea1fbd47010d123e6f72ef34a48bd`.

Public signatures inspected with `javap -public` expose `MPI.Wtime` and `MPI.Wtick`, request completion via `Request.Test`, `Wait` and `Waitall`, and application element counts via `Status.Get_count` and `Get_elements`. The inspected `MPI`, `Comm`, `Intracomm`, `Request`, `Status` and multicore `SMPDevice` APIs expose no cumulative counters for transport bytes or collective-internal messages. Device send and receive overhead accessors report buffer overhead constants, as shown by their bytecode.

The application can time its own calls and record logical elements. Internal traffic and progress between request calls require runtime evidence beyond these APIs. Runtime limitations apply to the inspected installation and local device.

Run `./scripts/run-mpj.ps1 -Program MpiRuntimeCapabilities -Ranks 2` after building MPI. The installed implementation of `Wtime` truncates milliseconds to integer seconds before returning a double. A local invocation returned zero for `Wtick`. The application uses Java's monotonic `System.nanoTime` for elapsed intervals.
## Request completion experiment

Two local ranks transferred 32,768 integers per trial. Rank 0 posted the receive before a barrier. Rank 1 then sent the data. Rank 0 either tested completion immediately or performed 750,000 deterministic arithmetic iterations before its first `Request.Test`. Every trial verified the exact element count and contents. Each condition had one discarded warmup and six measured trials.

The first query returned completion in zero of six immediate trials and five of six computation-first trials. The experiment observes request status at the first query. The sender can run while the receiver computes, and the query itself may advance MPJ state. The result leaves transport progress during computation and physical network overlap unmeasured. [Raw trials](results/mpi-request-progress-2026-12-09.csv)
## Application profiling overhead

Four paired trials on a 171-vertex star used five local ranks, eight steps and delta exchange. An initial pair warmed the host and was discarded. Trial order alternated, and every run verified the complete final state. Both settings submitted 340 logical words. Profiling correctly recorded 64 matching sends and receives and 40 completion waits in each enabled trial.

Mean maximum rank loop time was 147.063 ms with profiling off and 180.878 ms with profiling on. The sample estimates the effect of profiling for this workload on this host. The profiler reports time summed across ranks, so its duration fields measure total time inside an operation across ranks. The loop metric reports the maximum rank interval. [Raw trials](results/mpi-profile-overhead-2026-12-09.csv)
## Local communication microbenchmarks

The multicore launcher ran 12 cases with two warmup iterations and eight verified samples per case. Measurements exclude payload setup, the alignment barrier, validation, and the timing reduction. Each interval reports the slowest rank. The barrier case times synchronization alone and verifies rank participation in a separate untimed reduction.

| Operation | Ranks | Words per payload | Median interval | Effective MiB/s |
| --- | ---: | ---: | ---: | ---: |
| Blocking round trip | 2 | 32 | 3.720 ms | |
| Nonblocking round trip | 2 | 32 | 3.710 ms | |
| One-way transfer | 2 | 32 | 2.538 ms | 0.046 |
| One-way transfer | 2 | 4,096 | 2.032 ms | 7.292 |
| One-way transfer | 2 | 65,536 | 2.306 ms | 102.139 |
| Broadcast | 4 | 4,096 | 6.398 ms | |
| Scatter | 4 | 4,096 | 8.627 ms | |
| Gather | 4 | 4,096 | 6.615 ms | |
| Reduce | 4 | 4,096 | 7.201 ms | |
| Allreduce | 4 | 4,096 | 12.394 ms | |
| Barrier | 4 | 1 control word | 8.893 ms | |

Bandwidth divides one-way application payload bytes by the mean timed interval. The paired round trips had similar medians at 32 words. The measured rates describe MPJ multicore on one host. [Raw trials](results/mpi-microbenchmarks-2026-12-09.csv)

After building MPI, use `./scripts/run-mpj.ps1 -Program MpiMicrobenchmark -Ranks 2 -ProgramArguments @('BANDWIDTH','4096','2','8')`.
