
# Portable CUDA Build Environment

## Project Members

- Muhammad Hamza Naseer - 247121
- Sultan Majeed - 247187

## Implemented By

Muhammad Hamza Naseer - 247121

Date: December 6, 2026

## Objective

Implement automatic Visual Studio compiler detection
and centralize CUDA environment initialization.

Remove machine-specific Visual Studio installation
paths from the primary CUDA build scripts.

Expand the automated regression suite to include
all dedicated CUDA utility function checks.

## Implementation Files

| File | Responsibility |
|---|---|
| scripts/setup-cuda-env.cmd | Automatic compiler detection and initialization |
| scripts/build-cuda.cmd | CUDA compilation and integrated regression testing |
| scripts/build-cuda-device-info.cmd | GPU information compilation and execution |
| cuda/CudaUtilsChecks.cu | Dedicated CUDA utility function tests |

## Previous Build Environment

The previous CUDA build scripts required a hardcoded
Visual Studio installation path.

This approach created machine-specific dependencies
and required manual modification when Visual Studio
was installed in a different directory.

## Portable Compiler Detection

The updated environment setup script uses Microsoft's
vswhere.exe utility to locate Visual Studio installations
containing the required C++ compiler components.

The detected installation path is used to locate
vcvarsall.bat and initialize the x64 compiler environment.

The environment setup script intentionally avoids
SETLOCAL so that compiler environment variables
remain available to calling build scripts.

## Build Architecture

```mermaid
flowchart TD
    A[Build Scripts] --> B[setup-cuda-env.cmd]
    B --> C[Visual Studio Discovery]
    C --> D[Compiler Initialization]
    D --> E[C++ Compiler Verification]
    E --> F[CUDA Compiler Verification]
    F --> G[Source Compilation]
    G --> H[Automated Verification]
```

## Detected Compiler Environment

| Component | Verified Value |
|---|---|
| Visual Studio Edition | Community 2026 |
| Visual Studio Version | 18.12.1 |
| MSVC Toolset | 14.44.35207 |
| CUDA Toolkit | 12.8 |
| NVCC Version | 12.8.93 |
| Target Platform | x64 |
| GPU Compilation Target | sm_86 |

## Environment Configuration

The environment setup script supports optional
configuration through environment variables.

| Variable | Purpose |
|---|---|
| CYBERSHIELD_VCVARS | Override Visual Studio environment script path |
| CYBERSHIELD_MSVC_VERSION | Override requested MSVC toolset version |

The default MSVC toolset is 14.44 because it has
been successfully verified with the installed
CUDA 12.8 compiler.

## Execution Commands

### Verify Compiler Environment

```powershell
cmd.exe /c scripts\setup-cuda-env.cmd
```

### Build and Verify CUDA Containment

```powershell
cmd.exe /c scripts\build-cuda.cmd
```

### Build GPU Information Utility

```powershell
cmd.exe /c scripts\build-cuda-device-info.cmd
```

### Select Alternative Compilation Architecture

```powershell
cmd.exe /c scripts\build-cuda.cmd sm_80
```

### Test Invalid Architecture

```powershell
cmd.exe /c scripts\build-cuda.cmd sm_999
```

## Compiler Detection Verification

| Verification | Result |
|---|---|
| Visual Studio Detection | PASS |
| Compiler Initialization | PASS |
| C++ Compiler Availability | PASS |
| CUDA Compiler Availability | PASS |
| Exit Code | 0 |

## Main Build Integration

The main CUDA build script calls the shared compiler
environment setup script before compiling source files.

Both the Microsoft C++ compiler and CUDA compiler
remain available to the calling build process.

Compiler environment inheritance was successfully
verified.

## GPU Information Build Integration

The GPU information build script also uses the
shared compiler environment setup.

| Verification Stage | Result |
|---|---|
| C++ Compiler Initialization | PASS |
| CUDA Compiler Availability | PASS |
| Source Compilation | PASS |
| GPU Information Retrieval | PASS |
| Total Stages | 4/4 |
| Exit Code | 0 |

## Architecture Validation

The main build script preserves configurable
CUDA compilation architecture selection.

| Architecture | Expected Exit Code | Actual Exit Code | Result |
|---|---:|---:|---|
| sm_86 | 0 | 0 | PASS |
| sm_999 | 1 | 1 | PASS |

The unsupported compilation architecture was
correctly rejected.

## Integrated Build Stages

The main CUDA build script now executes nine stages.

| Stage | Responsibility |
|---:|---|
| 1 | Compile CPU reference checks |
| 2 | Compile CUDA containment simulation |
| 3 | Compile CUDA utility checks |
| 4 | Execute CPU reference checks |
| 5 | Execute CUDA step-count checks |
| 6 | Execute CUDA network-size checks |
| 7 | Execute CUDA block-size checks |
| 8 | Execute CUDA utility function checks |
| 9 | Verify fatal CUDA error handling |

## Automated Regression Results

| Test Category | Total | Passed | Failed |
|---|---:|---:|---:|
| CPU Reference Checks | 4 | 4 | 0 |
| CUDA Step Checks | 11 | 11 | 0 |
| CUDA Network Size Checks | 10 | 10 | 0 |
| CUDA Block Size Checks | 16 | 16 | 0 |
| CUDA Utility Checks | 39 | 39 | 0 |
| Fatal Error Handling | 1 | 1 | 0 |
| Total | 81 | 81 | 0 |

All 81 automated checks completed successfully
during a single integrated build execution.

## Regression Suite Growth

| Development Stage | Automated Checks |
|---|---:|
| Initial Regression Suite | 25 |
| Block Configuration Integration | 41 |
| Utility Function Integration | 81 |

The latest integration adds 40 checks to the
previous regression suite.

Percentage increase in test count:

```text
((81 - 41) / 41) x 100 = 97.56%
```

This represents an increase in the number of
automated checks, not measured source code coverage.

## Fatal Error-Handling Automation

The build script executes the utility test program
in its intentional error-testing mode.

The output is redirected to:

```text
out/cuda-error-handler-test.log
```

The verification checks both the expected exit
code of 1 and the expected CUDA error message.

| Verification | Result |
|---|---|
| Expected Exit Code | 1 |
| Actual Exit Code | 1 |
| Expected Error Message | Detected |
| Fatal Error Handling | PASS |
| Overall Build Exit Code | 0 |

The intentional CUDA error does not cause the
overall regression build to fail.

The generated log is a local build artifact
and is not intended for version control.

## Screenshot Evidence

### Automatic Compiler Detection

![Automatic CUDA compiler detection](screenshots/cuda-portable-compiler-detection.png)

**Figure 1:** Automatic Visual Studio installation
detection and successful initialization of the
Microsoft C++ and CUDA compiler environments.

### Integrated Regression Verification

![Integrated CUDA regression verification](screenshots/cuda-portable-regression-verification.png)

**Figure 2:** All nine build stages and 81 automated
regression checks complete successfully with zero
failures and overall exit code 0.

### GPU Information Build

![Portable CUDA device information build](screenshots/cuda-portable-device-info-build.png)

**Figure 3:** The GPU information utility successfully
inherits the automatically configured compiler
environment and completes all four build stages.

### Invalid Architecture Rejection

![Invalid CUDA architecture rejection](screenshots/cuda-portable-invalid-architecture.png)

**Figure 4:** The unsupported sm_999 compilation
architecture is correctly rejected with exit code 1.

## Benefits

- Automatic Visual Studio installation detection.
- Reduced machine-specific path dependencies.
- Centralized compiler environment initialization.
- Consistent configuration across CUDA builds.
- Single-command regression verification.
- Expanded automated test suite.
- Improved build maintainability.
- Simplified project setup for collaborators.

## Limitations

The compiler detection system has been verified
on the current development laptop only.

Cross-machine compatibility remains unverified.

The selected MSVC toolset must be installed and
compatible with the available CUDA Toolkit.

The GPU information build currently targets sm_86.

The main build summary uses fixed test counts
rather than dynamically aggregating test results.

The environment detection system does not
automatically install missing dependencies.

## Conclusion

Automatic Visual Studio compiler detection has
been successfully integrated into both primary
CyberShield CUDA build scripts.

All nine integrated build stages completed
successfully.

The expanded regression suite passed all 81
automated checks with zero failures and overall
exit code 0.

## Related Documentation

- [CUDA Architecture](cuda-architecture.md)
- [CUDA Device Information](cuda-device-information.md)
- [Shared CUDA Utilities](cuda-utilities.md)
- [Automated CUDA Verification](cuda-automated-testing.md)
