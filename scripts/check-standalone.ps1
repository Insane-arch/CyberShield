param(
    [Parameter(Mandatory)][string]$Release,
    [switch]$Gpu,
    [switch]$Pdf
)
$ErrorActionPreference = 'Stop'
$Release = (Resolve-Path -LiteralPath $Release).Path
$test = Join-Path (Split-Path $Release) ("Test with spaces " + [guid]::NewGuid().ToString('N').Substring(0,8))
$desktop = "$test\Portable desktop"
$worker = "$test\Portable worker"
New-Item $test -ItemType Directory | Out-Null
Write-Host "Evidence $test"
$names = @()
foreach ($line in Get-Content "$Release\SHA256SUMS.txt") {
    if ($line -notmatch '^([0-9A-Fa-f]{64})  ([A-Za-z0-9._-]+)$') { throw "Invalid checksum entry $line" }
    $expected = $Matches[1]
    $name = $Matches[2]
    $names += $name
    if ((Get-FileHash -LiteralPath "$Release\$name").Hash -ne $expected) { throw "Checksum mismatch $name" }
}
foreach ($name in 'CyberShield-Setup.exe','CyberShield-Portable.zip','CyberShield-Worker.zip','Installation-Guide.md','Release-Notes.md','Third-Party-Licenses.txt') {
    if ($name -notin $names) { throw "Missing checksum $name" }
}
Add-Type -AssemblyName System.IO.Compression.FileSystem
[IO.Compression.ZipFile]::ExtractToDirectory("$Release\CyberShield-Portable.zip",$desktop)
[IO.Compression.ZipFile]::ExtractToDirectory("$Release\CyberShield-Worker.zip",$worker)
function Test-Launcher($exe) {
    $process = Start-Process -WindowStyle Normal -FilePath $exe -ArgumentList '--smoke-test' -WorkingDirectory $test -PassThru
    $window = $null
    try {
        for ($i=0; $i -lt 60; $i++) {
            Start-Sleep -Milliseconds 500
            if ($process.HasExited) { throw "Startup failed $exe" }
            $window = Get-Process -Name ([IO.Path]::GetFileNameWithoutExtension($exe)) -ErrorAction SilentlyContinue |
                Where-Object { $_.Path -eq $exe -and $_.MainWindowTitle -like 'CyberShield*' } | Select-Object -First 1
            if ($window -and $window.Responding) { Start-Sleep -Seconds 2; break }
        }
        if (!$window -or !$window.Responding -or !$window.CloseMainWindow() -or !$process.WaitForExit(15000) -or $process.ExitCode) {
            throw "Window startup or shutdown failed $exe"
        }
        Write-Host "Launch and close passed $exe"
    } finally {
        if ($window -and !$window.HasExited) { $window.Kill() }
        if (!$process.HasExited) { $process.Kill() }
        $process.Dispose()
    }
}
function Test-Class($image,$name) {
    & "$image\runtime\bin\java.exe" '-Dcybershield.packaged=true' '-Dcybershield.standalone=true' -cp "$test\checks;$image\app\CyberShield.jar" "cybershield.$name" @args
    if ($LASTEXITCODE) { throw "$name failed" }
}
$previous = @{}
Push-Location $test
try {
    foreach ($key in 'PATH','JAVA_HOME','MPJ_HOME','CUDA_PATH','CLASSPATH','JAVA_TOOL_OPTIONS','JDK_JAVA_OPTIONS','_JAVA_OPTIONS') {
        $previous[$key] = [Environment]::GetEnvironmentVariable($key)
        [Environment]::SetEnvironmentVariable($key,$null,'Process')
    }
    $env:Path = "$env:SystemRoot\System32;$env:SystemRoot;$env:SystemRoot\System32\WindowsPowerShell\v1.0"
    & "$desktop\runtime\bin\javac.exe" -encoding UTF-8 -cp "$desktop\app\CyberShield.jar" -d "$test\checks" "$PSScriptRoot\PackagedChecks.java"
    if ($LASTEXITCODE) { throw 'Verification harness compilation failed' }
    Test-Launcher "$desktop\CyberShield.exe"
    Test-Launcher "$worker\CyberShield-Worker.exe"
    Test-Class $worker PackagedChecks worker
    Test-Class $worker ClusterChecks "$worker\app\resources\backend\out"
    if ($Gpu) { Test-Class $desktop PackagedChecks gpu } else { Test-Class $desktop PackagedChecks desktop }
    Test-Class $desktop SimulationChecks
    Test-Class $desktop CpuSchedulingChecks
    Test-Class $desktop DistributedIntegrationChecks "$desktop\app\resources\backend\out" --mpi
    Test-Class $desktop DesktopFullscreenChecks
    Test-Class $desktop HistoryReportingChecks
    if ($Pdf) { Test-Class $desktop PrintReportChecks pdf } else { Test-Class $desktop PrintReportChecks }
    if ($Gpu) { Test-Class $desktop CudaApplicationChecks config }
    $cuda = "$desktop\app\resources\out\CudaContainment.exe"
    Rename-Item -LiteralPath $cuda -NewName 'CudaContainment.disabled'
    try {
        Test-Launcher "$desktop\CyberShield.exe"
        Test-Class $desktop PackagedChecks missing
    } finally {
        Rename-Item -LiteralPath "$desktop\app\resources\out\CudaContainment.disabled" -NewName 'CudaContainment.exe'
    }
    $visible = $env:CUDA_VISIBLE_DEVICES
    try {
        $env:CUDA_VISIBLE_DEVICES = '-1'
        Test-Class $desktop PackagedChecks no-gpu
    } finally { $env:CUDA_VISIBLE_DEVICES = $visible }
    $mpi = "$desktop\app\resources\mpj\lib\mpiExp.jar"
    Rename-Item -LiteralPath $mpi -NewName 'mpiExp.disabled'
    try {
        Test-Launcher "$desktop\CyberShield.exe"
        Test-Class $desktop PackagedChecks missing-mpi
    } finally {
        Rename-Item -LiteralPath "$desktop\app\resources\mpj\lib\mpiExp.disabled" -NewName 'mpiExp.jar'
    }
    Write-Host 'Standalone checks passed'
} finally {
    Pop-Location
    foreach ($key in $previous.Keys) { [Environment]::SetEnvironmentVariable($key,$previous[$key],'Process') }
}
