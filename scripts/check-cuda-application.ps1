[CmdletBinding()]
param(
    [switch]$Native,
    [string]$CollaboratorClasses,
    [switch]$Mpi
)

$ErrorActionPreference = 'Stop'
if ($Mpi -and [string]::IsNullOrWhiteSpace($CollaboratorClasses)) {
    throw 'Supply -CollaboratorClasses when using -Mpi.'
}
if ($CollaboratorClasses) {
    $CollaboratorClasses = (Resolve-Path -LiteralPath $CollaboratorClasses).ProviderPath
}
$root = Split-Path -Parent $PSScriptRoot
$tempRoot = [IO.Path]::GetFullPath([IO.Path]::GetTempPath())
$classes = Join-Path $tempRoot ('CyberShield-application-' + [guid]::NewGuid().ToString('N'))

function Invoke-Check {
    param([string]$Name, [string[]]$Options = @())

    Write-Host "Running $Name"
    & java -cp $classes "cybershield.$Name" @Options
    if ($LASTEXITCODE -ne 0) {
        throw "$Name failed with exit code $LASTEXITCODE."
    }
}

Push-Location -LiteralPath $root
try {
    $null = New-Item -ItemType Directory -Path $classes
    $sources = @(Get-ChildItem -LiteralPath (Join-Path $root 'src/cybershield') -Filter '*.java' -File |
        ForEach-Object FullName)
    & javac --release 21 -encoding UTF-8 -d $classes @sources
    if ($LASTEXITCODE -ne 0) {
        throw "Java compilation failed with exit code $LASTEXITCODE."
    }

    Invoke-Check SimulationChecks
    Invoke-Check CpuSchedulingChecks
    Invoke-Check CpuExecutionChecks
    Invoke-Check ComparisonChecks
    Invoke-Check HistoryReportingChecks
    if ($Native -and $Mpi) {
        Invoke-Check ComparisonIntegrationChecks -Options @($root, $CollaboratorClasses)
    } else {
        Invoke-Check ComparisonIntegrationChecks
    }
    if ($CollaboratorClasses) {
        $distributedOptions = @($CollaboratorClasses)
        if ($Mpi) { $distributedOptions += '--mpi' }
        Invoke-Check DistributedIntegrationChecks -Options $distributedOptions
    }
    Invoke-Check CudaSimulationConfigChecks
    Invoke-Check CudaSimulationOutputChecks
    Invoke-Check CudaBlockSweepChecks
    Invoke-Check CudaMemoryDashboardChecks
    $benchmarkSuites = @('CudaBenchmarkChecks', 'CudaBenchmarkTrialCsvChecks',
        'CudaBenchmarkSummaryChecks', 'CudaOptimizationChecks')
    if ($Native) {
        Invoke-Check NativeProcessChecks
        Invoke-Check CudaEnvironmentChecks
        Invoke-Check CudaDeviceInfoChecks
        Invoke-Check CudaExecutionChecks -Options @('--native')
        foreach ($suite in $benchmarkSuites) {
            Invoke-Check $suite -Options @('--native')
        }
        Invoke-Check CudaApplicationChecks
        if ($Mpi) {
            Invoke-Check LocalApplicationChecks -Options @($CollaboratorClasses)
        } else {
            Invoke-Check LocalApplicationChecks
        }
    } else {
        Invoke-Check CudaExecutionChecks
        foreach ($suite in $benchmarkSuites) {
            Invoke-Check $suite
        }
        Invoke-Check CudaApplicationChecks -Options @('errors')
    }
    Write-Host 'CyberShield CUDA application verification passed.'
} finally {
    Pop-Location
    if (Test-Path -LiteralPath $classes -PathType Container) {
        $resolved = (Resolve-Path -LiteralPath $classes).ProviderPath
        if ($resolved -eq $classes -and [IO.Path]::GetDirectoryName($resolved) -eq $tempRoot.TrimEnd('\', '/')) {
            Remove-Item -LiteralPath $resolved -Recurse -Force
        }
    }
}
