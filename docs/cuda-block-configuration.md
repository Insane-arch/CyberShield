
# Configurable CUDA Block Size

## Project Members

- Muhammad Hamza Naseer - 247121
- Sultan Majeed - 247187

## Implemented By

Muhammad Hamza Naseer - 247121

Date: December 6, 2026

## Objective

Implement configurable CUDA block sizes to support
different GPU execution configurations and future
performance benchmarking.

## Modified Files

- `cuda/CudaContainment.cu`
- `scripts/check-cuda-sizes.ps1`

## Hardware Environment

| Component | Specification |
|---|---|
| GPU | NVIDIA GeForce RTX 3060 Laptop GPU |
| GPU Memory | 6 GB |
| CUDA Toolkit | 12.8 |
| Maximum Threads per Block | 1024 |

## Execution Syntax

```powershell
.\out\CudaContainment.exe [steps] [computers] [threadsPerBlock]
```

| Parameter | Default | Accepted Values |
|---|---:|---|
| Simulation Steps | 7 | 0-10000 |
| Computers | 8 | 3-10000 |
| Threads per Block | 128 | 32, 64, 128, 256, 512, 1024 |

## Implementation

The previously hardcoded block size has been replaced
with a configurable command-line parameter.

The program validates the requested configuration
against GPU hardware and compiled kernel limits.

The required number of blocks is calculated using:

```cpp
int calculateBlocks(int computers, int threadsPerBlock) {
    return (computers + threadsPerBlock - 1) / threadsPerBlock;
}
```

Each active CUDA thread processes one simulated computer.

Threads outside the network boundary return without
accessing simulation arrays.

Double buffering preserves synchronous propagation
between simulation steps.

## Verified Block Configurations

- Network computers: 129
- Simulation steps: 128
- Initially compromised: Computer 1
- Middle defence target: Computer 65

| Threads per Block | GPU Blocks | Configured Threads | Active | Unused | Result |
|---:|---:|---:|---:|---:|---|
| 32 | 5 | 160 | 129 | 31 | PASS |
| 64 | 3 | 192 | 129 | 63 | PASS |
| 128 | 2 | 256 | 129 | 127 | PASS |
| 256 | 1 | 256 | 129 | 127 | PASS |
| 512 | 1 | 512 | 129 | 383 | PASS |
| 1024 | 1 | 1024 | 129 | 895 | PASS |

## CPU and GPU Comparison

All six block configurations produced identical
final simulation states.

| Scenario | CPU | GPU | Result |
|---|---:|---:|---|
| No defence | 129 | 129 | PASS |
| Isolate Computer 1 | 1 | 1 | PASS |
| Isolate Computer 65 | 64 | 64 | PASS |
| Protect Computer 65 | 64 | 64 | PASS |

All 24 CPU/GPU scenario comparisons passed.

## Regression Verification

| Test Category | Passed | Failed |
|---|---:|---:|
| CPU reference checks | 4 | 0 |
| CUDA step-count checks | 11 | 0 |
| CUDA network-size checks | 10 | 0 |
| Total | 25 | 0 |

The CUDA build completed successfully without
breaking the existing regression tests.

## Screenshot Evidence

### 32 Threads per Block

![CUDA execution with 32 threads per block](screenshots/cuda-block-size-32.png)

**Figure 1:** Five GPU blocks containing 160 configured
threads process 129 simulated computers. All four
CPU/GPU scenario comparisons pass.

### 1024 Threads per Block

![CUDA execution with 1024 threads per block](screenshots/cuda-block-size-1024.png)

**Figure 2:** One GPU block containing 1024 configured
threads processes 129 simulated computers. The remaining
895 threads return safely without accessing simulation arrays.

### Regression Verification

![CUDA block configuration regression verification](screenshots/cuda-block-size-regression.png)

**Figure 3:** Successful CUDA compilation and execution
of all 25 existing regression checks.

## Limitations

The verified results establish simulation correctness
across different block configurations.

Configured and unused thread counts do not represent
actual GPU occupancy or hardware utilization.

Performance benchmarking and dedicated automated
block-size regression tests remain pending.

## Conclusion

Configurable CUDA block sizes have been successfully
implemented and verified on the NVIDIA RTX 3060
Laptop GPU.

All six tested configurations produced correct
simulation results.
