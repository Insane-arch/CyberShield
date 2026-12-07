
# CyberShield - CUDA Timing Verification
# Muhammad Hamza Naseer - 247121
# Sultan Majeed - 247187

$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot

$executable = Join-Path `
    $projectRoot "out\CudaContainment.exe"

if (-not (Test-Path -LiteralPath $executable)) {
    Write-Host "ERROR: CUDA executable not found." `
        -ForegroundColor Red
    exit 1
}

Write-Host "CyberShield - CUDA Timing Checks"
Write-Host "Muhammad Hamza Naseer - 247121"
Write-Host "Sultan Majeed - 247187"
Write-Host ""

$culture = [System.Globalization.CultureInfo]::InvariantCulture

$totalChecks = 0
$passedChecks = 0
$failedChecks = 0

function Assert-Condition {

    param(
        [bool]$Condition,
        [string]$Message
    )

    if (-not $Condition) {
        throw $Message
    }
}

function Convert-TimingNumber {

    param(
        [string]$Value
    )

    $number = [double]::Parse($Value, $culture)

    if ([double]::IsNaN($number) -or
        [double]::IsInfinity($number) -or
        $number -lt 0) {

        throw "Invalid timing value: $Value"
    }

    return $number
}

function Test-Speedup {

    param(
        [double]$Cpu,
        [double]$Gpu,
        [double]$Reported
    )

    Assert-Condition `
        ($Gpu -gt 0) `
        "GPU total time must be positive."

    # Printed timing values have six decimal places.
    # Printed speedup values have four decimal places.
    # Account for rounding when verifying the ratio.

    $timeTolerance = 0.0000005
    $ratioTolerance = 0.00005001

    $cpuMinimum = [Math]::Max(
        0.0,
        $Cpu - $timeTolerance
    )

    $cpuMaximum = $Cpu + $timeTolerance

    $gpuMinimum = [Math]::Max(
        0.000000000001,
        $Gpu - $timeTolerance
    )

    $gpuMaximum = $Gpu + $timeTolerance

    $minimumRatio = $cpuMinimum / $gpuMaximum
    $maximumRatio = $cpuMaximum / $gpuMinimum

    $validRatio = (
        ($Reported + $ratioTolerance -ge $minimumRatio) -and
        ($Reported - $ratioTolerance -le $maximumRatio)
    )

    Assert-Condition `
        $validRatio `
        "Reported speedup does not match CPU/GPU timing."
}

function Get-TimingRows {

    param(
        [string]$OutputText
    )

    $pattern = '(?m)^[ \t]*(?<name>No defence|Isolate Computer \d+|Protect Computer \d+|Combined total)[ \t]+(?<cpu>\d+\.\d{6})[ \t]+(?<spread>\d+\.\d{6})[ \t]+(?<gpu>\d+\.\d{6})[ \t]+(?<speedup>\d+\.\d{4})x[ \t]*\r?$'

    $results = [regex]::Matches(
        $OutputText,
        $pattern
    )

    foreach ($result in $results) {

        [PSCustomObject]@{
            Name = $result.Groups["name"].Value

            Cpu = Convert-TimingNumber `
                $result.Groups["cpu"].Value

            Spread = Convert-TimingNumber `
                $result.Groups["spread"].Value

            Gpu = Convert-TimingNumber `
                $result.Groups["gpu"].Value

            Speedup = Convert-TimingNumber `
                $result.Groups["speedup"].Value
        }
    }
}

function Test-TimingConfiguration {

    param(
        [int]$Steps,
        [int]$Computers,
        [int]$Threads
    )

    $output = & $executable `
        $Steps `
        $Computers `
        $Threads 2>&1

    $exitCode = $LASTEXITCODE

    $text = $output -join "`n"

    Assert-Condition `
        ($exitCode -eq 0) `
        "Simulation returned exit code $exitCode."

    Assert-Condition `
        ($text.Contains(
            "All 4 CPU/GPU state comparisons passed."
        )) `
        "Simulation correctness verification failed."

    Assert-Condition `
        ($text.Contains(
            "=== CPU/GPU PERFORMANCE MEASUREMENTS ==="
        )) `
        "Performance measurement section is missing."

    Assert-Condition `
        ($text.Contains(
            "=== TIMING METHODOLOGY ==="
        )) `
        "Timing methodology section is missing."

    $rows = @(Get-TimingRows $text)

    Assert-Condition `
        ($rows.Count -eq 5) `
        "Expected four scenario rows and one combined row."

    $middle = [int][Math]::Floor(
        $Computers / 2.0
    ) + 1

    $expectedNames = @(
        "No defence",
        "Isolate Computer 1",
        "Isolate Computer $middle",
        "Protect Computer $middle",
        "Combined total"
    )

    for ($i = 0; $i -lt 5; $i++) {

        Assert-Condition `
            ($rows[$i].Name -eq $expectedNames[$i]) `
            "Unexpected timing scenario at row $i."

        Test-Speedup `
            -Cpu $rows[$i].Cpu `
            -Gpu $rows[$i].Gpu `
            -Reported $rows[$i].Speedup

        if ($Steps -eq 0) {

            Assert-Condition `
                ($rows[$i].Spread -eq 0) `
                "Zero-step GPU propagation must be zero."

        } else {

            Assert-Condition `
                ($rows[$i].Spread -gt 0) `
                "Positive-step propagation must take time."
        }
    }

    # Verify the combined totals against the
    # sum of the four individual scenario rows.

    $cpuSum = 0.0
    $spreadSum = 0.0
    $gpuSum = 0.0

    for ($i = 0; $i -lt 4; $i++) {

        $cpuSum += $rows[$i].Cpu
        $spreadSum += $rows[$i].Spread
        $gpuSum += $rows[$i].Gpu
    }

    # Four rounded values and one rounded total
    # can differ slightly.

    $sumTolerance = 0.000003

    Assert-Condition `
        ([Math]::Abs(
            $cpuSum - $rows[4].Cpu
        ) -le $sumTolerance) `
        "Combined CPU time is inconsistent."

    Assert-Condition `
        ([Math]::Abs(
            $spreadSum - $rows[4].Spread
        ) -le $sumTolerance) `
        "Combined GPU propagation time is inconsistent."

    Assert-Condition `
        ([Math]::Abs(
            $gpuSum - $rows[4].Gpu
        ) -le $sumTolerance) `
        "Combined GPU total time is inconsistent."
}

function Invoke-TimingCheck {

    param(
        [string]$Name,
        [int]$Steps,
        [int]$Computers,
        [int]$Threads
    )

    $script:totalChecks++

    try {

        Test-TimingConfiguration `
            -Steps $Steps `
            -Computers $Computers `
            -Threads $Threads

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

Write-Host "=== CUDA TIMING CONFIGURATION CHECKS ==="
Write-Host ""

Invoke-TimingCheck `
    -Name "Zero simulation steps" `
    -Steps 0 `
    -Computers 100 `
    -Threads 128

Invoke-TimingCheck `
    -Name "Single simulation step" `
    -Steps 1 `
    -Computers 100 `
    -Threads 128

Invoke-TimingCheck `
    -Name "Small network timing" `
    -Steps 99 `
    -Computers 100 `
    -Threads 128

Invoke-TimingCheck `
    -Name "Medium network timing" `
    -Steps 499 `
    -Computers 500 `
    -Threads 128

Invoke-TimingCheck `
    -Name "Large network timing" `
    -Steps 999 `
    -Computers 1000 `
    -Threads 128

Invoke-TimingCheck `
    -Name "Minimum block-size timing" `
    -Steps 99 `
    -Computers 100 `
    -Threads 32

Invoke-TimingCheck `
    -Name "Maximum block-size timing" `
    -Steps 99 `
    -Computers 100 `
    -Threads 1024

Write-Host ""
Write-Host "=============================================="
Write-Host "         CUDA TIMING CHECK SUMMARY"
Write-Host "=============================================="

Write-Host "Total checks: $totalChecks"
Write-Host "Passed:       $passedChecks"
Write-Host "Failed:       $failedChecks"

Write-Host "=============================================="

if ($failedChecks -gt 0) {

    Write-Host ""
    Write-Host "CUDA TIMING CHECKS FAILED" `
        -ForegroundColor Red

    exit 1
}

Write-Host ""

Write-Host "ALL CUDA TIMING CHECKS PASSED" `
    -ForegroundColor Green

exit 0
