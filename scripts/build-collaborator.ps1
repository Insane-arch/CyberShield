param(
    [string]$Revision = "origin/sultan-distributed-mpi"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot

Push-Location $root

try {
    $commit = git rev-parse --verify "$Revision^{commit}"

    if ($LASTEXITCODE -ne 0) {
        throw "Collaborator revision not found."
    }

    $destination = Join-Path $root (
        "out\collaborator-" + [guid]::NewGuid().ToString("N")
    )

    New-Item -ItemType Directory -Path $destination | Out-Null

    $archive = Join-Path $destination "backend.zip"

    git archive --format=zip -o $archive $commit src mpi-java scripts

    if ($LASTEXITCODE -ne 0) {
        throw "Backend extraction failed."
    }

    Expand-Archive -LiteralPath $archive -DestinationPath $destination

    $classes = Join-Path $destination "out"

    New-Item -ItemType Directory -Path $classes | Out-Null

    $sources = @(
        Get-ChildItem (Join-Path $destination "src\cybershield") `
            -Filter "*.java" -File |
            ForEach-Object FullName
    )

    Write-Host "CyberShield - Collaborator Build"
    Write-Host "Revision: $commit"
    Write-Host "Java sources: $($sources.Count)"

    javac --release 25 -encoding UTF-8 -d $classes @sources

    if ($LASTEXITCODE -ne 0) {
        throw "Collaborator compilation failed."
    }

    foreach ($name in @("WorkerServer", "MultiWorkerCoordinator")) {
        if (-not (Test-Path "$classes\cybershield\$name.class")) {
            throw "Missing class: $name"
        }
    }

    Write-Host "COLLABORATOR BUILD: PASS" -ForegroundColor Green
    Write-Host "Backend class directory: $classes"
}
finally {
    Pop-Location
}