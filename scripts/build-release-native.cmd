@echo off
setlocal
cd /d "%~dp0.." || exit /b 1
if "%~1"=="" exit /b 1
set "dest=%~f1"
if not exist "%dest%" mkdir "%dest%" || exit /b 1
call scripts\setup-cuda-env.cmd || exit /b 1
cl /nologo /MT /EHsc /std:c++17 cuda\CpuReferenceChecks.cpp /Fo:"%dest%\CpuReferenceChecks.obj" /Fe:"%dest%\CpuReferenceChecks.exe" || exit /b 1
for %%P in (CudaDeviceInfo CudaUtilsChecks CudaContainment) do (
    nvcc --cudart static -Xcompiler /MT -std=c++17 -arch=all-major cuda\%%P.cu -o "%dest%\%%P.exe" || exit /b 1
)
for %%P in ("%dest%\*.exe") do (
    dumpbin /dependents "%%P" >"%%P.imports" || exit /b 1
    findstr /i /r "\.dll$" "%%P.imports" | findstr /v /i "KERNEL32.dll" && exit /b 1
)
exit /b 0
