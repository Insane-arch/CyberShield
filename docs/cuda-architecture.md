
# Configurable CUDA Compilation Architecture

## Project Members

- Muhammad Hamza Naseer - 247121
- Sultan Majeed - 247187

## Implemented By

Muhammad Hamza Naseer - 247121

Date: December 6, 2026

## Objective

Introduce configurable CUDA compilation architecture
to support compatible NVIDIA GPU configurations
and eliminate the existing default architecture
deprecation warning.

## Modified File

- `scripts/build-cuda.cmd`

## Hardware Environment

| Component | Specification |
|---|---|
| GPU | NVIDIA GeForce RTX 3060 Laptop GPU |
| GPU Memory | 6 GB |
| GPU Architecture | Ampere |
| Compute Capability | 8.6 |
| CUDA Toolkit | 12.8 |
| Default Compilation Target | sm_86 |

## GPU Compute Capability

The GPU compute capability can be checked using:

```powershell
nvidia-smi --query-gpu=name,compute_cap --format=csv
```

Verified output:

```text
name, compute_cap
NVIDIA GeForce RTX 3060 Laptop GPU, 8.6
```

## Implementation

The build script accepts an optional CUDA
architecture argument.

When no argument is provided, the script selects
sm_86 as the default compilation target.

The requested architecture is checked against
the architectures supported by the installed
NVCC compiler.

Unsupported architecture arguments terminate
the build with a nonzero exit code.

## Execution Commands

### Default Architecture

```powershell
cmd.exe /c scripts\build-cuda.cmd
```

### Explicit RTX 3060 Architecture

```powershell
cmd.exe /c scripts\build-cuda.cmd sm_86
```

### Alternative Compatible Architecture

```powershell
cmd.exe /c scripts\build-cuda.cmd sm_80
```

### Invalid Architecture

```powershell
cmd.exe /c scripts\build-cuda.cmd sm_999
```

## Compiler-Supported Architectures

The installed CUDA compiler reports support for:

- sm_50
- sm_52
- sm_53
- sm_60
- sm_61
- sm_62
- sm_70
- sm_72
- sm_75
- sm_80
- sm_86
- sm_87
- sm_89
- sm_90
- sm_100
- sm_101
- sm_120

Compiler support does not guarantee compatibility
with the currently installed GPU.

## Verified Regression Results

| Test Category | sm_80 | sm_86 |
|---|---:|---:|
| CPU reference checks | 4/4 | 4/4 |
| CUDA step-count checks | 11/11 | 11/11 |
| CUDA network-size checks | 10/10 | 10/10 |
| CUDA block-size checks | 16/16 | 16/16 |
| Total | 41/41 | 41/41 |

Both compilation targets successfully completed
all automated regression checks.

Total regression check executions: 82.

Failed regression check executions: 0.

## Invalid Architecture Verification

| Parameter | Result |
|---|---|
| Requested Architecture | sm_999 |
| Architecture Validation | Rejected |
| Exit Code | 1 |
| Test Status | PASS |

The invalid architecture test passed because
the build script correctly rejected the
unsupported compilation target.

## Compiler Warning Resolution

The previous default architecture deprecation
warning was not present when compiling with
sm_80 or sm_86.

Explicit compilation architecture selection
provides better control over GPU compatibility.

## Screenshot Evidence

### GPU Compute Capability

![RTX 3060 GPU compute capability](screenshots/cuda-gpu-compute-capability.png)

**Figure 1:** GPU hardware verification confirms
compute capability 8.6 on the RTX 3060 Laptop GPU.

### Alternative Compilation Architecture

![CUDA sm_80 verification](screenshots/cuda-architecture-sm80.png)

**Figure 2:** Compilation targeting sm_80
successfully completes all 41 regression checks.

### Invalid Architecture Validation

![Invalid CUDA architecture rejection](screenshots/cuda-architecture-invalid.png)

**Figure 3:** The unsupported sm_999 architecture
is correctly rejected with exit code 1.

### Default Compilation Architecture

![CUDA sm_86 verification](screenshots/cuda-architecture-sm86.png)

**Figure 4:** The default sm_86 compilation target
successfully completes all 41 regression checks
on the RTX 3060 Laptop GPU.

## Benefits

- Configurable GPU compilation targets.
- Architecture input validation.
- RTX 3060-specific default configuration.
- Successful compilation without the previous
  architecture deprecation warning.
- Preservation of existing regression checks.
- Improved foundation for GPU benchmarking.

## Limitations

Only sm_80 and sm_86 have been execution-tested
on the current RTX 3060 Laptop GPU.

Other compiler-supported architectures have
not been execution-tested.

The build script does not automatically detect
the installed GPU architecture.

Architecture-specific performance differences
have not yet been benchmarked.

## Conclusion

Configurable CUDA compilation architecture
has been successfully implemented and verified.

Both tested architectures passed all 41 automated
regression checks, while the unsupported architecture
was correctly rejected.

## Related Documentation

- [CUDA Configuration](cuda-configuration.md)
- [CUDA Block Configuration](cuda-block-configuration.md)
- [Automated CUDA Verification](cuda-automated-testing.md)
