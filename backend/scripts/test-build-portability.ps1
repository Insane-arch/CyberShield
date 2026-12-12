param([switch]$CoreOnly)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
$tempRoot = (Resolve-Path -LiteralPath ([IO.Path]::GetTempPath())).ProviderPath
$workspace = Join-Path $tempRoot ("CyberShield build check " + [guid]::NewGuid().ToString("N"))
$null = New-Item -ItemType Directory -Path $workspace
Push-Location -LiteralPath $tempRoot

try {
    foreach ($directory in @("src", "mpi-java", "scripts")) {
        Copy-Item -LiteralPath (Join-Path $projectRoot $directory) -Destination $workspace -Recurse
    }

    $buildScript = Join-Path $workspace "scripts\build-mpj.ps1"
    $classes = Join-Path $workspace "compiled classes"
    if (!$CoreOnly) {
        & powershell.exe -NoProfile -ExecutionPolicy Bypass -File $buildScript -OutputDirectory $classes
        if ($LASTEXITCODE -ne 0) {
            throw "Full build from a workspace containing spaces returned exit code $LASTEXITCODE."
        }
        foreach ($class in @("cybershield\WorkerServer.class", "mpi\cybershieldmpi\BatchSimulation.class")) {
            if (!(Test-Path -LiteralPath (Join-Path $classes $class) -PathType Leaf)) {
                throw "Class $class is missing after the full build."
            }
        }

        $launcher = Join-Path $workspace "scripts\run-mpj.ps1"
        $result = & powershell.exe -NoProfile -ExecutionPolicy Bypass -File $launcher -Program BatchSimulation -Ranks 3 -ClassDirectory $classes
        $code = $LASTEXITCODE
        $result | Write-Host
        if ($code -ne 0 -or ($result -join [Environment]::NewLine) -notmatch 'batch results match local and expected totals') {
            throw "MPJ batch launch from the spaced class path failed (exit $code)."
        }
    }

    $mpjHome = $env:MPJ_HOME
    try {
        Remove-Item Env:MPJ_HOME -ErrorAction SilentlyContinue
        $workerHashes = foreach ($name in @("first core build", "second core build")) {
            $coreClasses = Join-Path $workspace $name
            & powershell.exe -NoProfile -ExecutionPolicy Bypass -File $buildScript -CoreOnly -OutputDirectory $coreClasses | Out-Host
            if ($LASTEXITCODE -ne 0) {
                throw "Core-only build without MPJ_HOME returned exit code $LASTEXITCODE."
            }
            $workerClass = Join-Path $coreClasses "cybershield\WorkerServer.class"
            if (!(Test-Path -LiteralPath $workerClass -PathType Leaf)) {
                throw "Core worker class is missing after the core-only build."
            }
            if (Test-Path -LiteralPath (Join-Path $coreClasses "mpi")) {
                throw "Core-only build created an MPJ output directory."
            }
            (Get-FileHash -LiteralPath $workerClass).Hash
        }
    } finally {
        $env:MPJ_HOME = $mpjHome
    }
    if ($workerHashes[0] -ne $workerHashes[1]) {
        throw "Repeated clean builds produced different WorkerServer classes."
    }

    $incompleteMpj = Join-Path $workspace "incomplete mpj"
    $lib = Join-Path $incompleteMpj "lib"
    $failureClasses = Join-Path $workspace "failed build"
    $null = New-Item -ItemType Directory -Path $lib
    try {
        $env:MPJ_HOME = $incompleteMpj
        foreach ($jar in @("mpj.jar", "starter.jar")) {
            $output = & powershell.exe -NoProfile -ExecutionPolicy Bypass -File $buildScript -OutputDirectory $failureClasses
            $code = $LASTEXITCODE
            $output | Write-Host
            $diagnostic = [regex]::Escape((Join-Path $lib $jar))
            if ($code -ne 1 -or ($output -join [Environment]::NewLine) -notmatch "BUILD FAIL: MPJ (library|launcher) not found: $diagnostic") {
                throw "Expected exit code 1 and a missing $jar diagnostic. Exit code: $code."
            }
            if (Test-Path -LiteralPath $failureClasses) {
                throw "Build created output even though $jar is missing."
            }
            # Satisfy the existence check so the next missing library is diagnosed.
            $null = New-Item -ItemType File -Path (Join-Path $lib $jar)
        }
    } finally {
        $env:MPJ_HOME = $mpjHome
    }
} finally {
    Pop-Location
    $resolved = (Resolve-Path -LiteralPath $workspace).ProviderPath
    if ($resolved -ne $workspace) {
        throw "Unexpected build check directory. Preserved files at $resolved."
    }
    Remove-Item -LiteralPath $resolved -Recurse -Force
}
