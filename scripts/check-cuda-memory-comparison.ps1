$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$compare = Join-Path $PSScriptRoot 'compare-cuda-memory.ps1'
$baseline = Join-Path $root 'docs/benchmarks/cuda-memory-baseline-repeated.csv'
$optimized = Join-Path $root 'docs/benchmarks/cuda-memory-optimized.csv'
$fixture = Join-Path $env:TEMP ('CyberShield-memory-compare-' + [guid]::NewGuid().ToString('N') + '.csv')

function Assert-Rejected {
    param([string] $ExpectedText)
    try {
        & $compare $baseline $fixture | Out-Null
    } catch {
        if ($_.Exception.Message -notlike "*$ExpectedText*") {
            throw
        }
        return
    }
    throw "Expected comparison rejection for $ExpectedText."
}

try {
    $identical = @(& $compare $baseline $baseline)
    if ($identical.Count -ne 24 -or ($identical | Where-Object { $_.SavedMs -ne 0 })) {
        throw 'Identical inputs produced a nonzero change.'
    }
    if (@($identical | Where-Object { $_.Metric -eq 'PropagationMs' -and $_.Steps -eq 0 -and $null -eq $_.ReductionPercent }).Count -ne 2) {
        throw 'The zero propagation reference must have no relative reduction.'
    }

    $matched = @(& $compare $baseline $optimized)
    if ($matched.Count -ne 24 -or ($matched | Where-Object { $_.Trials -ne 7 -or
            $_.BaselineMedianMs -lt $_.BaselineMinMs -or $_.OptimizedMedianMs -gt $_.OptimizedMaxMs })) {
        throw 'Unexpected matched comparison statistics.'
    }

    Import-Csv -LiteralPath $baseline | Select-Object -Skip 1 |
        Export-Csv -LiteralPath $fixture -Encoding UTF8 -NoTypeInformation
    Assert-Rejected 'scenario records'

    Import-Csv -LiteralPath $baseline | Where-Object { [int]$_.Trial -lt 7 } |
        Export-Csv -LiteralPath $fixture -Encoding UTF8 -NoTypeInformation
    Assert-Rejected 'Trial counts differ'

    Import-Csv -LiteralPath $baseline | ForEach-Object {
        $_.Architecture = 'sm_80'
        $_
    } | Export-Csv -LiteralPath $fixture -Encoding UTF8 -NoTypeInformation
    Assert-Rejected 'architecture'

    $negative = @(Import-Csv -LiteralPath $baseline)
    $negative[0].UploadMs = '-0.001'
    $negative | Export-Csv -LiteralPath $fixture -Encoding UTF8 -NoTypeInformation
    Assert-Rejected 'Invalid UploadMs'

    Write-Host 'CUDA memory comparison checks passed.'
} finally {
    if (Test-Path -LiteralPath $fixture -PathType Leaf) {
        Remove-Item -LiteralPath $fixture
    }
}
