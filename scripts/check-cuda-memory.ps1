[CmdletBinding()]
param([string] $Architecture = 'sm_86', [switch] $NativeRegression)

$ErrorActionPreference = 'Stop'
$tempRoot = [IO.Path]::GetFullPath([IO.Path]::GetTempPath())
$profile = Join-Path $tempRoot ('CyberShield-memory-check-' + [guid]::NewGuid().ToString('N') + '.csv')
try {
    & (Join-Path $PSScriptRoot 'measure-cuda-memory.ps1') -OutputCsv $profile -Computers @(3, 129) `
        -Architecture $Architecture -Warmups 0 -Trials 1 | Select-Object -Last 4
    $rows = @(Import-Csv -LiteralPath $profile)
    if ($rows.Count -ne 16 -or ($rows | Where-Object Correctness -ne 'PASS')) {
        throw 'Expected 16 verified CUDA memory scenarios.'
    }
    $culture = [Globalization.CultureInfo]::InvariantCulture
    foreach ($group in ($rows | Group-Object Computers, Steps)) {
        $cases = $group.Group
        for ($index = 0; $index -lt $cases.Count; $index++) {
            $row = $cases[$index]
            $allocation = [double]::Parse($row.AllocationMs, $culture)
            $release = [double]::Parse($row.ReleaseMs, $culture)
            $propagation = [double]::Parse($row.PropagationMs, $culture)
            $total = [double]::Parse($row.GpuTotalMs, $culture)
            if (($index -eq 0 -and $allocation -le 0) -or ($index -eq 3 -and $release -le 0) -or
                    ($index -ne 0 -and $allocation -ge 0.02) -or ($index -ne 3 -and $release -ge 0.02) -or
                    ($row.Steps -eq '0' -and $propagation -ne 0) -or $total -le 0) {
                throw "Unexpected memory lifecycle or timing for $($group.Name), $($row.Scenario)."
            }
        }
    }
    Write-Host 'CUDA memory lifecycle verification passed.'
} finally {
    if (Test-Path -LiteralPath $profile -PathType Leaf) {
        Remove-Item -LiteralPath $profile
    }
}

if ($NativeRegression) {
    $root = Split-Path -Parent $PSScriptRoot
    $fixture = Join-Path $tempRoot ('CyberShield-native-regression-' + [guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $fixture | Out-Null
    try {
        Copy-Item -LiteralPath @((Join-Path $root 'cuda'), (Join-Path $root 'scripts')) -Destination $fixture -Recurse
        Push-Location -LiteralPath $fixture
        try {
            & '.\scripts\build-cuda.cmd' $Architecture
            if ($LASTEXITCODE -ne 0) {
                throw 'The full native CUDA build and regression suite failed.'
            }
            & '.\scripts\check-cuda-propagation.ps1'
            if ($LASTEXITCODE -ne 0) {
                throw 'The optimized containment propagation checks failed.'
            }
        } finally {
            Pop-Location
        }
    } finally {
        $resolved = (Resolve-Path -LiteralPath $fixture).ProviderPath
        if ($resolved -eq $fixture -and [IO.Path]::GetDirectoryName($resolved) -eq $tempRoot.TrimEnd('\', '/')) {
            Remove-Item -LiteralPath $resolved -Recurse -Force
        }
    }
}
