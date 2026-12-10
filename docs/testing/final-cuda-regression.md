# Final CUDA Regression Verification

**Developer:** Muhammad Hamza Naseer (247121)

**Date:** December 10, 2026

**Branch:** hamza-parallel-cuda

## Environment

| Component | Configuration |
|---|---|
| GPU | NVIDIA GeForce RTX 3060 Laptop GPU |
| GPU memory | 6 GiB |
| NVIDIA driver | 621.24 |
| CUDA Toolkit | 12.8.93 |
| Architecture | sm_86 |
| MSVC toolset | 14.44.35207 |

## Native Build Verification

The CUDA application was compiled using:

```powershell
cmd.exe /c scripts\build-cuda.cmd sm_86
```

| Category | Passed | Failed |
|---|---:|---:|
| CPU reference | 4 | 0 |
| Step counts | 11 | 0 |
| Network sizes | 10 | 0 |
| Block sizes | 16 | 0 |
| Utility functions | 39 | 0 |
| Fatal error handling | 1 | 0 |
| Timing configuration | 7 | 0 |
| Total | 88 | 0 |

All ten build stages completed successfully with exit code 0.

## Additional Regression Verification

| Regression suite | Passed | Failed |
|---|---:|---:|
| Optimized propagation | 24 | 0 |
| Benchmark validation | 11 | 0 |
| CSV export validation | 11 | 0 |
| Total | 46 | 0 |

The propagation suite verified 33 simulation executions
and 132 scenario comparisons.

## Performance Observations

The following measurements were obtained during the
benchmark validation suite.

| Computers | Block size | Median CPU (ms) | Median GPU total (ms) | Speedup |
|---|---:|---:|---:|---:|
| 100 | 128 | 0.443850 | 6.925550 | 0.0641x |
| 100 | 256 | 0.540250 | 7.390050 | 0.0731x |
| 129 | 256 | 0.731500 | 7.476300 | 0.0978x |

The CPU performed better for these small workloads.
GPU execution overhead exceeded the benefits of parallel
execution at these tested network sizes.

These are regression benchmark measurements rather than
the final controlled performance evaluation.

## Screenshot Evidence

![Final CUDA build verification](../screenshots/final-cuda-build-verification.png)

Figure 1: Native CUDA compilation and automated verification
using the sm_86 architecture.

## Conclusion

- Native build checks passed: 88/88
- Additional regression checks passed: 46/46
- Combined CUDA checks passed: 134/134
- Failed checks: 0

CUDA compilation, propagation correctness, benchmark
execution and CSV export were successfully verified.
