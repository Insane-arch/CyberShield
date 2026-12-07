
# CyberShield - Repeated CUDA Performance Benchmark
# Muhammad Hamza Naseer - 247121
# Sultan Majeed - 247187

param(
    [ValidateRange(3, 10000)]
    [int[]]$Computers = @(100, 500, 1000),

    [ValidateRange(1, 100)]
    [int]$Trials = 5,

    [ValidateRange(0, 20)]
    [int]$Warmups = 2,

    [ValidateSet(32, 64, 128, 256, 512, 1024)]
    [int]$BlockSize = 128,

    [string]$TrialCsvPath = ""
)

$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot

$executable = Join-Path `
    $projectRoot "out\CudaContainment.exe"

$culture = [System.Globalization.CultureInfo]::InvariantCulture

$exportEnabled = -not [string]::IsNullOrWhiteSpace(
    $TrialCsvPath
)

$resolvedCsvPath = $null

$trialRecords = New-Object `
    'System.Collections.Generic.List[object]'

if (-not (Test-Path -LiteralPath $executable)) {

    Write-Host "ERROR: CUDA executable not found." `
        -ForegroundColor Red

    exit 1
}

# Prepare optional CSV export.
if ($exportEnabled) {

    try {

        $resolvedCsvPath =
            $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath(
                $TrialCsvPath
            )

        if ([System.IO.Path]::GetExtension(
            $resolvedCsvPath
        ) -ne ".csv") {

            throw "Trial export filename must use the .csv extension."
        }

        $parentDirectory = Split-Path `
            -Parent $resolvedCsvPath

        if (-not (Test-Path `
            -LiteralPath $parentDirectory `
            -PathType Container)) {

            throw "CSV output directory does not exist."
        }

        if (Test-Path -LiteralPath $resolvedCsvPath) {

            throw "CSV output already exists. Choose a new filename."
        }

    } catch {

        Write-Host "ERROR: $($_.Exception.Message)" `
            -ForegroundColor Red

        exit 1
    }
}

# Convert timing values using invariant culture.
function Convert-BenchmarkNumber {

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

        throw "Invalid benchmark value: $Value"
    }

    return $number
}

# Format timing values consistently.
function Format-Number {

    param(
        [double]$Value
    )

    return $Value.ToString("F6", $culture)
}

# Execute one complete simulation benchmark.
function Invoke-BenchmarkTrial {

    param(
        [int]$NetworkSize,
        [int]$Steps,
        [int]$Threads
    )

    $output = & $executable `
        $Steps `
        $NetworkSize `
        $Threads 2>&1

    $exitCode = $LASTEXITCODE

    $text = $output -join "`n"

    if ($exitCode -ne 0) {

        throw "Simulation failed with exit code $exitCode."
    }

    if (-not $text.Contains(
        "All 4 CPU/GPU state comparisons passed."
    )) {

        throw "CPU/GPU correctness verification failed."
    }

    $pattern = '(?m)^[ \t]*Combined total[ \t]+(?<cpu>\d+\.\d{6})[ \t]+(?<spread>\d+\.\d{6})[ \t]+(?<gpu>\d+\.\d{6})[ \t]+(?<speedup>\d+\.\d{4})x[ \t]*\r?$'

    $matchesFound = [regex]::Matches(
        $text,
        $pattern
    )

    if ($matchesFound.Count -ne 1) {

        throw "Expected exactly one combined timing row."
    }

    $match = $matchesFound[0]

    $cpu = Convert-BenchmarkNumber `
        $match.Groups["cpu"].Value

    $spread = Convert-BenchmarkNumber `
        $match.Groups["spread"].Value

    $gpu = Convert-BenchmarkNumber `
        $match.Groups["gpu"].Value

    if ($gpu -le 0) {

        throw "GPU total execution time must be positive."
    }

    if ($Steps -gt 0 -and $spread -le 0) {

        throw "GPU propagation time must be positive."
    }

    return [PSCustomObject]@{

        Cpu = $cpu
        GpuSpread = $spread
        GpuTotal = $gpu
        Speedup = $cpu / $gpu
    }
}

# Calculate descriptive benchmark statistics.
function Get-BenchmarkStatistics {

    param(
        [double[]]$Values
    )

    if ($Values.Count -eq 0) {

        throw "Cannot calculate statistics without values."
    }

    $sorted = @($Values | Sort-Object)

    $measurement = $Values | Measure-Object `
        -Minimum `
        -Maximum `
        -Average

    $count = $sorted.Count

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

    $squaredDifference = 0.0

    foreach ($value in $Values) {

        $difference = $value - $measurement.Average

        $squaredDifference +=
            $difference * $difference
    }

    $standardDeviation = [Math]::Sqrt(
        $squaredDifference / $count
    )

    return [PSCustomObject]@{

        Count = $count
        Minimum = [double]$measurement.Minimum
        Maximum = [double]$measurement.Maximum
        Mean = [double]$measurement.Average
        Median = [double]$median
        StandardDeviation = $standardDeviation
    }
}

# Print one formatted statistics row.
function Write-StatisticsRow {

    param(
        [string]$Name,
        $Statistics
    )

    Write-Host (
        "{0,-14} {1,12} {2,12} {3,12} {4,12} {5,12}" -f
        $Name,
        (Format-Number $Statistics.Minimum),
        (Format-Number $Statistics.Maximum),
        (Format-Number $Statistics.Mean),
        (Format-Number $Statistics.Median),
        (Format-Number $Statistics.StandardDeviation)
    )
}

# Construct one machine-readable measured trial.
function New-TrialRecord {

    param(
        [int]$Configuration,
        [int]$NetworkSize,
        [int]$Steps,
        [int]$Threads,
        [int]$TrialNumber,
        $Result
    )

    return [PSCustomObject][ordered]@{

        Configuration = $Configuration

        Computers = $NetworkSize

        Steps = $Steps

        BlockSize = $Threads

        Trial = $TrialNumber

        CpuMs = Format-Number $Result.Cpu

        GpuSpreadMs = Format-Number $Result.GpuSpread

        GpuTotalMs = Format-Number $Result.GpuTotal

        Speedup = $Result.Speedup.ToString(
            "G17",
            $culture
        )

        Correctness = "PASS"
    }
}

Write-Host "================================================"
Write-Host "CyberShield - Repeated CUDA Performance Benchmark"
Write-Host "Muhammad Hamza Naseer - 247121"
Write-Host "Sultan Majeed - 247187"
Write-Host "================================================"

Write-Host ""
Write-Host "Network configurations: $($Computers.Count)"
Write-Host "Network sizes: $($Computers -join ', ')"
Write-Host "Warm-up executions per configuration: $Warmups"
Write-Host "Measured trials per configuration: $Trials"
Write-Host "Threads per block: $BlockSize"
Write-Host "Timing units: milliseconds"

if ($exportEnabled) {

    Write-Host "Trial CSV export: ENABLED"
    Write-Host "CSV destination: $resolvedCsvPath"

} else {

    Write-Host "Trial CSV export: DISABLED"
}

$completedConfigurations = 0
$completedWarmups = 0
$completedTrials = 0

try {

    foreach ($networkSize in $Computers) {

        $configurationNumber =
            $completedConfigurations + 1

        $steps = $networkSize - 1

        Write-Host ""
        Write-Host "================================================"
        Write-Host "NETWORK CONFIGURATION: $networkSize COMPUTERS"
        Write-Host "================================================"

        Write-Host "Simulation steps: $steps"
        Write-Host "Threads per block: $BlockSize"

        # Preliminary runs are excluded from both
        # statistics and CSV output.
        for ($warmup = 1; $warmup -le $Warmups; $warmup++) {

            $null = Invoke-BenchmarkTrial `
                -NetworkSize $networkSize `
                -Steps $steps `
                -Threads $BlockSize

            $completedWarmups++

            Write-Host "Warm-up $warmup/$Warmups : PASS" `
                -ForegroundColor Cyan
        }

        $samples = @()

        Write-Host ""
        Write-Host "=== MEASURED BENCHMARK TRIALS ==="

        Write-Host (
            "{0,-8} {1,12} {2,14} {3,14} {4,12}" -f
            "Trial",
            "CPU",
            "GPU Spread",
            "GPU Total",
            "Speedup"
        )

        for ($trial = 1; $trial -le $Trials; $trial++) {

            $result = Invoke-BenchmarkTrial `
                -NetworkSize $networkSize `
                -Steps $steps `
                -Threads $BlockSize

            $samples += $result

            $completedTrials++

            # Collect only verified measured trials.
            if ($exportEnabled) {

                $record = New-TrialRecord `
                    -Configuration $configurationNumber `
                    -NetworkSize $networkSize `
                    -Steps $steps `
                    -Threads $BlockSize `
                    -TrialNumber $trial `
                    -Result $result

                $trialRecords.Add($record)
            }

            $speedupText =
                $result.Speedup.ToString(
                    "F4",
                    $culture
                ) + "x"

            Write-Host (
                "{0,-8} {1,12} {2,14} {3,14} {4,12}" -f
                $trial,
                (Format-Number $result.Cpu),
                (Format-Number $result.GpuSpread),
                (Format-Number $result.GpuTotal),
                $speedupText
            )
        }

        $cpuStats = Get-BenchmarkStatistics `
            -Values @($samples | ForEach-Object {
                $_.Cpu
            })

        $spreadStats = Get-BenchmarkStatistics `
            -Values @($samples | ForEach-Object {
                $_.GpuSpread
            })

        $gpuStats = Get-BenchmarkStatistics `
            -Values @($samples | ForEach-Object {
                $_.GpuTotal
            })

        $speedupStats = Get-BenchmarkStatistics `
            -Values @($samples | ForEach-Object {
                $_.Speedup
            })

        Write-Host ""
        Write-Host "=== BENCHMARK STATISTICS ==="

        Write-Host (
            "{0,-14} {1,12} {2,12} {3,12} {4,12} {5,12}" -f
            "Measurement",
            "Minimum",
            "Maximum",
            "Mean",
            "Median",
            "Std Dev"
        )

        Write-StatisticsRow `
            -Name "CPU" `
            -Statistics $cpuStats

        Write-StatisticsRow `
            -Name "GPU Spread" `
            -Statistics $spreadStats

        Write-StatisticsRow `
            -Name "GPU Total" `
            -Statistics $gpuStats

        Write-StatisticsRow `
            -Name "Speedup (x)" `
            -Statistics $speedupStats

        $medianBasedSpeedup =
            $cpuStats.Median / $gpuStats.Median

        $medianSpeedupText =
            $medianBasedSpeedup.ToString(
                "F4",
                $culture
            )

        Write-Host ""
        Write-Host "Median-based speedup: ${medianSpeedupText}x"

        if ($medianBasedSpeedup -gt 1.0) {

            Write-Host "Performance winner: GPU" `
                -ForegroundColor Green

        } elseif ($medianBasedSpeedup -lt 1.0) {

            Write-Host "Performance winner: CPU" `
                -ForegroundColor Cyan

        } else {

            Write-Host "Performance winner: TIE"
        }

        Write-Host "Correctness verification: PASS" `
            -ForegroundColor Green

        $completedConfigurations++
    }

    # Export only after every simulation succeeds.
    if ($exportEnabled) {

        if ($trialRecords.Count -ne $completedTrials) {

            throw "CSV record count does not match measured trials."
        }

        $trialRecords | Export-Csv `
            -LiteralPath $resolvedCsvPath `
            -NoTypeInformation `
            -Encoding UTF8 `
            -NoClobber

        # Confirm that the exported file can be imported.
        $exportedRows = @(
            Import-Csv -LiteralPath $resolvedCsvPath
        )

        if ($exportedRows.Count -ne $completedTrials) {

            throw "Exported CSV row count is incorrect."
        }

        Write-Host ""
        Write-Host "================================================"
        Write-Host "            TRIAL CSV EXPORT"
        Write-Host "================================================"

        Write-Host "Output file: $resolvedCsvPath"
        Write-Host "Exported measured trials: $($exportedRows.Count)"
        Write-Host "Warm-up records exported: 0"

        Write-Host "CSV verification: PASS" `
            -ForegroundColor Green

        Write-Host "================================================"
    }

} catch {

    Write-Host ""
    Write-Host "BENCHMARK FAILED" `
        -ForegroundColor Red

    Write-Host $_.Exception.Message `
        -ForegroundColor Red

    exit 1
}

Write-Host ""
Write-Host "================================================"
Write-Host "           BENCHMARK SUMMARY"
Write-Host "================================================"

Write-Host "Configurations completed: $completedConfigurations"
Write-Host "Warm-up executions:       $completedWarmups"
Write-Host "Measured trials:          $completedTrials"

$totalExecutions = $completedWarmups + $completedTrials

Write-Host "Total executions:         $totalExecutions"

Write-Host "Failed executions:        0"
Write-Host "Correctness verification: PASS"

Write-Host "================================================"

Write-Host ""
Write-Host "ALL CUDA BENCHMARKS COMPLETED SUCCESSFULLY" `
    -ForegroundColor Green

exit 0
