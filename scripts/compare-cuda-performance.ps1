
# CyberShield - CUDA Performance Comparison
# Muhammad Hamza Naseer - 247121
# Sultan Majeed - 247187

param(
    [Parameter(Mandatory = $true)]
    [string]$BaselineCsvPath,

    [Parameter(Mandatory = $true)]
    [string]$OptimizedCsvPath,

    [string]$ComparisonCsvPath = ""
)

$ErrorActionPreference = "Stop"

$culture = [System.Globalization.CultureInfo]::InvariantCulture

$requiredFields = @(
    "Configuration",
    "Computers",
    "Steps",
    "BlockSize",
    "Warmups",
    "Trials",
    "CpuMedianMs",
    "GpuSpreadMedianMs",
    "GpuTotalMedianMs",
    "GpuTotalStdDevMs",
    "MedianBasedSpeedup",
    "PerformanceWinner",
    "Correctness"
)

$metadataFields = @(
    "Configuration",
    "Computers",
    "Steps",
    "BlockSize",
    "Warmups",
    "Trials"
)

# Parse a finite nonnegative numerical value.
function Get-Number {

    param(
        [string]$Value
    )

    $number = [double]::Parse(
        $Value,
        [System.Globalization.NumberStyles]::Float,
        $culture
    )

    if ([double]::IsNaN($number) -or
        [double]::IsInfinity($number) -or
        $number -lt 0) {

        throw "Invalid benchmark value: $Value"
    }

    return $number
}

# Format numerical results consistently.
function Format-Number {

    param(
        [double]$Value
    )

    return $Value.ToString(
        "F6",
        $culture
    )
}

# Validate positive integer metadata.
function Get-Integer {

    param(
        [string]$Value
    )

    if ($Value -notmatch '^\d+$') {

        throw "Invalid integer metadata: $Value"
    }

    return [int]::Parse(
        $Value,
        $culture
    )
}

# Read and validate a benchmark summary CSV.
function Read-BenchmarkSummary {

    param(
        [string]$Path,
        [string]$Name
    )

    if (-not (Test-Path `
        -LiteralPath $Path `
        -PathType Leaf)) {

        throw "$Name CSV file not found: $Path"
    }

    $rows = @(
        Import-Csv -LiteralPath $Path
    )

    if ($rows.Count -eq 0) {

        throw "$Name CSV contains no records."
    }

    $columns = @(
        $rows[0].PSObject.Properties.Name
    )

    foreach ($field in $requiredFields) {

        if ($columns -cnotcontains $field) {

            throw "$Name CSV is missing field: $field"
        }
    }

    $seenConfigurations = @{}

    foreach ($row in $rows) {

        foreach ($field in $metadataFields) {

            $null = Get-Integer $row.$field
        }

        $configuration = Get-Integer `
            $row.Configuration

        $computers = Get-Integer `
            $row.Computers

        $steps = Get-Integer `
            $row.Steps

        $blockSize = Get-Integer `
            $row.BlockSize

        $warmups = Get-Integer `
            $row.Warmups

        $trials = Get-Integer `
            $row.Trials

        if ($configuration -lt 1) {

            throw "$Name contains an invalid configuration ID."
        }

        if ($seenConfigurations.ContainsKey(
            $configuration
        )) {

            throw "$Name contains a duplicate configuration ID."
        }

        $seenConfigurations[$configuration] = $true

        if ($computers -lt 3 -or
            $computers -gt 10000) {

            throw "$Name contains an invalid network size."
        }

        if ($steps -ne ($computers - 1)) {

            throw "$Name contains an invalid simulation step count."
        }

        if (@(32, 64, 128, 256, 512, 1024) -notcontains
            $blockSize) {

            throw "$Name contains an invalid GPU block size."
        }

        if ($warmups -gt 20 -or
            $trials -lt 1 -or
            $trials -gt 100) {

            throw "$Name contains invalid benchmark execution counts."
        }

        if ($row.Correctness -cne "PASS") {

            throw "$Name contains an unverified benchmark configuration."
        }

        $cpu = Get-Number $row.CpuMedianMs

        $spread = Get-Number `
            $row.GpuSpreadMedianMs

        $gpu = Get-Number `
            $row.GpuTotalMedianMs

        $deviation = Get-Number `
            $row.GpuTotalStdDevMs

        $speedup = Get-Number `
            $row.MedianBasedSpeedup

        if ($gpu -le 0 -or $spread -le 0) {

            throw "$Name contains invalid GPU timing values."
        }

        $expectedSpeedup = $cpu / $gpu

        $tolerance = 0.0000000001 *
            [Math]::Max(
                1.0,
                [Math]::Abs($expectedSpeedup)
            )

        if ([Math]::Abs(
            $speedup - $expectedSpeedup
        ) -gt $tolerance) {

            throw "$Name contains inconsistent median-based speedup."
        }

        if ($expectedSpeedup -gt 1.0) {

            $expectedWinner = "GPU"

        } elseif ($expectedSpeedup -lt 1.0) {

            $expectedWinner = "CPU"

        } else {

            $expectedWinner = "TIE"
        }

        if ($row.PerformanceWinner -cne $expectedWinner) {

            throw "$Name contains an inconsistent performance winner."
        }
    }

    return $rows
}

# Calculate the percentage execution time reduction.
# Negative values represent performance regression.
function Get-TimeReduction {

    param(
        [double]$Before,
        [double]$After
    )

    if ($Before -le 0) {

        throw "Baseline timing must be positive."
    }

    return (
        ($Before - $After) / $Before
    ) * 100.0
}

# Verify that two benchmark configurations are equivalent.
function Assert-MatchingConfiguration {

    param(
        $Baseline,
        $Optimized
    )

    foreach ($field in $metadataFields) {

        $before = Get-Integer $Baseline.$field

        $after = Get-Integer $Optimized.$field

        if ($before -ne $after) {

            throw "Configuration mismatch: $field. Baseline=$before Optimized=$after"
        }
    }
}

# Validate optional comparison CSV destination.
function Resolve-ComparisonPath {

    param(
        [string]$Path
    )

    if ([string]::IsNullOrWhiteSpace($Path)) {

        return $null
    }

    $resolvedPath =
        $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath(
            $Path
        )

    if ([System.IO.Path]::GetExtension(
        $resolvedPath
    ) -ne ".csv") {

        throw "Comparison output must use the .csv extension."
    }

    $parentDirectory = Split-Path `
        -Parent $resolvedPath

    if (-not (Test-Path `
        -LiteralPath $parentDirectory `
        -PathType Container)) {

        throw "Comparison output directory does not exist."
    }

    if (Test-Path -LiteralPath $resolvedPath) {

        throw "Comparison output already exists."
    }

    return $resolvedPath
}

Write-Host "================================================"
Write-Host "CyberShield - CUDA Performance Comparison"
Write-Host "Muhammad Hamza Naseer - 247121"
Write-Host "Sultan Majeed - 247187"
Write-Host "================================================"

try {

    $baselineResolved = (
        Resolve-Path -LiteralPath $BaselineCsvPath
    ).ProviderPath

    $optimizedResolved = (
        Resolve-Path -LiteralPath $OptimizedCsvPath
    ).ProviderPath

    if ([string]::Equals(
        $baselineResolved,
        $optimizedResolved,
        [System.StringComparison]::OrdinalIgnoreCase
    )) {

        throw "Baseline and optimized CSV files must be different."
    }

    $resolvedComparisonPath = Resolve-ComparisonPath `
        -Path $ComparisonCsvPath

    $baselineRows = @(
        Read-BenchmarkSummary `
            -Path $baselineResolved `
            -Name "Baseline"
    )

    $optimizedRows = @(
        Read-BenchmarkSummary `
            -Path $optimizedResolved `
            -Name "Optimized"
    )

    if ($baselineRows.Count -ne $optimizedRows.Count) {

        throw "Baseline and optimized configuration counts differ."
    }

    $optimizedByConfiguration = @{}

    foreach ($row in $optimizedRows) {

        $id = Get-Integer $row.Configuration

        $optimizedByConfiguration[$id] = $row
    }

    $comparisonRecords = New-Object `
        'System.Collections.Generic.List[object]'

    $improved = 0
    $regressed = 0
    $unchanged = 0

    Write-Host ""
    Write-Host "Baseline CSV: $baselineResolved"
    Write-Host "Optimized CSV: $optimizedResolved"

    Write-Host "Configurations: $($baselineRows.Count)"
    Write-Host "Timing units: milliseconds"
    Write-Host "Comparison method: median execution times"

    foreach ($baseline in $baselineRows) {

        $id = Get-Integer $baseline.Configuration

        if (-not $optimizedByConfiguration.ContainsKey(
            $id
        )) {

            throw "Missing optimized configuration: $id"
        }

        $optimized = $optimizedByConfiguration[$id]

        Assert-MatchingConfiguration `
            -Baseline $baseline `
            -Optimized $optimized

        $baselineCpu = Get-Number `
            $baseline.CpuMedianMs

        $optimizedCpu = Get-Number `
            $optimized.CpuMedianMs

        $baselineSpread = Get-Number `
            $baseline.GpuSpreadMedianMs

        $optimizedSpread = Get-Number `
            $optimized.GpuSpreadMedianMs

        $baselineGpu = Get-Number `
            $baseline.GpuTotalMedianMs

        $optimizedGpu = Get-Number `
            $optimized.GpuTotalMedianMs

        $baselineDeviation = Get-Number `
            $baseline.GpuTotalStdDevMs

        $optimizedDeviation = Get-Number `
            $optimized.GpuTotalStdDevMs

        $baselineSpeedup = Get-Number `
            $baseline.MedianBasedSpeedup

        $optimizedSpeedup = Get-Number `
            $optimized.MedianBasedSpeedup

        $spreadReduction = Get-TimeReduction `
            -Before $baselineSpread `
            -After $optimizedSpread

        $gpuReduction = Get-TimeReduction `
            -Before $baselineGpu `
            -After $optimizedGpu

        $acceleration =
            $baselineGpu / $optimizedGpu

        $timeSaved =
            $baselineGpu - $optimizedGpu

        if ($optimizedGpu -lt $baselineGpu) {

            $status = "IMPROVED"

            $improved++

        } elseif ($optimizedGpu -gt $baselineGpu) {

            $status = "REGRESSED"

            $regressed++

        } else {

            $status = "UNCHANGED"

            $unchanged++
        }

        $record = [PSCustomObject][ordered]@{

            Configuration = $id

            Computers = [int]$baseline.Computers

            Steps = [int]$baseline.Steps

            BlockSize = [int]$baseline.BlockSize

            Warmups = [int]$baseline.Warmups

            Trials = [int]$baseline.Trials

            BaselineCpuMedianMs =
                Format-Number $baselineCpu

            OptimizedCpuMedianMs =
                Format-Number $optimizedCpu

            BaselineGpuSpreadMedianMs =
                Format-Number $baselineSpread

            OptimizedGpuSpreadMedianMs =
                Format-Number $optimizedSpread

            GpuSpreadReductionPercent =
                Format-Number $spreadReduction

            BaselineGpuTotalMedianMs =
                Format-Number $baselineGpu

            OptimizedGpuTotalMedianMs =
                Format-Number $optimizedGpu

            GpuTotalTimeSavedMs =
                Format-Number $timeSaved

            GpuTotalReductionPercent =
                Format-Number $gpuReduction

            GpuAccelerationFactor =
                Format-Number $acceleration

            BaselineGpuTotalStdDevMs =
                Format-Number $baselineDeviation

            OptimizedGpuTotalStdDevMs =
                Format-Number $optimizedDeviation

            BaselineMedianBasedSpeedup =
                Format-Number $baselineSpeedup

            OptimizedMedianBasedSpeedup =
                Format-Number $optimizedSpeedup

            BaselineWinner =
                $baseline.PerformanceWinner

            OptimizedWinner =
                $optimized.PerformanceWinner

            PerformanceStatus = $status

            Correctness = "PASS"
        }

        $comparisonRecords.Add($record)
    }

    Write-Host ""
    Write-Host "=== GPU PROPAGATION COMPARISON ==="

    $comparisonRecords |
        Select-Object `
            Computers, `
            @{Name="BeforeMs";Expression={
                $_.BaselineGpuSpreadMedianMs
            }}, `
            @{Name="AfterMs";Expression={
                $_.OptimizedGpuSpreadMedianMs
            }}, `
            @{Name="ReductionPct";Expression={
                $_.GpuSpreadReductionPercent
            }} |
        Format-Table -AutoSize |
        Out-Host

    Write-Host ""
    Write-Host "=== GPU TOTAL EXECUTION COMPARISON ==="

    $comparisonRecords |
        Select-Object `
            Computers, `
            @{Name="BeforeMs";Expression={
                $_.BaselineGpuTotalMedianMs
            }}, `
            @{Name="AfterMs";Expression={
                $_.OptimizedGpuTotalMedianMs
            }}, `
            @{Name="ReductionPct";Expression={
                $_.GpuTotalReductionPercent
            }}, `
            @{Name="Acceleration";Expression={
                $_.GpuAccelerationFactor + "x"
            }}, `
            PerformanceStatus |
        Format-Table -AutoSize |
        Out-Host

    Write-Host ""
    Write-Host "=== CPU/GPU SPEEDUP COMPARISON ==="

    $comparisonRecords |
        Select-Object `
            Computers, `
            @{Name="Before";Expression={
                $_.BaselineMedianBasedSpeedup + "x"
            }}, `
            @{Name="After";Expression={
                $_.OptimizedMedianBasedSpeedup + "x"
            }}, `
            OptimizedWinner, `
            Correctness |
        Format-Table -AutoSize |
        Out-Host

    Write-Host ""
    Write-Host "=== GPU TIMING VARIATION ==="

    $comparisonRecords |
        Select-Object `
            Computers, `
            @{Name="BaselineStdDevMs";Expression={
                $_.BaselineGpuTotalStdDevMs
            }}, `
            @{Name="OptimizedStdDevMs";Expression={
                $_.OptimizedGpuTotalStdDevMs
            }} |
        Format-Table -AutoSize |
        Out-Host

    if ($resolvedComparisonPath) {

        $comparisonRecords |
            Export-Csv `
                -LiteralPath $resolvedComparisonPath `
                -NoTypeInformation `
                -Encoding UTF8 `
                -NoClobber

        $exportedRows = @(
            Import-Csv `
                -LiteralPath $resolvedComparisonPath
        )

        if ($exportedRows.Count -ne
            $comparisonRecords.Count) {

            throw "Comparison CSV record count mismatch."
        }

        Write-Host ""
        Write-Host "=== COMPARISON CSV EXPORT ==="

        Write-Host "Output file: $resolvedComparisonPath"

        Write-Host "Exported configurations: $($exportedRows.Count)"

        Write-Host "CSV verification: PASS" `
            -ForegroundColor Green
    }

    Write-Host ""
    Write-Host "================================================"
    Write-Host "       CUDA PERFORMANCE COMPARISON SUMMARY"
    Write-Host "================================================"

    Write-Host "Configurations compared: $($comparisonRecords.Count)"
    Write-Host "Improved configurations: $improved"
    Write-Host "Regressed configurations: $regressed"
    Write-Host "Unchanged configurations: $unchanged"

    Write-Host "Configuration matching: PASS"
    Write-Host "Correctness records: PASS"

    Write-Host "================================================"

    Write-Host ""
    Write-Host "Interpretation:"
    Write-Host "Positive reduction indicates lower observed execution time."
    Write-Host "Negative reduction indicates higher observed execution time."
    Write-Host "Acceleration above 1.0x indicates faster optimized GPU execution."
    Write-Host "CPU/GPU speedup above 1.0x indicates faster GPU execution than CPU."
    Write-Host "Timing variability may influence observed differences."

    Write-Host ""

    Write-Host "CUDA PERFORMANCE COMPARISON COMPLETED SUCCESSFULLY" `
        -ForegroundColor Green

    exit 0

} catch {

    Write-Host ""

    Write-Host "CUDA PERFORMANCE COMPARISON FAILED" `
        -ForegroundColor Red

    Write-Host $_.Exception.Message `
        -ForegroundColor Red

    exit 1
}
