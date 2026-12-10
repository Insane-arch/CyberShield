$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot

$javac = (Get-Command javac.exe -ErrorAction Stop).Source

$sourceDirectory = Join-Path $root "src\cybershield"

$sources = @(
    Get-ChildItem -LiteralPath $sourceDirectory -Filter "*.java" -File |
    ForEach-Object FullName
)

if ($sources.Count -eq 0) {
    throw "No Java source files found."
}

$output = Join-Path $root (
    "out\desktop-" + [guid]::NewGuid().ToString("N")
)

New-Item -ItemType Directory -Path $output -Force | Out-Null

Write-Host "CyberShield - Desktop Build"
Write-Host "Muhammad Hamza Naseer - 247121"
Write-Host "Sources: $($sources.Count)"

& $javac --release 21 -encoding UTF-8 -d $output @sources

if ($LASTEXITCODE -ne 0) {
    throw "Desktop compilation failed."
}

$mainClass = Join-Path $output "cybershield\CyberShieldGUI.class"

if (-not (Test-Path -LiteralPath $mainClass)) {
    throw "Main application class missing."
}

$count = @(
    Get-ChildItem -LiteralPath $output -Recurse -Filter "*.class"
).Count

Write-Host "Compiled classes: $count"
Write-Host "DESKTOP BUILD: PASS" -ForegroundColor Green
Write-Host "Class directory: $output"
Write-Host ('Launch: java -cp "' + $output + '" cybershield.CyberShieldGUI')

exit 0