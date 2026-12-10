param(
    [string]$ClassDirectory
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot

$java = (Get-Command java.exe -ErrorAction Stop).Source

if (-not $ClassDirectory) {
    $build = Get-ChildItem `
        -LiteralPath (Join-Path $root "out") `
        -Directory -Filter "desktop-*" |
        Sort-Object LastWriteTime -Descending |
        Where-Object {
            Test-Path (Join-Path $_.FullName "cybershield\CyberShieldGUI.class")
        } |
        Select-Object -First 1

    if (-not $build) {
        throw "Run scripts/build-desktop.ps1 first."
    }

    $ClassDirectory = $build.FullName
}

$ClassDirectory = (Resolve-Path -LiteralPath $ClassDirectory).Path

if (-not (Test-Path (Join-Path $ClassDirectory "cybershield\CyberShieldGUI.class"))) {
    throw "Main application class not found."
}

Write-Host "CyberShield - Desktop Launcher"
Write-Host "Muhammad Hamza Naseer - 247121"
Write-Host "Class directory: $ClassDirectory"

foreach ($binary in @("CudaContainment.exe", "CudaDeviceInfo.exe")) {
    if (Test-Path (Join-Path $root "out\$binary")) {
        Write-Host "$binary : AVAILABLE" -ForegroundColor Green
    }
    else {
        Write-Warning "$binary is unavailable."
    }
}

Push-Location $root

try {
    & $java -cp $ClassDirectory cybershield.CyberShieldGUI
    $result = $LASTEXITCODE
}
finally {
    Pop-Location
}

exit $result