param([switch]$CoreOnly)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
$tempRoot = (Resolve-Path -LiteralPath ([IO.Path]::GetTempPath())).ProviderPath
$workspace = Join-Path $tempRoot ("CyberShield build check " + [guid]::NewGuid().ToString("N"))
$null = New-Item -ItemType Directory -Path $workspace

try {
    foreach ($directory in @("src", "mpi-java", "scripts")) {
        Copy-Item -LiteralPath (Join-Path $projectRoot $directory) -Destination $workspace -Recurse
    }

    $buildScript = Join-Path $workspace "scripts\build-mpj.ps1"
    $classes = Join-Path $workspace "compiled classes"
    $buildArguments = @("-OutputDirectory", $classes)
    if ($CoreOnly) {
        $buildArguments += "-CoreOnly"
    }

    & powershell.exe -NoProfile -ExecutionPolicy Bypass -File $buildScript @buildArguments
    if ($LASTEXITCODE -ne 0) {
        throw "Build from a workspace containing spaces returned exit code $LASTEXITCODE."
    }
    if (!(Test-Path -LiteralPath (Join-Path $classes "cybershield\WorkerServer.class") -PathType Leaf)) {
        throw "Core worker class is missing after the build."
    }
    $mpjClass = Join-Path $classes "mpi\cybershieldmpi\BatchSimulation.class"
    if (!$CoreOnly -and !(Test-Path -LiteralPath $mpjClass -PathType Leaf)) {
        throw "MPJ batch class is missing after the build."
    }
} finally {
    $resolved = (Resolve-Path -LiteralPath $workspace).ProviderPath
    if ($resolved -ne $workspace) {
        throw "Unexpected build check directory. Preserved files at $resolved."
    }
    Remove-Item -LiteralPath $resolved -Recurse -Force
}
