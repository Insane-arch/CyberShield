
@echo off
setlocal

echo CyberShield - CUDA Build and Verification
echo Muhammad Hamza Naseer - 247121
echo Sultan Majeed - 247187
echo.

rem Locate the project root.
pushd "%~dp0.." || exit /b 1

rem Default compilation architecture.
set "CUDA_ARCH=sm_86"

rem Accept an optional architecture argument.
if not "%~1"=="" set "CUDA_ARCH=%~1"

if not "%~2"=="" (
    echo ERROR: Too many arguments.
    echo Usage: build-cuda.cmd [architecture]
    goto :failed
)

rem Verify reusable environment setup script.
if not exist scripts\setup-cuda-env.cmd (
    echo ERROR: CUDA environment setup script is missing.
    goto :failed
)

rem Automatically detect and initialize compiler tools.
call scripts\setup-cuda-env.cmd

if errorlevel 1 goto :failed

rem Verify compiler environment inheritance.
echo.
echo === COMPILER ENVIRONMENT VERIFICATION ===

where cl >nul 2>&1

if errorlevel 1 (
    echo ERROR: C++ compiler environment was not inherited.
    goto :failed
)

echo C++ compiler environment: PASS

where nvcc >nul 2>&1

if errorlevel 1 (
    echo ERROR: CUDA compiler environment was not inherited.
    goto :failed
)

echo CUDA compiler environment: PASS

rem Validate the selected CUDA architecture.
echo.
echo === CUDA ARCHITECTURE CONFIGURATION ===
echo Requested architecture: %CUDA_ARCH%

nvcc --list-gpu-code | findstr /x /l /c:"%CUDA_ARCH%" >nul

if errorlevel 1 (
    echo ERROR: Unsupported CUDA architecture: %CUDA_ARCH%
    echo.
    echo Supported architectures:
    nvcc --list-gpu-code
    goto :failed
)

echo Architecture validation: PASS
echo Selected CUDA architecture: %CUDA_ARCH%

rem Verify required regression test scripts.
if not exist scripts\check-cuda-steps.ps1 (
    echo ERROR: Step-count check script is missing.
    goto :failed
)

if not exist scripts\check-cuda-sizes.ps1 (
    echo ERROR: Network-size check script is missing.
    goto :failed
)

if not exist scripts\check-cuda-blocks.ps1 (
    echo ERROR: Block-size check script is missing.
    goto :failed
)

rem Prepare output directory.
if not exist out mkdir out

if not exist out goto :failed

echo.
echo [1/6] Building CPU reference checks...

cl /nologo /EHsc /std:c++17 cuda\CpuReferenceChecks.cpp /Fo:out\CpuReferenceChecks.obj /Fe:out\CpuReferenceChecks.exe

if errorlevel 1 goto :failed

echo.
echo [2/6] Building CUDA containment...
echo Compilation target: %CUDA_ARCH%

nvcc -std=c++17 -arch=%CUDA_ARCH% cuda\CudaContainment.cu -o out\CudaContainment.exe

if errorlevel 1 goto :failed

echo.
echo [3/6] Running CPU reference checks...

out\CpuReferenceChecks.exe

if errorlevel 1 goto :failed

echo.
echo [4/6] Running CUDA step-count checks...

powershell -NoProfile -ExecutionPolicy Bypass -File scripts\check-cuda-steps.ps1

if errorlevel 1 goto :failed

echo.
echo [5/6] Running CUDA network-size checks...

powershell -NoProfile -ExecutionPolicy Bypass -File scripts\check-cuda-sizes.ps1

if errorlevel 1 goto :failed

echo.
echo [6/6] Running CUDA block-size checks...

powershell -NoProfile -ExecutionPolicy Bypass -File scripts\check-cuda-blocks.ps1

if errorlevel 1 goto :failed

echo.
echo ================================================
echo             VERIFICATION SUMMARY
echo ================================================
echo Compiler setup:       AUTOMATIC
echo Environment inheritance: PASS
echo CUDA architecture:    %CUDA_ARCH%
echo CPU reference:        4 scenario checks passed
echo CUDA step counts:    11 command-line checks passed
echo CUDA network sizes:  10 command-line checks passed
echo CUDA block sizes:    16 command-line checks passed
echo ------------------------------------------------
echo Total checks:        41
echo Passed:              41
echo Failed:               0
echo ================================================
echo.
echo BUILD AND VERIFICATION PASSED

popd
endlocal
exit /b 0

:failed

echo.
echo ================================================
echo BUILD OR VERIFICATION FAILED
echo Resolve the error above before continuing.
echo ================================================

popd
endlocal
exit /b 1
