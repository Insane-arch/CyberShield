
@echo off

rem CyberShield - Portable CUDA Environment Setup
rem Muhammad Hamza Naseer - 247121
rem Sultan Majeed - 247187

rem Do not use SETLOCAL here because the compiler
rem environment must remain available to the caller.

echo.
echo === CUDA COMPILER ENVIRONMENT SETUP ===

rem Default to the verified MSVC toolset.
if not defined CYBERSHIELD_MSVC_VERSION (
    set "CYBERSHIELD_MSVC_VERSION=14.44"
)

rem Locate Microsoft's Visual Studio discovery utility.
set "CYBERSHIELD_VSWHERE=%ProgramFiles(x86)%\Microsoft Visual Studio\Installer\vswhere.exe"

rem Allow a manually configured environment script.
if defined CYBERSHIELD_VCVARS goto :initialize

if not exist "%CYBERSHIELD_VSWHERE%" (
    echo ERROR: Visual Studio discovery utility not found.
    echo Install Visual Studio with C++ build tools.
    exit /b 1
)

echo Detecting Visual Studio installation...

set "CYBERSHIELD_VS_PATH="

for /f "usebackq delims=" %%I in (`"%CYBERSHIELD_VSWHERE%" -latest -products * -requires Microsoft.VisualStudio.Component.VC.Tools.x86.x64 -property installationPath`) do set "CYBERSHIELD_VS_PATH=%%I"

if not defined CYBERSHIELD_VS_PATH (
    echo ERROR: No suitable Visual Studio installation found.
    exit /b 1
)

set "CYBERSHIELD_VCVARS=%CYBERSHIELD_VS_PATH%\VC\Auxiliary\Build\vcvarsall.bat"

:initialize

if not exist "%CYBERSHIELD_VCVARS%" (
    echo ERROR: Compiler environment script not found.
    echo Expected: "%CYBERSHIELD_VCVARS%"
    exit /b 1
)

echo Visual Studio environment:
echo "%CYBERSHIELD_VCVARS%"
echo.
echo Requested MSVC toolset: %CYBERSHIELD_MSVC_VERSION%
echo Target platform: x64
echo.

call "%CYBERSHIELD_VCVARS%" x64 -vcvars_ver=%CYBERSHIELD_MSVC_VERSION%

if errorlevel 1 (
    echo ERROR: Compiler environment initialization failed.
    exit /b 1
)

rem Verify Microsoft C++ compiler availability.
where cl >nul 2>&1

if errorlevel 1 (
    echo ERROR: Microsoft C++ compiler unavailable.
    exit /b 1
)

echo.
echo Microsoft C++ compiler: PASS
where cl

rem Verify CUDA compiler availability.
where nvcc >nul 2>&1

if errorlevel 1 (
    echo ERROR: CUDA compiler unavailable in PATH.
    exit /b 1
)

echo.
echo CUDA compiler: PASS
where nvcc

echo.
echo === CUDA COMPILER VERSION ===
nvcc --version

if errorlevel 1 (
    echo ERROR: CUDA compiler version check failed.
    exit /b 1
)

echo.
echo ================================================
echo Visual Studio detection: PASS
echo Compiler initialization: PASS
echo C++ compiler availability: PASS
echo CUDA compiler availability: PASS
echo ================================================
echo CUDA ENVIRONMENT SETUP PASSED

exit /b 0
