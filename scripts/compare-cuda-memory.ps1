[CmdletBinding()]
param(
    [Parameter(Mandatory, Position=0)] [string] $BaselineCsv,
    [Parameter(Mandatory, Position=1)] [string] $OptimizedCsv,
    [string] $OutputCsv
)

$ErrorActionPreference = 'Stop'
$culture = [Globalization.CultureInfo]::InvariantCulture
$metrics = @('AllocationMs', 'UploadMs', 'DownloadMs', 'ReleaseMs', 'PropagationMs', 'GpuTotalMs')

function Read-Profile {
    param([string] $Path)

    $rows = @(Import-Csv -LiteralPath $Path)
    if (!$rows.Count -or @($rows.SourceSha256 | Select-Object -Unique).Count -ne 1) {
        throw 'A profile must contain verified measurements from one source fingerprint.'
    }
    $profiles = @{}
    foreach ($workload in ($rows | Group-Object Computers, Steps, BlockSize, Warmups, Architecture)) {
        $first = $workload.Group[0]
        $middle = [int][Math]::Floor([int]$first.Computers / 2) + 1
        $scenarios = @('No defence', 'Isolate Computer 1', "Isolate Computer $middle", "Protect Computer $middle")
        $repetitions = @($workload.Group | Group-Object Trial | Sort-Object {[int]$_.Name})
        $sums = @{}
        foreach ($metric in $metrics) {
            $sums[$metric] = [Collections.Generic.List[double]]::new()
        }
        for ($index = 0; $index -lt $repetitions.Count; $index++) {
            $trial = $repetitions[$index]
            if ([int]$trial.Name -ne ($index + 1) -or $trial.Count -ne 4 -or
                    ($trial.Group | Where-Object Correctness -ne 'PASS') -or
                    (Compare-Object -ReferenceObject $scenarios -DifferenceObject @($trial.Group.Scenario) -CaseSensitive)) {
                throw "Workload $($workload.Name) has missing, unverified or inconsistent scenario records."
            }
            foreach ($metric in $metrics) {
                $total = 0.0
                foreach ($scenario in $trial.Group) {
                    $raw = [string]$scenario.$metric
                    $number = [double]::Parse($raw, $culture)
                    if ([double]::IsNaN($number) -or [double]::IsInfinity($number) -or $number -lt 0) {
                        throw "Invalid $metric in workload $($workload.Name)."
                    }
                    $total += $number
                }
                $sums[$metric].Add($total)
            }
        }
        $profiles[$workload.Name] = [PSCustomObject]@{
            Computers = [int]$first.Computers
            Steps = [int]$first.Steps
            BlockSize = [int]$first.BlockSize
            Warmups = [int]$first.Warmups
            Architecture = $first.Architecture
            Trials = $repetitions.Count
            Sums = $sums
        }
    }
    return $profiles
}

function Get-Median {
    param([double[]] $Values)

    $sorted = @($Values | Sort-Object)
    $middle = [int][Math]::Floor($sorted.Count / 2)
    if (($sorted.Count % 2) -eq 0) {
        return ($sorted[$middle - 1] + $sorted[$middle]) / 2
    }
    return $sorted[$middle]
}

function Get-Statistics {
    param([double[]] $Values)

    $bounds = $Values | Measure-Object -Minimum -Maximum -Average
    $variance = ($Values | ForEach-Object {
        $difference = $_ - $bounds.Average
        $difference * $difference
    } | Measure-Object -Average).Average
    [PSCustomObject]@{
        Minimum = $bounds.Minimum
        Maximum = $bounds.Maximum
        Median = Get-Median $Values
        StdDev = [Math]::Sqrt($variance)
    }
}

$baseline = Read-Profile $BaselineCsv
$optimized = Read-Profile $OptimizedCsv
if (Compare-Object -ReferenceObject @($baseline.Keys) -DifferenceObject @($optimized.Keys)) {
    throw 'The baseline and optimized files must contain the same workloads, architecture and warm-up counts.'
}
$results = foreach ($key in ($baseline.Keys | Sort-Object { $baseline[$_].Computers }, { $baseline[$_].Steps })) {
    $before = $baseline[$key]
    $after = $optimized[$key]
    if ($before.Trials -ne $after.Trials) {
        throw "Trial counts differ for workload $key."
    }
    foreach ($metric in $metrics) {
        $baselineStats = Get-Statistics $before.Sums[$metric].ToArray()
        $optimizedStats = Get-Statistics $after.Sums[$metric].ToArray()
        $saved = $baselineStats.Median - $optimizedStats.Median
        [PSCustomObject][ordered]@{
            Computers = $before.Computers
            Steps = $before.Steps
            BlockSize = $before.BlockSize
            Warmups = $before.Warmups
            Architecture = $before.Architecture
            Trials = $before.Trials
            Metric = $metric
            BaselineMinMs = $baselineStats.Minimum
            BaselineMedianMs = $baselineStats.Median
            BaselineMaxMs = $baselineStats.Maximum
            BaselineStdDevMs = $baselineStats.StdDev
            OptimizedMinMs = $optimizedStats.Minimum
            OptimizedMedianMs = $optimizedStats.Median
            OptimizedMaxMs = $optimizedStats.Maximum
            OptimizedStdDevMs = $optimizedStats.StdDev
            SavedMs = $saved
            ReductionPercent = if ($baselineStats.Median -gt 0) { 100 * $saved / $baselineStats.Median } else { $null }
        }
    }
}

if ($OutputCsv) {
    $target = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputCsv)
    $parent = Split-Path -Parent $target
    if (!(Test-Path -LiteralPath $parent -PathType Container) -or (Test-Path -LiteralPath $target)) {
        throw 'Choose a new comparison CSV in an existing directory.'
    }
    $pending = Join-Path $parent ('.cybershield-memory-comparison-' + [guid]::NewGuid().ToString('N') + '.csv')
    try {
        $results | ForEach-Object {
            $fields = [ordered]@{}
            foreach ($field in $_.PSObject.Properties) {
                $fields[$field.Name] = if ($field.Value -is [double]) {
                    $field.Value.ToString('G17', $culture)
                } else {
                    $field.Value
                }
            }
            [PSCustomObject]$fields
        } | Export-Csv -LiteralPath $pending -Encoding UTF8 -NoTypeInformation
        [IO.File]::Move($pending, $target)
    } finally {
        if (Test-Path -LiteralPath $pending -PathType Leaf) {
            Remove-Item -LiteralPath $pending
        }
    }
}

$results
