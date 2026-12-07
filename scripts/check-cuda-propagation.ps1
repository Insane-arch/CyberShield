
# CyberShield - Optimized CUDA Propagation Checks
# Muhammad Hamza Naseer - 247121
# Sultan Majeed - 247187

$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot

$executable = Join-Path `
    $projectRoot "out\CudaContainment.exe"

$culture = [System.Globalization.CultureInfo]::InvariantCulture

$totalChecks = 0
$passedChecks = 0
$failedChecks = 0
$verifiedExecutions = 0
$verifiedScenarios = 0

if (-not (Test-Path -LiteralPath $executable -PathType Leaf)) {

    Write-Host "ERROR: CUDA executable not found." `
        -ForegroundColor Red

    exit 1
}

# Basic assertion helper.
function Assert-True {

    param(
        [bool]$Condition,
        [string]$Message
    )

    if (-not $Condition) {
        throw $Message
    }
}

# Independently calculate expected compromised totals.
function Get-ExpectedTotals {

    param(
        [int]$Computers,
        [int]$Steps
    )

    $middle = [int][Math]::Floor(
        $Computers / 2.0
    ) + 1

    $unrestrictedTotal = [Math]::Min(
        $Computers,
        $Steps + 1
    )

    $containedTotal = [Math]::Min(
        $middle - 1,
        $Steps + 1
    )

    return [ordered]@{

        "No defence" = $unrestrictedTotal

        "Isolate Computer 1" = 1

        "Isolate Computer $middle" = $containedTotal

        "Protect Computer $middle" = $containedTotal
    }
}

# Parse a finite nonnegative timing measurement.
function Get-TimingValue {

    param(
        [string]$Value
    )

    $number = [double]::Parse(
        $Value,
        $culture
    )

    if ([double]::IsNaN($number) -or
        [double]::IsInfinity($number) -or
        $number -lt 0) {

        throw "Invalid timing value: $Value"
    }

    return $number
}

# Execute one optimized simulation and verify its output.
function Invoke-PropagationSimulation {

    param(
        [int]$Computers,
        [int]$Steps,
        [int]$BlockSize
    )

    $output = & $executable `
        $Steps `
        $Computers `
        $BlockSize 2>&1

    $exitCode = $LASTEXITCODE

    $text = $output -join "`n"

    Assert-True `
        ($exitCode -eq 0) `
        "Simulation failed with exit code $exitCode."

    Assert-True `
        ($text.Contains(
            "All 4 CPU/GPU state comparisons passed."
        )) `
        "Complete state verification message missing."

    Assert-True `
        ([regex]::IsMatch(
            $text,
            "(?m)^Computers: $Computers[ \t]*\r?$"
        )) `
        "Incorrect network size."

    Assert-True `
        ([regex]::IsMatch(
            $text,
            "(?m)^Simulation steps: $Steps[ \t]*\r?$"
        )) `
        "Incorrect simulation step count."

    Assert-True `
        ([regex]::IsMatch(
            $text,
            "(?m)^Threads per block: $BlockSize[ \t]*\r?$"
        )) `
        "Incorrect block configuration."

    # Independently calculate GPU launch dimensions.
    $expectedBlocks = [int][Math]::Ceiling(
        $Computers / [double]$BlockSize
    )

    $expectedThreads =
        $expectedBlocks * $BlockSize

    $expectedUnused =
        $expectedThreads - $Computers

    Assert-True `
        ([regex]::IsMatch(
            $text,
            "(?m)^GPU blocks: $expectedBlocks[ \t]*\r?$"
        )) `
        "Incorrect GPU block count."

    Assert-True `
        ([regex]::IsMatch(
            $text,
            "(?m)^Configured threads per launch: $expectedThreads[ \t]*\r?$"
        )) `
        "Incorrect configured thread count."

    Assert-True `
        ([regex]::IsMatch(
            $text,
            "(?m)^Active simulation threads: $Computers[ \t]*\r?$"
        )) `
        "Incorrect active thread count."

    Assert-True `
        ([regex]::IsMatch(
            $text,
            "(?m)^Unused threads per launch: $expectedUnused[ \t]*\r?$"
        )) `
        "Incorrect unused thread count."

    $expected = Get-ExpectedTotals `
        -Computers $Computers `
        -Steps $Steps

    # Parse the four scenario correctness rows.
    $scenarioPattern = '(?m)^(?<name>No defence|Isolate Computer \d+|Protect Computer \d+)[ \t]+(?<cpu>\d+)[ \t]+(?<gpu>\d+)[ \t]+(?<match>YES|NO)[ \t]+(?<status>PASS|FAIL)[ \t]*\r?$'

    $scenarioMatches = [regex]::Matches(
        $text,
        $scenarioPattern
    )

    Assert-True `
        ($scenarioMatches.Count -eq 4) `
        "Expected exactly four scenario results."

    $actualTotals = [ordered]@{}

    foreach ($scenario in $scenarioMatches) {

        $name = $scenario.Groups["name"].Value

        $cpu = [int]$scenario.Groups["cpu"].Value

        $gpu = [int]$scenario.Groups["gpu"].Value

        $match = $scenario.Groups["match"].Value

        $status = $scenario.Groups["status"].Value

        Assert-True `
            ($expected.Contains($name)) `
            "Unexpected scenario: $name"

        Assert-True `
            (-not $actualTotals.Contains($name)) `
            "Duplicate scenario: $name"

        Assert-True `
            ($cpu -eq $expected[$name]) `
            "Incorrect CPU result for $name."

        Assert-True `
            ($gpu -eq $expected[$name]) `
            "Incorrect GPU result for $name."

        Assert-True `
            ($match -ceq "YES") `
            "CPU/GPU state mismatch for $name."

        Assert-True `
            ($status -ceq "PASS") `
            "Independent expected-state verification failed."

        $actualTotals[$name] = $gpu
    }

    # Verify combined execution timing.
    $timingPattern = '(?m)^[ \t]*Combined total[ \t]+(?<cpu>\d+\.\d{6})[ \t]+(?<spread>\d+\.\d{6})[ \t]+(?<gpu>\d+\.\d{6})[ \t]+(?<speedup>\d+\.\d{4})x[ \t]*\r?$'

    $timingMatches = [regex]::Matches(
        $text,
        $timingPattern
    )

    Assert-True `
        ($timingMatches.Count -eq 1) `
        "Combined timing result missing or duplicated."

    $timing = $timingMatches[0]

    $cpuTime = Get-TimingValue `
        $timing.Groups["cpu"].Value

    $spreadTime = Get-TimingValue `
        $timing.Groups["spread"].Value

    $gpuTime = Get-TimingValue `
        $timing.Groups["gpu"].Value

    Assert-True `
        ($gpuTime -gt 0) `
        "GPU total execution time must be positive."

    if ($Steps -eq 0) {

        Assert-True `
            ($spreadTime -eq 0) `
            "Zero-step execution must have zero propagation time."

    } else {

        Assert-True `
            ($spreadTime -gt 0) `
            "Positive-step execution must have positive propagation time."
    }

    $script:verifiedExecutions++

    $script:verifiedScenarios += 4

    return [PSCustomObject]@{

        Computers = $Computers

        Steps = $Steps

        BlockSize = $BlockSize

        Blocks = $expectedBlocks

        CpuMs = $cpuTime

        GpuSpreadMs = $spreadTime

        GpuTotalMs = $gpuTime

        Speedup = $cpuTime / $gpuTime

        Totals = $actualTotals
    }
}

# Execute and report one named check.
function Invoke-Check {

    param(
        [string]$Name,
        [scriptblock]$Action
    )

    $script:totalChecks++

    try {

        & $Action

        $script:passedChecks++

        Write-Host "PASS  $Name" `
            -ForegroundColor Green

    } catch {

        $script:failedChecks++

        Write-Host "FAIL  $Name" `
            -ForegroundColor Red

        Write-Host "      $($_.Exception.Message)" `
            -ForegroundColor Red
    }
}

# Execute one standard test configuration.
function Test-Configuration {

    param(
        [int]$Computers,
        [int]$Steps,
        [int]$BlockSize
    )

    $null = Invoke-PropagationSimulation `
        -Computers $Computers `
        -Steps $Steps `
        -BlockSize $BlockSize
}

Write-Host "CyberShield - Optimized CUDA Propagation Checks"
Write-Host "Muhammad Hamza Naseer - 247121"
Write-Host "Sultan Majeed - 247187"

Write-Host ""
Write-Host "=== BUFFER SWAP AND STEP ORDERING CHECKS ==="

Invoke-Check "Zero propagation steps" {

    Test-Configuration `
        -Computers 100 `
        -Steps 0 `
        -BlockSize 128
}

Invoke-Check "One propagation step" {

    Test-Configuration `
        -Computers 100 `
        -Steps 1 `
        -BlockSize 128
}

Invoke-Check "Two propagation steps - even buffer swap" {

    Test-Configuration `
        -Computers 100 `
        -Steps 2 `
        -BlockSize 128
}

Invoke-Check "Three propagation steps - odd buffer swap" {

    Test-Configuration `
        -Computers 100 `
        -Steps 3 `
        -BlockSize 128
}

Invoke-Check "98 propagation steps - even buffer swap" {

    Test-Configuration `
        -Computers 100 `
        -Steps 98 `
        -BlockSize 128
}

Invoke-Check "99 propagation steps - odd buffer swap" {

    Test-Configuration `
        -Computers 100 `
        -Steps 99 `
        -BlockSize 128
}

Invoke-Check "Execution beyond complete network propagation" {

    Test-Configuration `
        -Computers 100 `
        -Steps 150 `
        -BlockSize 128
}

Write-Host ""
Write-Host "=== GPU BLOCK BOUNDARY CHECKS ==="

Invoke-Check "Network immediately below block boundary" {

    Test-Configuration `
        -Computers 127 `
        -Steps 126 `
        -BlockSize 128
}

Invoke-Check "Network exactly at block boundary" {

    Test-Configuration `
        -Computers 128 `
        -Steps 127 `
        -BlockSize 128
}

Invoke-Check "Network immediately above block boundary" {

    Test-Configuration `
        -Computers 129 `
        -Steps 128 `
        -BlockSize 128
}

Invoke-Check "Multiple GPU blocks with minimum block size" {

    Test-Configuration `
        -Computers 257 `
        -Steps 256 `
        -BlockSize 32
}

Invoke-Check "Multiple GPU blocks with maximum block size" {

    Test-Configuration `
        -Computers 1025 `
        -Steps 1024 `
        -BlockSize 1024
}

Write-Host ""
Write-Host "=== DEFENCE BOUNDARY CHECKS ==="

Invoke-Check "Propagation immediately before defence boundary" {

    Test-Configuration `
        -Computers 100 `
        -Steps 48 `
        -BlockSize 128
}

Invoke-Check "Propagation reaching defence boundary" {

    Test-Configuration `
        -Computers 100 `
        -Steps 49 `
        -BlockSize 128
}

Invoke-Check "Propagation attempting to cross defence boundary" {

    Test-Configuration `
        -Computers 100 `
        -Steps 50 `
        -BlockSize 128
}

Invoke-Check "Minimum supported network size" {

    Test-Configuration `
        -Computers 3 `
        -Steps 2 `
        -BlockSize 32
}

Write-Host ""
Write-Host "=== LARGE WORKLOAD AND STRESS CHECKS ==="

Invoke-Check "Medium network with complete propagation" {

    Test-Configuration `
        -Computers 500 `
        -Steps 499 `
        -BlockSize 128
}

Invoke-Check "Large network with complete propagation" {

    Test-Configuration `
        -Computers 1000 `
        -Steps 999 `
        -BlockSize 128
}

Invoke-Check "5000-computer network propagation" {

    Test-Configuration `
        -Computers 5000 `
        -Steps 4999 `
        -BlockSize 256
}

Invoke-Check "Maximum network size with limited propagation" {

    Test-Configuration `
        -Computers 10000 `
        -Steps 10 `
        -BlockSize 256
}

Invoke-Check "Maximum simulation step count" {

    Test-Configuration `
        -Computers 100 `
        -Steps 10000 `
        -BlockSize 128
}

Invoke-Check "Maximum network size and simulation steps" {

    Test-Configuration `
        -Computers 10000 `
        -Steps 10000 `
        -BlockSize 256
}

Write-Host ""
Write-Host "=== REPEATED EXECUTION CONSISTENCY CHECKS ==="

Invoke-Check "Five repeated optimized simulations" {

    $reference = $null

    for ($run = 1; $run -le 5; $run++) {

        $result = Invoke-PropagationSimulation `
            -Computers 500 `
            -Steps 499 `
            -BlockSize 128

        if ($null -eq $reference) {

            $reference = $result.Totals

        } else {

            foreach ($name in $reference.Keys) {

                Assert-True `
                    ($result.Totals[$name] -eq $reference[$name]) `
                    "Inconsistent scenario result in execution $run."
            }
        }
    }
}

Invoke-Check "Consistency across all six supported block sizes" {

    $reference = $null

    foreach ($blockSize in @(32, 64, 128, 256, 512, 1024)) {

        $result = Invoke-PropagationSimulation `
            -Computers 257 `
            -Steps 256 `
            -BlockSize $blockSize

        if ($null -eq $reference) {

            $reference = $result.Totals

        } else {

            foreach ($name in $reference.Keys) {

                Assert-True `
                    ($result.Totals[$name] -eq $reference[$name]) `
                    "Inconsistent result for block size $blockSize."
            }
        }
    }
}

Write-Host ""
Write-Host "================================================"
Write-Host "       CUDA PROPAGATION CHECK SUMMARY"
Write-Host "================================================"

Write-Host "Total checks:                  $totalChecks"
Write-Host "Passed:                        $passedChecks"
Write-Host "Failed:                        $failedChecks"
Write-Host "Verified simulation executions: $verifiedExecutions"
Write-Host "Verified scenario comparisons:  $verifiedScenarios"

Write-Host "================================================"

if ($failedChecks -gt 0) {

    Write-Host ""
    Write-Host "CUDA PROPAGATION CHECKS FAILED" `
        -ForegroundColor Red

    exit 1
}

Write-Host ""

Write-Host "ALL CUDA PROPAGATION CHECKS PASSED" `
    -ForegroundColor Green

exit 0
