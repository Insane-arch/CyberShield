
# CyberShield - Automated CUDA CSV Export Checks
# Muhammad Hamza Naseer - 247121
# Sultan Majeed - 247187

$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot

$benchmarkScript = Join-Path `
    $projectRoot "scripts\benchmark-cuda.ps1"

$culture = [System.Globalization.CultureInfo]::InvariantCulture

$totalChecks = 0
$passedChecks = 0
$failedChecks = 0

if (-not (Test-Path -LiteralPath $benchmarkScript)) {
    Write-Host "ERROR: Benchmark script not found."
    exit 1
}

# Create an isolated directory for generated test files.
$testDirectory = Join-Path `
    ([System.IO.Path]::GetTempPath()) `
    ("CyberShield-CSV-" + [Guid]::NewGuid().ToString("N"))

$null = New-Item `
    -ItemType Directory `
    -Path $testDirectory

# Expected trial CSV schema.
$trialSchema = @(
    "Configuration",
    "Computers",
    "Steps",
    "BlockSize",
    "Trial",
    "CpuMs",
    "GpuSpreadMs",
    "GpuTotalMs",
    "Speedup",
    "Correctness"
)

# Expected statistical summary CSV schema.
$summarySchema = @(
    "Configuration",
    "Computers",
    "Steps",
    "BlockSize",
    "Warmups",
    "Trials",
    "CpuMinimumMs",
    "CpuMaximumMs",
    "CpuMeanMs",
    "CpuMedianMs",
    "CpuStdDevMs",
    "GpuSpreadMinimumMs",
    "GpuSpreadMaximumMs",
    "GpuSpreadMeanMs",
    "GpuSpreadMedianMs",
    "GpuSpreadStdDevMs",
    "GpuTotalMinimumMs",
    "GpuTotalMaximumMs",
    "GpuTotalMeanMs",
    "GpuTotalMedianMs",
    "GpuTotalStdDevMs",
    "SpeedupMinimum",
    "SpeedupMaximum",
    "SpeedupMean",
    "SpeedupMedian",
    "SpeedupStdDev",
    "MedianBasedSpeedup",
    "PerformanceWinner",
    "Correctness"
)

function Assert-True {

    param(
        [bool]$Condition,
        [string]$Message
    )

    if (-not $Condition) {
        throw $Message
    }
}

function Get-TestPath {

    param(
        [string]$Name
    )

    return (Join-Path $testDirectory $Name)
}

function Get-Number {

    param(
        [string]$Text
    )

    $number = [double]::Parse(
        $Text,
        [System.Globalization.NumberStyles]::Float,
        $culture
    )

    if ([double]::IsNaN($number) -or
        [double]::IsInfinity($number) -or
        $number -lt 0) {

        throw "Invalid CSV numerical value: $Text"
    }

    return $number
}

function Assert-Near {

    param(
        [double]$Actual,
        [double]$Expected,
        [string]$Name
    )

    $tolerance = 0.0000000001 *
        [Math]::Max(
            1.0,
            [Math]::Abs($Expected)
        )

    if ([double]::IsNaN($Actual) -or
        [double]::IsInfinity($Actual) -or
        [Math]::Abs($Actual - $Expected) -gt $tolerance) {

        throw "$Name mismatch. Expected=$Expected Actual=$Actual"
    }
}

# Execute the benchmark in an independent process.
function Invoke-BenchmarkProcess {

    param(
        [int[]]$Sizes = @(100),
        [int]$TrialCount = 2,
        [int]$WarmupCount = 1,
        [int]$Block = 128,
        [string]$TrialPath = "",
        [string]$SummaryPath = ""
    )

    $scriptPath = $benchmarkScript.Replace(
        "'",
        "''"
    )

    $escapedTrialPath = $TrialPath.Replace(
        "'",
        "''"
    )

    $escapedSummaryPath = $SummaryPath.Replace(
        "'",
        "''"
    )

    $sizeArgument = $Sizes -join ","

    $command = @"
`$ErrorActionPreference = 'Stop'

try {

    & '$scriptPath' -Computers @($sizeArgument) -Trials $TrialCount -Warmups $WarmupCount -BlockSize $Block -TrialCsvPath '$escapedTrialPath' -SummaryCsvPath '$escapedSummaryPath' 6>&1 |
        ForEach-Object { `$_.ToString() }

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

function Assert-Success {

    param(
        $Result
    )

    Assert-True `
        ($Result.ExitCode -eq 0) `
        "Benchmark failed: $($Result.Text)"

    Assert-True `
        ($Result.Text.Contains(
            "ALL CUDA BENCHMARKS COMPLETED SUCCESSFULLY"
        )) `
        "Successful benchmark completion message missing."
}

function Assert-Rejected {

    param(
        $Result,
        [string]$ExpectedMessage
    )

    Assert-True `
        ($Result.ExitCode -ne 0) `
        "Invalid CSV configuration was accepted."

    Assert-True `
        ($Result.Text.Contains($ExpectedMessage)) `
        "Expected rejection message missing: $($Result.Text)"

    Assert-True `
        (-not $Result.Text.Contains(
            "ALL CUDA BENCHMARKS COMPLETED SUCCESSFULLY"
        )) `
        "Invalid export reported success."
}

function Assert-Missing {

    param(
        [string]$Path
    )

    Assert-True `
        (-not (Test-Path -LiteralPath $Path)) `
        "Unexpected file generated: $Path"
}

# Validate CSV schema and record count.
function Read-ValidatedCsv {

    param(
        [string]$Path,
        [string[]]$ExpectedSchema,
        [int]$ExpectedRows
    )

    Assert-True `
        (Test-Path -LiteralPath $Path -PathType Leaf) `
        "Expected CSV file was not generated: $Path"

    $rows = @(Import-Csv -LiteralPath $Path)

    Assert-True `
        ($rows.Count -eq $ExpectedRows) `
        "Unexpected CSV record count: $Path"

    $actualSchema = @(
        $rows[0].PSObject.Properties.Name
    )

    Assert-True `
        (($actualSchema -join ",") -ceq
        ($ExpectedSchema -join ",")) `
        "Unexpected CSV schema: $Path"

    return $rows
}

# Independently calculate descriptive statistics.
function Get-ExpectedStatistics {

    param(
        [double[]]$Values
    )

    Assert-True `
        ($Values.Count -gt 0) `
        "Statistics require at least one sample."

    $sorted = @($Values | Sort-Object)

    $count = $sorted.Count

    $sum = 0.0

    foreach ($value in $Values) {
        $sum += $value
    }

    $mean = $sum / $count

    $middle = [int][Math]::Floor(
        $count / 2.0
    )

    if ($count % 2 -eq 0) {

        $median = (
            $sorted[$middle - 1] +
            $sorted[$middle]
        ) / 2.0

    } else {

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

        Median = [double]$median

        StdDev = [Math]::Sqrt(
            $varianceSum / $count
        )
    }
}

# Verify trial metadata, order and numerical values.
function Assert-TrialCsv {

    param(
        [string]$Path,
        [int[]]$Sizes,
        [int]$TrialCount,
        [int]$Block
    )

    $rows = @(
        Read-ValidatedCsv `
            -Path $Path `
            -ExpectedSchema $trialSchema `
            -ExpectedRows ($Sizes.Count * $TrialCount)
    )

    $index = 0

    for ($i = 0; $i -lt $Sizes.Count; $i++) {

        $expectedConfiguration = $i + 1

        $expectedSize = $Sizes[$i]

        for ($trial = 1; $trial -le $TrialCount; $trial++) {

            $row = $rows[$index]

            Assert-True `
                ([int]$row.Configuration -eq $expectedConfiguration) `
                "Incorrect trial configuration identifier."

            Assert-True `
                ([int]$row.Computers -eq $expectedSize) `
                "Incorrect trial network size."

            Assert-True `
                ([int]$row.Steps -eq ($expectedSize - 1)) `
                "Incorrect trial step count."

            Assert-True `
                ([int]$row.BlockSize -eq $Block) `
                "Incorrect trial block size."

            Assert-True `
                ([int]$row.Trial -eq $trial) `
                "Incorrect measured trial sequence."

            Assert-True `
                ($row.Correctness -ceq "PASS") `
                "Trial correctness verification failed."

            $cpu = Get-Number $row.CpuMs

            $spread = Get-Number $row.GpuSpreadMs

            $gpu = Get-Number $row.GpuTotalMs

            $speedup = Get-Number $row.Speedup

            Assert-True `
                ($gpu -gt 0) `
                "GPU total execution time must be positive."

            Assert-True `
                ($spread -gt 0) `
                "GPU propagation time must be positive."

            Assert-Near `
                -Actual $speedup `
                -Expected ($cpu / $gpu) `
                -Name "Trial speedup"

            $index++
        }
    }

    return $rows
}

# Verify statistical summary metadata.
function Assert-SummaryCsv {

    param(
        [string]$Path,
        [int[]]$Sizes,
        [int]$TrialCount,
        [int]$WarmupCount,
        [int]$Block
    )

    $rows = @(
        Read-ValidatedCsv `
            -Path $Path `
            -ExpectedSchema $summarySchema `
            -ExpectedRows $Sizes.Count
    )

    for ($i = 0; $i -lt $Sizes.Count; $i++) {

        $row = $rows[$i]

        Assert-True `
            ([int]$row.Configuration -eq ($i + 1)) `
            "Incorrect summary configuration identifier."

        Assert-True `
            ([int]$row.Computers -eq $Sizes[$i]) `
            "Incorrect summary network size."

        Assert-True `
            ([int]$row.Steps -eq ($Sizes[$i] - 1)) `
            "Incorrect summary step count."

        Assert-True `
            ([int]$row.BlockSize -eq $Block) `
            "Incorrect summary block size."

        Assert-True `
            ([int]$row.Warmups -eq $WarmupCount) `
            "Incorrect summary warm-up count."

        Assert-True `
            ([int]$row.Trials -eq $TrialCount) `
            "Incorrect summary measured trial count."

        Assert-True `
            ($row.Correctness -ceq "PASS") `
            "Summary correctness verification failed."

        # All statistical fields must contain
        # finite, nonnegative numerical values.
        foreach ($field in $summarySchema[6..26]) {

            $null = Get-Number $row.$field
        }

        $cpuMedian = Get-Number $row.CpuMedianMs

        $gpuMedian = Get-Number $row.GpuTotalMedianMs

        Assert-True `
            ($gpuMedian -gt 0) `
            "GPU median execution time must be positive."

        $expectedSpeedup = $cpuMedian / $gpuMedian

        Assert-Near `
            -Actual (Get-Number $row.MedianBasedSpeedup) `
            -Expected $expectedSpeedup `
            -Name "Median-based speedup"

        if ($expectedSpeedup -gt 1.0) {

            $expectedWinner = "GPU"

        } elseif ($expectedSpeedup -lt 1.0) {

            $expectedWinner = "CPU"

        } else {

            $expectedWinner = "TIE"
        }

        Assert-True `
            ($row.PerformanceWinner -ceq $expectedWinner) `
            "Incorrect summary performance winner."
    }

    return $rows
}

# Verify all five statistics for one measurement.
function Assert-Statistics {

    param(
        $Row,
        [string]$Prefix,
        [string]$Suffix,
        [double[]]$Values
    )

    $expected = Get-ExpectedStatistics `
        -Values $Values

    foreach ($statistic in @(
        "Minimum",
        "Maximum",
        "Mean",
        "Median",
        "StdDev"
    )) {

        $field = $Prefix + $statistic + $Suffix

        $actual = Get-Number $Row.$field

        Assert-Near `
            -Actual $actual `
            -Expected $expected.$statistic `
            -Name $field
    }
}

# Recalculate summary statistics from measured trials.
function Assert-CrossFileStatistics {

    param(
        [object[]]$TrialRows,
        [object[]]$SummaryRows
    )

    foreach ($summary in $SummaryRows) {

        $configuration = $summary.Configuration

        $matchingTrials = @(
            $TrialRows | Where-Object {
                $_.Configuration -eq $configuration
            }
        )

        Assert-True `
            ($matchingTrials.Count -eq [int]$summary.Trials) `
            "Trial and summary sample counts differ."

        $cpuValues = @(
            $matchingTrials | ForEach-Object {
                Get-Number $_.CpuMs
            }
        )

        $spreadValues = @(
            $matchingTrials | ForEach-Object {
                Get-Number $_.GpuSpreadMs
            }
        )

        $gpuValues = @(
            $matchingTrials | ForEach-Object {
                Get-Number $_.GpuTotalMs
            }
        )

        $speedupValues = @(
            $matchingTrials | ForEach-Object {
                (Get-Number $_.CpuMs) /
                (Get-Number $_.GpuTotalMs)
            }
        )

        Assert-Statistics `
            -Row $summary `
            -Prefix "Cpu" `
            -Suffix "Ms" `
            -Values $cpuValues

        Assert-Statistics `
            -Row $summary `
            -Prefix "GpuSpread" `
            -Suffix "Ms" `
            -Values $spreadValues

        Assert-Statistics `
            -Row $summary `
            -Prefix "GpuTotal" `
            -Suffix "Ms" `
            -Values $gpuValues

        Assert-Statistics `
            -Row $summary `
            -Prefix "Speedup" `
            -Suffix "" `
            -Values $speedupValues
    }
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

Write-Host "CyberShield - CUDA CSV Export Checks"
Write-Host "Muhammad Hamza Naseer - 247121"
Write-Host "Sultan Majeed - 247187"

try {

    Write-Host ""
    Write-Host "=== CSV EXPORT AND STATISTICS CHECKS ==="

    Invoke-Check "Dual CSV export and even-sample statistics" {

        $trialPath = Get-TestPath "dual-trials.csv"

        $summaryPath = Get-TestPath "dual-summary.csv"

        $sizes = @(100, 129)

        $result = Invoke-BenchmarkProcess `
            -Sizes $sizes `
            -TrialCount 2 `
            -WarmupCount 1 `
            -Block 128 `
            -TrialPath $trialPath `
            -SummaryPath $summaryPath

        Assert-Success $result

        $trials = @(
            Assert-TrialCsv `
                -Path $trialPath `
                -Sizes $sizes `
                -TrialCount 2 `
                -Block 128
        )

        $summaries = @(
            Assert-SummaryCsv `
                -Path $summaryPath `
                -Sizes $sizes `
                -TrialCount 2 `
                -WarmupCount 1 `
                -Block 128
        )

        Assert-CrossFileStatistics `
            -TrialRows $trials `
            -SummaryRows $summaries
    }

    Invoke-Check "Repeated network sizes and odd-sample statistics" {

        $trialPath = Get-TestPath "repeat-trials.csv"

        $summaryPath = Get-TestPath "repeat-summary.csv"

        $sizes = @(100, 100)

        $result = Invoke-BenchmarkProcess `
            -Sizes $sizes `
            -TrialCount 3 `
            -WarmupCount 0 `
            -Block 32 `
            -TrialPath $trialPath `
            -SummaryPath $summaryPath

        Assert-Success $result

        $trials = @(
            Assert-TrialCsv `
                -Path $trialPath `
                -Sizes $sizes `
                -TrialCount 3 `
                -Block 32
        )

        $summaries = @(
            Assert-SummaryCsv `
                -Path $summaryPath `
                -Sizes $sizes `
                -TrialCount 3 `
                -WarmupCount 0 `
                -Block 32
        )

        Assert-CrossFileStatistics `
            -TrialRows $trials `
            -SummaryRows $summaries
    }

    Invoke-Check "Independent trial export and warm-up exclusion" {

        $trialPath = Get-TestPath "trial-only.csv"

        $result = Invoke-BenchmarkProcess `
            -Sizes @(100) `
            -TrialCount 2 `
            -WarmupCount 2 `
            -Block 256 `
            -TrialPath $trialPath

        Assert-Success $result

        Assert-True `
            ($result.Text.Contains(
                "Summary CSV export: DISABLED"
            )) `
            "Summary export should be disabled."

        $null = Assert-TrialCsv `
            -Path $trialPath `
            -Sizes @(100) `
            -TrialCount 2 `
            -Block 256
    }

    Invoke-Check "Independent summary export and single-sample statistics" {

        $summaryPath = Get-TestPath "summary-only.csv"

        $result = Invoke-BenchmarkProcess `
            -Sizes @(100) `
            -TrialCount 1 `
            -WarmupCount 0 `
            -Block 128 `
            -SummaryPath $summaryPath

        Assert-Success $result

        Assert-True `
            ($result.Text.Contains(
                "Trial CSV export: DISABLED"
            )) `
            "Trial export should be disabled."

        $rows = @(
            Assert-SummaryCsv `
                -Path $summaryPath `
                -Sizes @(100) `
                -TrialCount 1 `
                -WarmupCount 0 `
                -Block 128
        )

        $row = $rows[0]

        $cpu = Get-Number $row.CpuMedianMs

        $spread = Get-Number $row.GpuSpreadMedianMs

        $gpu = Get-Number $row.GpuTotalMedianMs

        Assert-Statistics `
            -Row $row `
            -Prefix "Cpu" `
            -Suffix "Ms" `
            -Values @($cpu)

        Assert-Statistics `
            -Row $row `
            -Prefix "GpuSpread" `
            -Suffix "Ms" `
            -Values @($spread)

        Assert-Statistics `
            -Row $row `
            -Prefix "GpuTotal" `
            -Suffix "Ms" `
            -Values @($gpu)

        Assert-Statistics `
            -Row $row `
            -Prefix "Speedup" `
            -Suffix "" `
            -Values @($cpu / $gpu)
    }

    Write-Host ""
    Write-Host "=== CSV PATH AND OVERWRITE PROTECTION CHECKS ==="

    Invoke-Check "Existing trial CSV protected against overwrite" {

        $trialPath = Get-TestPath "existing-trial.csv"

        $summaryPath = Get-TestPath "blocked-summary.csv"

        Set-Content `
            -LiteralPath $trialPath `
            -Value "Original trial content"

        $originalHash = (
            Get-FileHash -LiteralPath $trialPath
        ).Hash

        $result = Invoke-BenchmarkProcess `
            -TrialPath $trialPath `
            -SummaryPath $summaryPath

        Assert-Rejected `
            -Result $result `
            -ExpectedMessage "Trial CSV output already exists"

        $currentHash = (
            Get-FileHash -LiteralPath $trialPath
        ).Hash

        Assert-True `
            ($originalHash -eq $currentHash) `
            "Existing trial CSV was modified."

        Assert-Missing $summaryPath
    }

    Invoke-Check "Existing summary CSV protected against overwrite" {

        $trialPath = Get-TestPath "blocked-trial.csv"

        $summaryPath = Get-TestPath "existing-summary.csv"

        Set-Content `
            -LiteralPath $summaryPath `
            -Value "Original summary content"

        $originalHash = (
            Get-FileHash -LiteralPath $summaryPath
        ).Hash

        $result = Invoke-BenchmarkProcess `
            -TrialPath $trialPath `
            -SummaryPath $summaryPath

        Assert-Rejected `
            -Result $result `
            -ExpectedMessage "Summary CSV output already exists"

        $currentHash = (
            Get-FileHash -LiteralPath $summaryPath
        ).Hash

        Assert-True `
            ($originalHash -eq $currentHash) `
            "Existing summary CSV was modified."

        Assert-Missing $trialPath
    }

    Invoke-Check "Duplicate CSV destination rejected" {

        $path = Get-TestPath "duplicate.csv"

        $result = Invoke-BenchmarkProcess `
            -TrialPath $path `
            -SummaryPath $path

        Assert-Rejected `
            -Result $result `
            -ExpectedMessage "CSV destinations must be different"

        Assert-Missing $path
    }

    Invoke-Check "Invalid trial file extension rejected" {

        $trialPath = Get-TestPath "invalid-trial.txt"

        $summaryPath = Get-TestPath "extension-summary.csv"

        $result = Invoke-BenchmarkProcess `
            -TrialPath $trialPath `
            -SummaryPath $summaryPath

        Assert-Rejected `
            -Result $result `
            -ExpectedMessage "Trial CSV filename must use the .csv extension"

        Assert-Missing $trialPath

        Assert-Missing $summaryPath
    }

    Invoke-Check "Invalid summary file extension rejected" {

        $trialPath = Get-TestPath "extension-trial.csv"

        $summaryPath = Get-TestPath "invalid-summary.txt"

        $result = Invoke-BenchmarkProcess `
            -TrialPath $trialPath `
            -SummaryPath $summaryPath

        Assert-Rejected `
            -Result $result `
            -ExpectedMessage "Summary CSV filename must use the .csv extension"

        Assert-Missing $trialPath

        Assert-Missing $summaryPath
    }

    Invoke-Check "Missing trial output directory rejected" {

        $trialPath = Get-TestPath "missing-trial\trial.csv"

        $summaryPath = Get-TestPath "missing-trial-summary.csv"

        $result = Invoke-BenchmarkProcess `
            -TrialPath $trialPath `
            -SummaryPath $summaryPath

        Assert-Rejected `
            -Result $result `
            -ExpectedMessage "Trial CSV output directory does not exist"

        Assert-Missing $trialPath

        Assert-Missing $summaryPath
    }

    Invoke-Check "Missing summary output directory rejected" {

        $trialPath = Get-TestPath "missing-summary-trial.csv"

        $summaryPath = Get-TestPath "missing-summary\summary.csv"

        $result = Invoke-BenchmarkProcess `
            -TrialPath $trialPath `
            -SummaryPath $summaryPath

        Assert-Rejected `
            -Result $result `
            -ExpectedMessage "Summary CSV output directory does not exist"

        Assert-Missing $trialPath

        Assert-Missing $summaryPath
    }

} finally {

    # Remove only the isolated directory created
    # by this automated test execution.
    if (Test-Path -LiteralPath $testDirectory) {

        Remove-Item `
            -LiteralPath $testDirectory `
            -Recurse `
            -Force
    }
}

Write-Host ""
Write-Host "Temporary test files cleaned up."

Write-Host ""
Write-Host "=============================================="
Write-Host "          CUDA CSV CHECK SUMMARY"
Write-Host "=============================================="

Write-Host "Total checks: $totalChecks"
Write-Host "Passed:       $passedChecks"
Write-Host "Failed:       $failedChecks"

Write-Host "=============================================="

if ($failedChecks -gt 0) {

    Write-Host ""
    Write-Host "CUDA CSV CHECKS FAILED" `
        -ForegroundColor Red

    exit 1
}

Write-Host ""

Write-Host "ALL CUDA CSV CHECKS PASSED" `
    -ForegroundColor Green

exit 0
