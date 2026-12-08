# Project members:
# Muhammad Hamza Naseer - 247121
# Sultan Majeed - 247187
#
# Implementation: Sultan Majeed

param(
    [string]$OutputDirectory = "out",
    [switch]$CoreOnly
)

$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot
$coreSourceDirectory = Join-Path $projectRoot "src\cybershield"
$mpjSourceDirectory = Join-Path $projectRoot "mpi-java\src"
$coreOutput = if ([IO.Path]::IsPathRooted($OutputDirectory)) {
    [IO.Path]::GetFullPath($OutputDirectory)
} else {
    [IO.Path]::GetFullPath((Join-Path $projectRoot $OutputDirectory))
}
$mpjOutput = Join-Path $coreOutput "mpi"

Write-Host "CyberShield - Java and MPJ Build"
Write-Host "Muhammad Hamza Naseer - 247121"
Write-Host "Sultan Majeed - 247187"
Write-Host ""

try {
    $compiler = Get-Command javac -CommandType Application `
        -ErrorAction SilentlyContinue |
        Select-Object -First 1

    if ($null -eq $compiler) {
        throw "javac was not found. Add your JDK bin directory to PATH."
    }

    if (!$CoreOnly) {
        if ([string]::IsNullOrWhiteSpace($env:MPJ_HOME)) {
            throw "MPJ_HOME is not set. Set it to your MPJ Express folder."
        }

        $mpjJar = Join-Path $env:MPJ_HOME "lib\mpj.jar"
        $starterJar = Join-Path $env:MPJ_HOME "lib\starter.jar"

        if (-not (Test-Path -LiteralPath $mpjJar -PathType Leaf)) {
            throw "MPJ library not found: $mpjJar"
        }

        if (-not (Test-Path -LiteralPath $starterJar -PathType Leaf)) {
            throw "MPJ launcher not found: $starterJar"
        }
    }

    $coreSources = @(
        Get-ChildItem -LiteralPath $coreSourceDirectory `
            -Filter "*.java" -File |
            Sort-Object FullName |
            Select-Object -ExpandProperty FullName
    )

    if ($coreSources.Count -eq 0) {
        throw "No core Java source files were found."
    }

    New-Item -ItemType Directory -Force -Path $coreOutput |
        Out-Null

    Write-Host "Compiling core Java sources: $($coreSources.Count)"

    & $compiler.Source -encoding UTF-8 -d $coreOutput @coreSources

    if ($LASTEXITCODE -ne 0) {
        throw "Core Java compilation failed with exit code $LASTEXITCODE."
    }

    if ($CoreOnly) {
        Write-Host "BUILD PASS: Core Java sources compiled successfully."
        Write-Host "Core output: $coreOutput"
        exit 0
    }

    $mpjSources = @(
        Get-ChildItem -LiteralPath $mpjSourceDirectory `
            -Filter "*.java" -File -Recurse |
            Sort-Object FullName |
            Select-Object -ExpandProperty FullName
    )

    if ($mpjSources.Count -eq 0) {
        throw "No MPJ Java source files were found."
    }
    New-Item -ItemType Directory -Force -Path $mpjOutput |
        Out-Null

    Write-Host "Compiling MPJ Java sources: $($mpjSources.Count)"

    $compileClasspath = $mpjJar + [IO.Path]::PathSeparator + $coreOutput

    & $compiler.Source -encoding UTF-8 `
        -cp $compileClasspath -d $mpjOutput @mpjSources

    if ($LASTEXITCODE -ne 0) {
        throw "MPJ Java compilation failed with exit code $LASTEXITCODE."
    }

    Write-Host ""
    Write-Host "BUILD PASS: Core and MPJ sources compiled successfully."
    Write-Host "Core output: $coreOutput"
    Write-Host "MPJ output: $mpjOutput"
    Write-Host "Compilation only; simulations were not executed."

    exit 0
} catch {
    Write-Host ""
    Write-Host ("BUILD FAIL: " + $_.Exception.Message)
    exit 1
}