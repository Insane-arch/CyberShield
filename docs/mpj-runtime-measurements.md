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
