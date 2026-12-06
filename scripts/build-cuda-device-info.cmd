
@echo off
setlocal

echo ================================================
echo CyberShield - CUDA Device Information Build
echo Muhammad Hamza Naseer - 247121
echo Sultan Majeed - 247187
echo ================================================
echo.

rem Locate the project root.
pushd "%~dp0.." || exit /b 1

rem Verify reusable compiler setup script.
if not exist scripts\setup-cuda-env.cmd (
    echo ERROR: CUDA environment setup script is missing.
    goto :failed
)

echo [1/4] Automatically detecting compiler environment...

call scripts\setup-cuda-env.cmd

if errorlevel 1 goto :failed

rem Verify compiler environment inheritance.
where cl >nul 2>&1

if errorlevel 1 (
    echo ERROR: C++ compiler environment was not inherited.
    goto :failed
)

where nvcc >nul 2>&1

if errorlevel 1 (
    echo ERROR: CUDA compiler environment was not inherited.
    goto :failed
)

echo.
echo Compiler environment inheritance: PASS

echo.
echo [2/4] Preparing build environment...

if not exist cuda\CudaDeviceInfo.cu (
    echo ERROR: CUDA device information source is missing.
    goto :failed
)

if not exist cuda\CudaUtils.h (
    echo ERROR: Shared CUDA utility header is missing.
    goto :failed
)

if not exist out mkdir out

if not exist out goto :failed

echo.
echo [3/4] Compiling CUDA device information utility...

nvcc -std=c++17 -arch=sm_86 cuda\CudaDeviceInfo.cu -o out\CudaDeviceInfo.exe

if errorlevel 1 goto :failed

if not exist out\CudaDeviceInfo.exe (
    echo ERROR: Expected executable was not generated.
    goto :failed
)

echo Compilation successful.

echo.
echo [4/4] Retrieving GPU hardware information...
echo.

out\CudaDeviceInfo.exe

if errorlevel 1 goto :failed

echo.
echo ================================================
echo             BUILD SUMMARY
echo ================================================
echo Compiler setup:             AUTOMATIC
echo Environment inheritance:    PASS
echo C++ compiler initialization: PASS
echo CUDA compiler availability: PASS
echo Source compilation:         PASS
echo GPU information retrieval:  PASS
echo ------------------------------------------------
echo Total stages: 4
echo Passed:       4
echo Failed:       0
echo ================================================
echo.
echo GPU DEVICE INFORMATION BUILD PASSED

popd
endlocal
exit /b 0

:failed

echo.
echo ================================================
echo GPU DEVICE INFORMATION BUILD FAILED
echo Resolve the error above before continuing.
echo ================================================

popd
endlocal
exit /b 1
