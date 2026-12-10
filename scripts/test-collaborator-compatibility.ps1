param(
    [string]$DesktopClasses,
    [string]$BackendClasses,
    [switch]$Mpi
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$out = Join-Path $root "out"

if (-not $DesktopClasses) {
    $desktop = Get-ChildItem -LiteralPath $out `
        -Directory -Filter "desktop-*" |
        Sort-Object LastWriteTime -Descending |
        Where-Object {
            Test-Path (Join-Path $_.FullName `
                "cybershield\DistributedIntegrationChecks.class")
        } |
        Select-Object -First 1

    if (-not $desktop) {
        throw "Build the desktop application first."
    }

    $DesktopClasses = $desktop.FullName
}

if (-not $BackendClasses) {
    $backend = Get-ChildItem -LiteralPath $out `
        -Directory -Filter "collaborator-*" |
        Sort-Object LastWriteTime -Descending |
        Where-Object {
            Test-Path (Join-Path $_.FullName `
                "out\cybershield\MultiWorkerCoordinator.class")
        } |
        Select-Object -First 1

    if (-not $backend) {
        throw "Build the collaborator backend first."
    }

    $BackendClasses = Join-Path $backend.FullName "out"
}

$DesktopClasses = (Resolve-Path -LiteralPath $DesktopClasses).Path
$BackendClasses = (Resolve-Path -LiteralPath $BackendClasses).Path

if ($DesktopClasses -eq $BackendClasses) {
    throw "Desktop and backend class directories must remain separate."
}

$required = @(
    "CoordinatorClient",
    "MultiWorkerCoordinator",
    "WorkerServer"
)

foreach ($name in $required) {
    $file = Join-Path $BackendClasses "cybershield\$name.class"

    if (-not (Test-Path $file)) {
        throw "Missing backend class: $name"
    }
}

$arguments = @(
    $BackendClasses
)

if ($Mpi) {
    if (-not $env:MPJ_HOME) {
        throw "MPJ_HOME is not configured."
    }

    if (-not (Test-Path (Join-Path $env:MPJ_HOME "lib\starter.jar"))) {
        throw "MPJ starter.jar is missing."
    }

    if (-not (Test-Path (Join-Path $BackendClasses `
        "mpi\cybershieldmpi\BatchSimulation.class"))) {
        throw "Collaborator MPI classes are missing."
    }

    $arguments += "--mpi"
}

Write-Host "CyberShield - Cross-Branch Compatibility"
Write-Host "Desktop classes: $DesktopClasses"
Write-Host "Backend classes: $BackendClasses"
Write-Host "MPI enabled: $Mpi"

$timer = [Diagnostics.Stopwatch]::StartNew()

Push-Location $root

try {
    & java -cp $DesktopClasses `
        cybershield.DistributedIntegrationChecks @arguments

    $result = $LASTEXITCODE

    if ($result -ne 0) {
        throw "Compatibility verification failed."
    }
}
finally {
    Pop-Location
    $timer.Stop()
}

Write-Host "Elapsed: $($timer.ElapsedMilliseconds) ms"
Write-Host "CROSS-BRANCH COMPATIBILITY: PASS" -ForegroundColor Green