
# CUDA Device Information Utility

## Project Members

- Muhammad Hamza Naseer - 247121
- Sultan Majeed - 247187

## Implemented By

Muhammad Hamza Naseer - 247121

Date: December 6, 2026

## Objective

Implement a dedicated GPU hardware information
utility using the CUDA Runtime API.

The utility retrieves hardware specifications,
memory information and parallel execution limits
to support CyberShield configuration and performance
benchmarking.

## Implementation Files

| File | Responsibility |
|---|---|
| cuda/CudaDeviceInfo.cu | GPU hardware information retrieval |
| scripts/build-cuda-device-info.cmd | Automated compilation and execution |

## CUDA Runtime API Functions

| Function | Purpose |
|---|---|
| cudaGetDeviceCount | Detect available CUDA devices |
| cudaGetDeviceProperties | Retrieve GPU specifications |
| cudaSetDevice | Select a CUDA device |
| cudaMemGetInfo | Retrieve available and total memory |
| cudaRuntimeGetVersion | Retrieve CUDA runtime version |
| cudaDriverGetVersion | Retrieve supported CUDA driver API version |

## Build and Execution

Compile and execute the utility using:

```powershell
cmd.exe /c scripts\build-cuda-device-info.cmd
```

Execute the previously compiled utility using:

```powershell
.\out\CudaDeviceInfo.exe
```

## Verified GPU Specifications

| Component | Verified Value |
|---|---|
| CUDA Devices Detected | 1 |
| GPU Model | NVIDIA GeForce RTX 3060 Laptop GPU |
| Compute Capability | 8.6 |
| Compilation Architecture | sm_86 |
| CUDA Runtime Version | 12.8 |
| CUDA Driver API Version | 13.5 |
| Global GPU Memory | 6.00 GiB |
| Memory Bus Width | 192 bits |
| L2 Cache | 3.00 MiB |
| Shared Memory per Block | 48 KiB |
| Constant Memory | 64 KiB |

## GPU Memory Snapshot

The following memory values were recorded during
the initial verification run.

| Memory Parameter | Observed Value |
|---|---:|
| Available Memory | 5130.00 MiB |
| Used Memory | 1013.50 MiB |
| Memory Usage | 16.50% |

These values represent a runtime snapshot and may
change depending on GPU activity and running applications.

## Parallel Execution Specifications

| Parameter | Verified Value |
|---|---:|
| Streaming Multiprocessors | 30 |
| Warp Size | 32 |
| Maximum Threads per Block | 1024 |
| Maximum Threads per SM | 1536 |
| Registers per Block | 65536 |
| Theoretical Resident Thread Limit | 46080 |

The theoretical resident thread limit is calculated as:

```text
Streaming Multiprocessors x Maximum Threads per SM

30 x 1536 = 46080 threads
```

Actual resident threads depend on kernel resource
requirements, register usage, shared memory usage
and execution configuration.

## GPU Execution Dimensions

| Dimension | Maximum Supported Value |
|---|---|
| Block X | 1024 |
| Block Y | 1024 |
| Block Z | 64 |
| Grid X | 2147483647 |
| Grid Y | 65535 |
| Grid Z | 65535 |

The individual block dimension limits remain subject
to the maximum total threads per block.

## CUDA Capabilities

| Capability | Result |
|---|---|
| Concurrent Kernels | Supported |
| Unified Addressing | Supported |
| Managed Memory | Supported |
| Asynchronous Copy Engines | 1 |
| Integrated GPU | No |

## CyberShield Block Configuration Support

| Threads per Block | Hardware Support |
|---:|---|
| 32 | Supported |
| 64 | Supported |
| 128 | Supported |
| 256 | Supported |
| 512 | Supported |
| 1024 | Supported |

All six configurations are supported by the
detected GPU hardware.

Kernel-specific execution limits are validated
separately by the CUDA containment implementation.

## Automated Build Verification

| Verification Stage | Result |
|---|---|
| C++ Compiler Initialization | PASS |
| CUDA Compiler Availability | PASS |
| Source Compilation | PASS |
| GPU Information Retrieval | PASS |

| Summary | Result |
|---|---:|
| Total Stages | 4 |
| Passed | 4 |
| Failed | 0 |
| Exit Code | 0 |

The automated build and execution completed successfully.

## Screenshot Evidence

### GPU Memory Specifications

![CUDA GPU memory specifications](screenshots/cuda-device-memory-specifications.png)

**Figure 1:** CUDA Runtime API retrieves GPU identification,
compute capability, memory capacity and cache specifications.

### GPU Parallel Execution Capabilities

![CUDA parallel execution capabilities](screenshots/cuda-device-parallel-capabilities.png)

**Figure 2:** GPU parallel execution limits and supported
CUDA capabilities are successfully retrieved.

The RTX 3060 supports all six CyberShield block
configurations at the hardware level.

### Automated Build Verification

![CUDA device information build verification](screenshots/cuda-device-info-build-verification.png)

**Figure 3:** All four automated build verification
stages complete successfully with zero failures
and exit code 0.

## Relevance to Parallel and Distributed Computing

The utility provides hardware information relevant
to GPU parallel computing, including:

- Streaming multiprocessor availability.
- Thread and block execution limits.
- Warp-based execution.
- GPU memory hierarchy.
- Concurrent kernel support.
- Theoretical parallel execution capacity.

These specifications provide context for upcoming
CPU and GPU performance comparisons.

## Limitations

The utility reports hardware capabilities rather than
measured application performance.

The theoretical resident thread limit does not
represent measured occupancy.

The build script currently uses a machine-specific
Visual Studio installation path and sm_86 compilation
architecture.

Portable compiler detection remains a future improvement.

## Conclusion

The CUDA device information utility successfully
retrieves GPU hardware and execution specifications
from the NVIDIA RTX 3060 Laptop GPU.

All four automated build verification stages passed.

## Related Documentation

- [CUDA Architecture](cuda-architecture.md)
- [CUDA Block Configuration](cuda-block-configuration.md)
- [Automated CUDA Verification](cuda-automated-testing.md)
