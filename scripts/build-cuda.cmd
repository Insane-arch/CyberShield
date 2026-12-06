
@echo off
setlocal

echo CyberShield - CUDA Build and Verification
echo Muhammad Hamza Naseer - 247121
echo Sultan Majeed - 247187
echo.

rem Locate the project using this script's directory.
pushd "%~dp0.." || exit /b 1

rem Configure the Visual Studio C++ compiler environment.
set "CYBERSHIELD_VCVARS=C:\Program Files\Microsoft Visual Studio\18\Community\VC\Auxiliary\Build\vcvarsall.bat"

if not exist "%CYBERSHIELD_VCVARS%" (
    echo ERROR: C++ environment setup script was not found.
    echo Expected: %CYBERSHIELD_VCVARS%
    goto :failed
)

call "%CYBERSHIELD_VCVARS%" x64 -vcvars_ver=14.44

if errorlevel 1 goto :failed

rem Verify the C++ compiler.
where cl >nul 2>&1

if errorlevel 1 (
    echo ERROR: C++ compiler is unavailable.
    goto :failed
)

rem Verify the CUDA compiler.
where nvcc >nul 2>&1

if errorlevel 1 (
    echo ERROR: CUDA compiler is unavailable in PATH.
    goto :failed
)

rem Verify all required regression test scripts.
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

rem Create the output directory.
if not exist out mkdir out

if not exist out goto :failed

echo.
echo [1/6] Building CPU reference checks...

cl /nologo /EHsc /std:c++17 cuda\CpuReferenceChecks.cpp /Fo:out\CpuReferenceChecks.obj /Fe:out\CpuReferenceChecks.exe

if errorlevel 1 goto :failed

echo.
echo [2/6] Building CUDA containment...

nvcc -std=c++17 cuda\CudaContainment.cu -o out\CudaContainment.exe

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
