
# CyberShield - Automated CUDA Benchmark Checks
# Muhammad Hamza Naseer - 247121
# Sultan Majeed - 247187

$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot

$benchmarkScript = Join-Path `
    $projectRoot "scripts\benchmark-cuda.ps1"

$culture = [System.Globalization.CultureInfo]::InvariantCulture

if (-not (Test-Path -LiteralPath $benchmarkScript)) {

    Write-Host "ERROR: Benchmark script not found." `
        -ForegroundColor Red

    exit 1
}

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

function Assert-Near {

    param(
        [double]$Actual,
        [double]$Expected,
        [double]$Tolerance,
        [string]$Name
    )

    if ([double]::IsNaN($Actual) -or
        [double]::IsInfinity($Actual)) {

        throw "$Name contains an invalid value."
    }

    if ([Math]::Abs($Actual - $Expected) -gt $Tolerance) {

        throw "$Name mismatch. Expected=$Expected Actual=$Actual"
    }
}

function Convert-Number {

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

        throw "Invalid benchmark number: $Value"
    }

    return $number
}

# Execute the benchmark in an independent process.
function Invoke-BenchmarkProcess {

    param(
        [int[]]$Sizes,
        [int]$Trials,
        [int]$Warmups,
        [int]$BlockSize
    )

    $escapedPath = $benchmarkScript.Replace(
        "'",
        "''"
    )

    $sizeArgument = $Sizes -join ","

    $command = @"
`$ErrorActionPreference = 'Stop'

try {

    & '$escapedPath' -Computers @($sizeArgument) -Trials $Trials -Warmups $Warmups -BlockSize $BlockSize

    exit `$LASTEXITCODE

} catch {

    [Console]::Error.WriteLine(`$_.Exception.Message)

    exit 1
}
"@

    $encodedCommand = [Convert]::ToBase64String(
        [System.Text.Encoding]::Unicode.GetBytes(
            $command
        )
    )

    $previousPreference = $ErrorActionPreference

    try {

        $ErrorActionPreference = "Continue"

        $output = & powershell.exe `
            -NoProfile `
            -ExecutionPolicy Bypass `
            -OutputFormat Text `
            -EncodedCommand $encodedCommand 2>&1

        $exitCode = $LASTEXITCODE

    } finally {

        $ErrorActionPreference = $previousPreference
    }

    return [PSCustomObject]@{

        ExitCode = $exitCode
        Text = ($output -join "`n")
    }
}

# Independently calculate descriptive statistics.
function Get-ExpectedStatistics {

    param(
        [double[]]$Values
    )

    Assert-Condition `
        ($Values.Count -gt 0) `
        "Statistics require at least one sample."

    $sorted = @($Values | Sort-Object)

    $count = $sorted.Count

    $sum = 0.0

    foreach ($value in $Values) {
        $sum += $value
    }

    $mean = $sum / $count

    if ($count % 2 -eq 0) {

        $left = [int]($count / 2) - 1
        $right = $left + 1

        $median = (
            $sorted[$left] +
            $sorted[$right]
        ) / 2.0

    } else {

        $middle = [int][Math]::Floor(
            $count / 2.0
        )

        $median = $sorted[$middle]
    }

    $varianceSum = 0.0

    foreach ($value in $Values) {

        $difference = $value - $mean

        $varianceSum +=
            $difference * $difference
    }

    return [PSCustomObject]@{

        Minimum = [double]$sorted[0]

        Maximum = [double]$sorted[$count - 1]

        Mean = $mean

        Median = $median

        StandardDeviation = [Math]::Sqrt(
            $varianceSum / $count
        )
    }
}

# Read measured benchmark trials.
function Get-TrialRows {

    param(
        [string]$Section
    )

    $pattern = '(?m)^[ \t]*(?<trial>\d+)[ \t]+(?<cpu>\d+\.\d{6})[ \t]+(?<spread>\d+\.\d{6})[ \t]+(?<gpu>\d+\.\d{6})[ \t]+(?<speedup>\d+\.\d{4})x[ \t]*\r?$'

    $rows = [regex]::Matches(
        $Section,
        $pattern
    )

    foreach ($row in $rows) {

        $cpu = Convert-Number `
            $row.Groups["cpu"].Value

        $spread = Convert-Number `
            $row.Groups["spread"].Value

        $gpu = Convert-Number `
            $row.Groups["gpu"].Value

        $speedup = Convert-Number `
            $row.Groups["speedup"].Value

        Assert-Condition `
            ($gpu -gt 0) `
            "GPU total time must be positive."

        Assert-Condition `
            ($spread -gt 0) `
            "GPU propagation time must be positive."

        $expectedSpeedup = $cpu / $gpu

        Assert-Near `
            -Actual $speedup `
            -Expected $expectedSpeedup `
            -Tolerance 0.00005001 `
            -Name "Trial speedup"

        [PSCustomObject]@{

            Trial = [int]$row.Groups["trial"].Value

            Cpu = $cpu
            Spread = $spread
            Gpu = $gpu

            Speedup = $expectedSpeedup
        }
    }
}

# Validate one printed statistical summary.
function Test-StatisticsRow {

    param(
        [string]$Section,
        [string]$Name,
        [double[]]$Values
    )

    $escapedName = [regex]::Escape($Name)

    $pattern = '(?m)^[ \t]*' +
        $escapedName +
        '[ \t]+(?<min>\d+\.\d{6})' +
        '[ \t]+(?<max>\d+\.\d{6})' +
        '[ \t]+(?<mean>\d+\.\d{6})' +
        '[ \t]+(?<median>\d+\.\d{6})' +
        '[ \t]+(?<std>\d+\.\d{6})[ \t]*\r?$'

    $rows = [regex]::Matches(
        $Section,
        $pattern
    )

    Assert-Condition `
        ($rows.Count -eq 1) `
        "Expected exactly one statistics row for $Name."

    $row = $rows[0]

    $expected = Get-ExpectedStatistics `
        -Values $Values

    $properties = @(

        @{
            Group = "min"
            Expected = $expected.Minimum
        },

        @{
            Group = "max"
            Expected = $expected.Maximum
        },

        @{
            Group = "mean"
            Expected = $expected.Mean
        },

        @{
            Group = "median"
            Expected = $expected.Median
        },

        @{
            Group = "std"
            Expected = $expected.StandardDeviation
        }
    )

    foreach ($property in $properties) {

        $actual = Convert-Number `
            $row.Groups[$property.Group].Value

        Assert-Near `
            -Actual $actual `
            -Expected $property.Expected `
            -Tolerance 0.000001 `
            -Name "$Name $($property.Group)"
    }

    return $expected
}

# Check an integer value in the benchmark summary.
function Assert-SummaryValue {

    param(
        [string]$Text,
        [string]$Label,
        [int]$Expected
    )

    $pattern = '(?m)^[ \t]*' +
        [regex]::Escape($Label) +
        ':[ \t]*(?<value>\d+)[ \t]*\r?$'

    $rows = [regex]::Matches(
        $Text,
        $pattern
    )

    Assert-Condition `
        ($rows.Count -eq 1) `
        "Missing or duplicated summary field: $Label"

    $actual = [int]$rows[0].Groups["value"].Value

    Assert-Condition `
        ($actual -eq $Expected) `
        "$Label expected $Expected but received $actual."
}

function Test-BenchmarkConfiguration {

    param(
        [int[]]$Sizes,
        [int]$Trials,
        [int]$Warmups,
        [int]$BlockSize
    )

    $result = Invoke-BenchmarkProcess `
        -Sizes $Sizes `
        -Trials $Trials `
        -Warmups $Warmups `
        -BlockSize $BlockSize

    Assert-Condition `
        ($result.ExitCode -eq 0) `
        "Benchmark execution failed: $($result.Text)"

    $text = $result.Text

    Assert-Condition `
        ($text.Contains(
            "ALL CUDA BENCHMARKS COMPLETED SUCCESSFULLY"
        )) `
        "Successful benchmark completion message missing."

    $sections = [regex]::Split(
        $text,
        '(?m)(?=^NETWORK CONFIGURATION: \d+ COMPUTERS[ \t]*\r?$)'
    )

    Assert-Condition `
        ($sections.Count -eq ($Sizes.Count + 1)) `
        "Unexpected network configuration count."

    for ($i = 0; $i -lt $Sizes.Count; $i++) {

        $section = $sections[$i + 1]

        $networkSize = $Sizes[$i]

        $expectedSteps = $networkSize - 1

        Assert-Condition `
            ($section.Contains(
                "NETWORK CONFIGURATION: $networkSize COMPUTERS"
            )) `
            "Unexpected network configuration."

        Assert-Condition `
            ($section.Contains(
                "Simulation steps: $expectedSteps"
            )) `
            "Incorrect simulation step count."

        Assert-Condition `
            ($section.Contains(
                "Threads per block: $BlockSize"
            )) `
            "Incorrect block-size configuration."

        $warmupRows = [regex]::Matches(
            $section,
            '(?m)^Warm-up (?<index>\d+)/(?<total>\d+) : PASS[ \t]*\r?$'
        )

        Assert-Condition `
            ($warmupRows.Count -eq $Warmups) `
            "Incorrect warm-up execution count."

        for ($j = 0; $j -lt $Warmups; $j++) {

            Assert-Condition `
                ([int]$warmupRows[$j].Groups["index"].Value -eq ($j + 1)) `
                "Incorrect warm-up sequence."

            Assert-Condition `
                ([int]$warmupRows[$j].Groups["total"].Value -eq $Warmups) `
                "Incorrect reported warm-up total."
        }

        $trialsFound = @(Get-TrialRows $section)

        Assert-Condition `
            ($trialsFound.Count -eq $Trials) `
            "Measured trial count is incorrect."

        for ($j = 0; $j -lt $Trials; $j++) {

            Assert-Condition `
                ($trialsFound[$j].Trial -eq ($j + 1)) `
                "Incorrect measured trial sequence."
        }

        $cpuStats = Test-StatisticsRow `
            -Section $section `
            -Name "CPU" `
            -Values @($trialsFound | ForEach-Object {
                $_.Cpu
            })

        $spreadStats = Test-StatisticsRow `
            -Section $section `
            -Name "GPU Spread" `
            -Values @($trialsFound | ForEach-Object {
                $_.Spread
            })

        $gpuStats = Test-StatisticsRow `
            -Section $section `
            -Name "GPU Total" `
            -Values @($trialsFound | ForEach-Object {
                $_.Gpu
            })

        $speedupStats = Test-StatisticsRow `
            -Section $section `
            -Name "Speedup (x)" `
            -Values @($trialsFound | ForEach-Object {
                $_.Speedup
            })

        $expectedSpeedup =
            $cpuStats.Median / $gpuStats.Median

        $medianRow = [regex]::Match(
            $section,
            '(?m)^Median-based speedup: (?<value>\d+\.\d{4})x[ \t]*\r?$'
        )

        Assert-Condition `
            $medianRow.Success `
            "Median-based speedup is missing."

        $actualSpeedup = Convert-Number `
            $medianRow.Groups["value"].Value

        Assert-Near `
            -Actual $actualSpeedup `
            -Expected $expectedSpeedup `
            -Tolerance 0.00005001 `
            -Name "Median-based speedup"

        if ($expectedSpeedup -gt 1.0) {

            $winner = "GPU"

        } elseif ($expectedSpeedup -lt 1.0) {

            $winner = "CPU"

        } else {

            $winner = "TIE"
        }

        Assert-Condition `
            ($section.Contains(
                "Performance winner: $winner"
            )) `
            "Incorrect performance winner."

        Assert-Condition `
            ($section.Contains(
                "Correctness verification: PASS"
            )) `
            "Correctness verification missing."
    }

    Assert-SummaryValue `
        -Text $text `
        -Label "Configurations completed" `
        -Expected $Sizes.Count

    Assert-SummaryValue `
        -Text $text `
        -Label "Warm-up executions" `
        -Expected ($Sizes.Count * $Warmups)

    Assert-SummaryValue `
        -Text $text `
        -Label "Measured trials" `
        -Expected ($Sizes.Count * $Trials)

    Assert-SummaryValue `
        -Text $text `
        -Label "Total executions" `
        -Expected (
            $Sizes.Count * ($Trials + $Warmups)
        )

    Assert-SummaryValue `
        -Text $text `
        -Label "Failed executions" `
        -Expected 0
}

# Verify invalid benchmark parameters are rejected.
function Test-InvalidConfiguration {

    param(
        [int[]]$Sizes,
        [int]$Trials,
        [int]$Warmups,
        [int]$BlockSize,
        [string]$Parameter
    )

    $result = Invoke-BenchmarkProcess `
        -Sizes $Sizes `
        -Trials $Trials `
        -Warmups $Warmups `
        -BlockSize $BlockSize

    Assert-Condition `
        ($result.ExitCode -ne 0) `
        "Invalid configuration was accepted."

    Assert-Condition `
        ($result.Text -match [regex]::Escape($Parameter)) `
        "Expected parameter validation error was not found."

    Assert-Condition `
        (-not $result.Text.Contains(
            "ALL CUDA BENCHMARKS COMPLETED SUCCESSFULLY"
        )) `
        "Invalid configuration reported success."
}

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

Write-Host "CyberShield - CUDA Benchmark Checks"
Write-Host "Muhammad Hamza Naseer - 247121"
Write-Host "Sultan Majeed - 247187"

Write-Host ""
Write-Host "=== BENCHMARK EXECUTION CHECKS ==="

Invoke-Check "Single trial without warm-up" {

    Test-BenchmarkConfiguration `
        -Sizes @(100) `
        -Trials 1 `
        -Warmups 0 `
        -BlockSize 128
}

Invoke-Check "Even trial count and median calculation" {

    Test-BenchmarkConfiguration `
        -Sizes @(100) `
        -Trials 2 `
        -Warmups 1 `
        -BlockSize 128
}

Invoke-Check "Odd trial count and median calculation" {

    Test-BenchmarkConfiguration `
        -Sizes @(100) `
        -Trials 3 `
        -Warmups 1 `
        -BlockSize 32
}

Invoke-Check "Multiple networks and warm-up exclusion" {

    Test-BenchmarkConfiguration `
        -Sizes @(100, 129) `
        -Trials 2 `
        -Warmups 2 `
        -BlockSize 256
}

Write-Host ""
Write-Host "=== PARAMETER VALIDATION CHECKS ==="

Invoke-Check "Network size below minimum rejected" {

    Test-InvalidConfiguration `
        -Sizes @(2) `
        -Trials 1 `
        -Warmups 0 `
        -BlockSize 128 `
        -Parameter "Computers"
}

Invoke-Check "Network size above maximum rejected" {

    Test-InvalidConfiguration `
        -Sizes @(10001) `
        -Trials 1 `
        -Warmups 0 `
        -BlockSize 128 `
        -Parameter "Computers"
}

Invoke-Check "Zero trials rejected" {

    Test-InvalidConfiguration `
        -Sizes @(100) `
        -Trials 0 `
        -Warmups 0 `
        -BlockSize 128 `
        -Parameter "Trials"
}

Invoke-Check "Excessive trials rejected" {

    Test-InvalidConfiguration `
        -Sizes @(100) `
        -Trials 101 `
        -Warmups 0 `
        -BlockSize 128 `
        -Parameter "Trials"
}

Invoke-Check "Negative warm-up count rejected" {

    Test-InvalidConfiguration `
        -Sizes @(100) `
        -Trials 1 `
        -Warmups -1 `
        -BlockSize 128 `
        -Parameter "Warmups"
}

Invoke-Check "Excessive warm-up count rejected" {

    Test-InvalidConfiguration `
        -Sizes @(100) `
        -Trials 1 `
        -Warmups 21 `
        -BlockSize 128 `
        -Parameter "Warmups"
}

Invoke-Check "Unsupported block size rejected" {

    Test-InvalidConfiguration `
        -Sizes @(100) `
        -Trials 1 `
        -Warmups 0 `
        -BlockSize 48 `
        -Parameter "BlockSize"
}

Write-Host ""
Write-Host "=============================================="
Write-Host "        CUDA BENCHMARK CHECK SUMMARY"
Write-Host "=============================================="

Write-Host "Total checks: $totalChecks"
Write-Host "Passed:       $passedChecks"
Write-Host "Failed:       $failedChecks"

Write-Host "=============================================="

if ($failedChecks -gt 0) {

    Write-Host ""
    Write-Host "CUDA BENCHMARK CHECKS FAILED" `
        -ForegroundColor Red

    exit 1
}

Write-Host ""
Write-Host "ALL CUDA BENCHMARK CHECKS PASSED" `
    -ForegroundColor Green

exit 0
