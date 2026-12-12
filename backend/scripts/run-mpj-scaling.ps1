param(
    [ValidateRange(1, 12)]
    [int[]]$Ranks = @(1, 3, 5),
    [string]$OutputDirectory,
    [string]$ClassDirectory = "out"
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
$launcher = Join-Path $PSScriptRoot "run-mpj.ps1"
$rankCounts = @($Ranks | Sort-Object -Unique)
if ($rankCounts.Count -eq 0) {
    throw "Supply at least one rank count."
}
if (!$OutputDirectory) {
    $OutputDirectory = "out\benchmarks\mpj-scaling-$([Guid]::NewGuid().ToString('N'))"
}
if (![IO.Path]::IsPathRooted($OutputDirectory)) {
    $OutputDirectory = Join-Path $projectRoot $OutputDirectory
}
if (Test-Path -LiteralPath $OutputDirectory) {
    throw "Choose a new output directory to preserve existing measurements."
}
[void](New-Item -ItemType Directory -Path $OutputDirectory)

$baseline = $null
$baselineRanks = $rankCounts[0]
$summary = foreach ($rankCount in $rankCounts) {
    $output = @(& $launcher -Program BatchSpeedupBenchmark -Ranks $rankCount -ClassDirectory $ClassDirectory 6>&1)
    $code = $LASTEXITCODE
    $output | ForEach-Object { Write-Host $_ }
    if ($code -ne 0) {
        throw "MPJ benchmark failed with $rankCount ranks."
    }
    $locations = @($output | ForEach-Object { $_.ToString() } | Where-Object { $_ -like "CSV file: *" })
    if ($locations.Count -ne 1) {
        throw "MPJ benchmark did not report a single CSV path for $rankCount ranks."
    }
    $source = $locations[0].Substring("CSV file: ".Length).Trim()
    $name = "mpj-$rankCount-ranks.csv"
    $destination = Join-Path $OutputDirectory $name
    Copy-Item -LiteralPath $source -Destination $destination
    $rows = @(Import-Csv -LiteralPath $destination)
    $invariant = [Globalization.CultureInfo]::InvariantCulture
    $sequential = ($rows | ForEach-Object { [double]::Parse($_.sequential_ms, $invariant) } | Measure-Object -Average).Average
    $distributed = ($rows | ForEach-Object { [double]::Parse($_.mpj_ms, $invariant) } | Measure-Object -Average).Average
    if ($null -eq $baseline) { $baseline = $distributed }
    $ratio = $baseline / $distributed
    [PSCustomObject]@{
        ranks = $rankCount
        trials = $rows.Count
        sequential_mean_ms = $sequential
        mpj_mean_ms = $distributed
        speedup_vs_sequential = $sequential / $distributed
        relative_mpj_speedup = $ratio
        relative_scaling_efficiency = $ratio * $baselineRanks / $rankCount
        trials_csv = $name
    }
}
$summary | Export-Csv -LiteralPath (Join-Path $OutputDirectory "scaling-summary.csv") -NoTypeInformation
