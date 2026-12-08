[CmdletBinding()]
param(
    [Parameter(Mandatory)] [string] $OutputCsv,
    [ValidateRange(3, 10000)] [int[]] $Computers = @(129, 1000),
    [ValidateSet(32, 64, 128, 256, 512, 1024)] [int] $BlockSize = 128,
    [ValidateRange(0, 20)] [int] $Warmups = 1,
    [ValidateRange(1, 100)] [int] $Trials = 3,
    [ValidatePattern('^sm_[0-9]+[a-z]?$')] [string] $Architecture = 'sm_86',
    [string] $SourceDirectory = (Join-Path (Split-Path -Parent $PSScriptRoot) 'cuda')
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$source = (Resolve-Path -LiteralPath (Join-Path $SourceDirectory 'CudaContainment.cu')).ProviderPath
$sourceHash = (Get-FileHash -LiteralPath $source -Algorithm SHA256).Hash
$target = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputCsv)
$parent = Split-Path -Parent $target
if (!(Test-Path -LiteralPath $parent -PathType Container)) {
    throw 'The memory-profile output needs an existing parent directory.'
}
if (Test-Path -LiteralPath $target) {
    throw 'Choose a new memory-profile output file. Existing results are preserved.'
}

$tempRoot = [IO.Path]::GetFullPath([IO.Path]::GetTempPath())
$build = Join-Path $tempRoot ('CyberShield-memory-' + [guid]::NewGuid().ToString('N'))
$pending = Join-Path $parent ('.cybershield-memory-' + [guid]::NewGuid().ToString('N') + '.csv')
$oldSource = $env:CYBERSHIELD_MEMORY_SOURCE
$oldExecutable = $env:CYBERSHIELD_MEMORY_EXE
$oldArchitecture = $env:CYBERSHIELD_MEMORY_ARCH
$culture = [Globalization.CultureInfo]::InvariantCulture
$rows = [Collections.Generic.List[object]]::new()
Push-Location -LiteralPath $root
try {
    $null = New-Item -ItemType Directory -Path $build
    $env:CYBERSHIELD_MEMORY_SOURCE = $source
    $env:CYBERSHIELD_MEMORY_EXE = Join-Path $build 'CudaContainmentProfile.exe'
    $env:CYBERSHIELD_MEMORY_ARCH = $Architecture
    & cmd.exe /d /c 'call scripts\setup-cuda-env.cmd && nvcc -std=c++17 -arch=%CYBERSHIELD_MEMORY_ARCH% -DCYBERSHIELD_PROFILE_MEMORY "%CYBERSHIELD_MEMORY_SOURCE%" -o "%CYBERSHIELD_MEMORY_EXE%"'
    if ($LASTEXITCODE -ne 0) {
        throw "The diagnostic CUDA build failed with exit code $LASTEXITCODE."
    }
    foreach ($count in $Computers) {
        foreach ($steps in @(0, ($count - 1))) {
            for ($iteration = 1 - $Warmups; $iteration -le $Trials; $iteration++) {
                $stdout = @(& $env:CYBERSHIELD_MEMORY_EXE $steps $count $BlockSize)
                if ($LASTEXITCODE -ne 0 -or $stdout -notcontains 'All 4 CPU/GPU state comparisons passed.') {
                    throw "The $count-computer, $steps-step CUDA verification failed on iteration $iteration."
                }
                $profiles = @($stdout | Where-Object { $_ -like 'MEMORY_PROFILE,*' })
                if ($profiles.Count -ne 4) {
                    throw "Expected four memory profiles from the $count-computer, $steps-step run."
                }
                if ($iteration -lt 1) {
                    continue
                }
                foreach ($profile in $profiles) {
                    $fields = $profile.Split(',')
                    if ($fields.Length -ne 8) {
                        throw "Invalid memory profile record: $profile"
                    }
                    $measurements = @($fields[2..7] | ForEach-Object {
                        $number = [double]::Parse($_, $culture)
                        if ([double]::IsNaN($number) -or [double]::IsInfinity($number) -or $number -lt 0) {
                            throw "Invalid CUDA memory interval: $_"
                        }
                        $number.ToString('F6', $culture)
                    })
                    $rows.Add([PSCustomObject][ordered]@{
                        SourceSha256 = $sourceHash
                        Architecture = $Architecture
                        Computers = $count
                        Steps = $steps
                        BlockSize = $BlockSize
                        Warmups = $Warmups
                        Trial = $iteration
                        Scenario = $fields[1]
                        AllocationMs = $measurements[0]
                        UploadMs = $measurements[1]
                        DownloadMs = $measurements[2]
                        ReleaseMs = $measurements[3]
                        PropagationMs = $measurements[4]
                        GpuTotalMs = $measurements[5]
                        Correctness = 'PASS'
                    })
                }
            }
        }
    }

    $rows | Export-Csv -LiteralPath $pending -NoTypeInformation -Encoding UTF8
    [IO.File]::Move($pending, $target)
    Write-Host "Verified $($rows.Count) scenario profiles in $target"
} finally {
    Pop-Location
    $env:CYBERSHIELD_MEMORY_SOURCE = $oldSource
    $env:CYBERSHIELD_MEMORY_EXE = $oldExecutable
    $env:CYBERSHIELD_MEMORY_ARCH = $oldArchitecture
    if (Test-Path -LiteralPath $pending -PathType Leaf) {
        Remove-Item -LiteralPath $pending
    }
    if (Test-Path -LiteralPath $build -PathType Container) {
        $resolved = (Resolve-Path -LiteralPath $build).ProviderPath
        if ($resolved -eq $build -and [IO.Path]::GetDirectoryName($resolved) -eq $tempRoot.TrimEnd('\', '/')) {
            Remove-Item -LiteralPath $resolved -Recurse -Force
        }
    }
}
