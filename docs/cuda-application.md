# CUDA application

CyberShield's Swing window includes a CUDA workspace for the native chain simulator. It accepts computer, step, and thread-block counts, verifies complete CPU and GPU containment results, and shows scenario counts and timings from the same native run.

## Architecture

| Layer | Responsibility |
| --- | --- |
| [Swing workspace](../src/cybershield/CudaSimulationPanel.java) | Validates inputs, controls Run and Cancel, and presents results, performance, benchmarks, GPU information, and diagnostics. |
| [Execution controller](../src/cybershield/CudaExecutionController.java) | Runs the application service off the event dispatch thread and delivers output and completion to Swing. Cancellation interrupts the worker and the native process executor terminates the process tree. |
| [Simulation service](../src/cybershield/CudaSimulationService.java) | Checks executable availability, invokes the simulator with the selected workload, parses its output and verifies that the output describes the submitted configuration. |
| [Output parser](../src/cybershield/CudaSimulationOutputParser.java) | Verifies scenario outcomes, launch geometry, per-scenario timings, the combined total, and the native completion marker. |
| [Native CUDA implementation](../cuda/CudaContainment.cu) | Runs an equivalent CPU reference and CUDA workload for every containment scenario. CUDA launches assign a thread to each position in the simulated chain. |
| [Benchmark service](../src/cybershield/CudaBenchmarkService.java) | Runs the PowerShell benchmark in the background, leaving warm-ups outside the reported measurements. The workspace imports verified trial and summary CSV files. |

The simulation compares no defence, isolation of the source, isolation of the middle computer, and protection of the middle computer. The initial compromise is at Computer 1. Propagation uses a chain and advances at most one edge per step. The Java CPU workspace supports additional topologies, so cross-engine comparisons require an equivalent workload.

The timing views show sequential CPU time, GPU propagation time measured by CUDA events, and GPU total time including allocations, copies, propagation, and cleanup. Speedup uses CPU time divided by GPU total time. Launch geometry shows the configured threads and unused positions in the last block. GPU occupancy depends on device resources and kernel scheduling.

The Java bridge reads standard output and standard error concurrently to avoid blocking the native process. Swing receives progress and results on its event dispatch thread. The native CUDA kernels operate on adjacent chain positions, and ordered launches preserve step dependencies.
