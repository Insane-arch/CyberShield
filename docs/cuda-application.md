# CUDA application

CyberShield's Swing window includes a CUDA workspace for the native chain simulator. It accepts computer, step, and thread-block counts, verifies complete CPU and GPU containment results, and shows scenario counts and timings from the same native run.

## Launch from PowerShell

Run these commands from the CyberShield checkout. The CUDA build scripts detect the local MSVC compiler and require the CUDA toolkit. The example targets the verified RTX 3060's compute capability `sm_86`.

```powershell
.\scripts\build-cuda.cmd sm_86
.\scripts\build-cuda-device-info.cmd
```

Use JDK 21 or later. Compile the Java frontend into a new directory and launch it from the checkout so it can discover the CUDA executables and scripts.

```powershell
$classes = Join-Path $env:TEMP ('CyberShield-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $classes | Out-Null
$sources = @(Get-ChildItem -LiteralPath .\src\cybershield -Filter '*.java' -File |
    ForEach-Object FullName)
javac -encoding UTF-8 -d $classes $sources
if ($LASTEXITCODE -eq 0) {
    java -cp $classes cybershield.CyberShieldGUI
}
```

## CUDA workspace

1. Open **CUDA / GPU** and set the chain size from 3 to 10,000 computers. Leave **Automatic steps** selected for a full propagation budget or enter a budget from 0 to 10,000 steps.
2. Select a supported block size and choose **Run CUDA**. Use **Cancel** to interrupt a run. **Run output** retains the native report and any execution error.
3. Review **Results** for the four state comparisons. Select a row to view the final chain. Large runs show the size of the compromised prefix. Open **Performance** to view CPU and GPU time, CUDA propagation time, and speedup.
4. Open **Benchmarks** and set the warm-ups from 0 to 20 and measured trials from 1 to 100. The benchmark uses the selected computer count and block size with its full propagation budget. Successful runs write distinct trial and summary CSV filenames to `out`. The **Measured trials**, **Statistics**, and **Optimization** views also accept CSV files from the checkout's scripts.
5. Open **GPU information** to retrieve the device inventory. In **Diagnostics**, choose a single check or **Run all checks**, then select a result to read the native diagnostic details.

## Verification

```powershell
.\scripts\check-cuda-application.ps1
.\scripts\check-cuda-application.ps1 -Native
```

The default command checks CPU containment, CUDA configuration and parsing, benchmark and CSV fixtures, and the missing-executable path. The hardware mode runs the native process, GPU environment, device inventory, simulation, benchmark, CSV and Swing integration checks. Each mode creates fresh Java classes in the temporary directory and leaves the checkout's `out` intact.

The hardware suite passed on the local NVIDIA GeForce RTX 3060 Laptop GPU with 6 GiB of memory, compute capability 8.6, and CUDA runtime 12.8. It included six CPU containment checks, 22 native process checks, 30 environment checks, 30 GPU information checks, and the CUDA fixture and Swing integration suites. The optimization export test compared two copies of the same measured summary and verified an unchanged result. Historical performance measurements and their workload settings are documented in the [CUDA timing notes](cuda-performance-timing.md), [benchmark export guide](cuda-benchmark-export.md) and [optimization notes](cuda-synchronization-optimization.md).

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
