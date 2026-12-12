# Project members:
# Muhammad Hamza Naseer - 247121
# Sultan Majeed - 247187
#
# Implementation: Sultan Majeed

param(
    [string]$OutputDirectory = "out",
    [switch]$CoreOnly,
    [ValidateRange(8, 99)]
    [int]$MinimumJavaMajor = 17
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

function Invoke-Javac {
    param([string]$Executable, [string[]]$CompilerArguments)

    # Windows PowerShell represents native stderr as errors when redirecting it.
    $ErrorActionPreference = 'Continue'
    $PSNativeCommandUseErrorActionPreference = $false
    & $Executable @CompilerArguments 2>&1 | ForEach-Object {
        $line = $_.ToString()
        if ($line -notmatch '^(?:NOTE: )?Picked up (?:JAVA_TOOL_OPTIONS|JDK_JAVA_OPTIONS|_JAVA_OPTIONS):') {
            $line
        }
    }
}

try {
    $outputPrefix = $coreOutput.TrimEnd('\', '/') + [IO.Path]::DirectorySeparatorChar
    $pathComparison = if ([IO.Path]::DirectorySeparatorChar -eq '\') {
        [StringComparison]::OrdinalIgnoreCase
    } else {
        [StringComparison]::Ordinal
    }
    foreach ($sourceDirectory in @($coreSourceDirectory, $mpjSourceDirectory)) {
        $sourcePrefix = $sourceDirectory + [IO.Path]::DirectorySeparatorChar
        if ($outputPrefix.StartsWith($sourcePrefix, $pathComparison) -or
            $sourcePrefix.StartsWith($outputPrefix, $pathComparison)) {
            throw "Output directory overlaps a Java source directory: $coreOutput ($sourceDirectory)"
        }
    }

    $compiler = Get-Command javac -CommandType Application `
        -ErrorAction SilentlyContinue |
        Select-Object -First 1

    if ($null -eq $compiler) {
        throw "javac was not found. Add your JDK bin directory to PATH."
    }

    $versionOutput = Invoke-Javac $compiler.Source @("-version")
    if ($LASTEXITCODE -ne 0) {
        throw "Unable to determine the javac version."
    }
    $versionText = ($versionOutput | Out-String).Trim()
    $versionMatch = [regex]::Match($versionText, '(?m)^javac\s+(?<version>\d+(?:\.\d+)*)')
    if (!$versionMatch.Success) {
        throw "Unable to parse javac version output: $versionText"
    }
    $versionParts = $versionMatch.Groups['version'].Value.Split('.')
    $javaMajor = if ($versionParts[0] -eq '1' -and $versionParts.Count -gt 1) {
        [int]$versionParts[1]
    } else {
        [int]$versionParts[0]
    }
    if ($javaMajor -lt $MinimumJavaMajor) {
        throw "Java $MinimumJavaMajor or newer is required; found javac $versionText."
    }
    Write-Host "Using javac $versionText (major $javaMajor)."

    if (!$CoreOnly) {
        if ([string]::IsNullOrWhiteSpace($env:MPJ_HOME)) {
            throw "MPJ_HOME is not set. Set it to your MPJ Express folder."
        }

        $mpjHome = Get-Item -LiteralPath $env:MPJ_HOME -ErrorAction SilentlyContinue
        if (!$mpjHome -or $mpjHome.PSProvider.Name -ne 'FileSystem' -or !$mpjHome.PSIsContainer) {
            throw "MPJ_HOME must point to an existing MPJ Express installation directory. Current value: $env:MPJ_HOME"
        }

        $mpjJar = Join-Path $mpjHome.FullName "lib\mpj.jar"
        $starterJar = Join-Path $mpjHome.FullName "lib\starter.jar"

        if (-not (Test-Path -LiteralPath $mpjJar -PathType Leaf)) {
            throw "MPJ library not found: $mpjJar"
        }

        if (-not (Test-Path -LiteralPath $starterJar -PathType Leaf)) {
            throw "MPJ launcher not found: $starterJar"
        }
    }

    if (!(Test-Path -LiteralPath $coreSourceDirectory -PathType Container)) {
        throw "Core Java source directory not found: $coreSourceDirectory"
    }
    if (!$CoreOnly -and !(Test-Path -LiteralPath $mpjSourceDirectory -PathType Container)) {
        throw "MPJ Java source directory not found: $mpjSourceDirectory"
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

    if (!$CoreOnly) {
        $mpjSources = @(
            Get-ChildItem -LiteralPath $mpjSourceDirectory `
                -Filter "*.java" -File -Recurse |
                Sort-Object FullName |
                Select-Object -ExpandProperty FullName
        )

        if ($mpjSources.Count -eq 0) {
            throw "No MPJ Java source files were found."
        }
    }

    New-Item -ItemType Directory -Force -Path $coreOutput |
        Out-Null

    Write-Host "Compiling core Java sources: $($coreSources.Count)"

    Invoke-Javac $compiler.Source (@("-encoding", "UTF-8", "-d", $coreOutput) + $coreSources)

    if ($LASTEXITCODE -ne 0) {
        throw "Core Java compilation failed with exit code $LASTEXITCODE."
    }

    if ($CoreOnly) {
        Write-Host "BUILD PASS: Core Java sources compiled successfully."
        Write-Host "Core output: $coreOutput"
        exit 0
    }

    New-Item -ItemType Directory -Force -Path $mpjOutput |
        Out-Null

    Write-Host "Compiling MPJ Java sources: $($mpjSources.Count)"

    $compileClasspath = $mpjJar + [IO.Path]::PathSeparator + $coreOutput

    Invoke-Javac $compiler.Source (
        @("-encoding", "UTF-8", "-cp", $compileClasspath, "-d", $mpjOutput) + $mpjSources
    )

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
