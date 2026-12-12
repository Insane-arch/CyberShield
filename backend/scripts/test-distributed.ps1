param(
    [switch]$CoreOnly,
    [switch]$KeepArtifacts
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
$tempRoot = (Resolve-Path -LiteralPath ([IO.Path]::GetTempPath())).ProviderPath.TrimEnd('\', '/')
$workspaceName = "CyberShield-verification-$([Guid]::NewGuid().ToString('N'))"
$workspace = Join-Path $tempRoot $workspaceName
[void](New-Item -ItemType Directory -Path $workspace)
$verified = $false

function Invoke-Verification([string]$Name, [scriptblock]$Command) {
    $log = Join-Path $workspace "$Name.log"
    $ErrorActionPreference = "Continue"
    try {
        & $Command *> $log
        $succeeded = $?
        $code = $LASTEXITCODE
    } catch {
        $_ | Out-File -LiteralPath $log -Append
        Get-Content -LiteralPath $log -Tail 40 | Out-Host
        throw [InvalidOperationException]::new("$Name failed. Full log: $log", $_.Exception)
    }
    if (!$succeeded -or $code -ne 0) {
        Get-Content -LiteralPath $log -Tail 40 | Out-Host
        throw "$Name returned exit code $code. Full log: $log"
    }
    Write-Host "PASS: $Name"
}

try {
    $java = (Get-Command java.exe -CommandType Application).Source
    $javac = (Get-Command javac.exe -CommandType Application).Source
    foreach ($directory in @("src", "mpi-java", "scripts", "tests")) {
        Copy-Item -LiteralPath (Join-Path $projectRoot $directory) -Destination $workspace -Recurse
    }
    $scripts = Join-Path $workspace "scripts"
    $core = Join-Path $workspace "out"
    $testClasses = Join-Path $workspace "test-classes"
    [void](New-Item -ItemType Directory -Path $testClasses)
    $testSources = @(Get-ChildItem -LiteralPath (Join-Path $workspace "tests\cybershield") -Filter "*.java" -File |
        Select-Object -ExpandProperty FullName)

    Invoke-Verification "fresh-build" { & (Join-Path $scripts "build-mpj.ps1") -CoreOnly:$CoreOnly }
    $buildCheckArguments = @()
    if ($CoreOnly) {
        $buildCheckArguments += "-CoreOnly"
    }
    Invoke-Verification "build-portability" { & powershell.exe -NoProfile -ExecutionPolicy Bypass -File (Join-Path $scripts "test-build-portability.ps1") @buildCheckArguments }
    Invoke-Verification "core-test-compilation" { & $javac -encoding UTF-8 -cp $core -d $testClasses @testSources }
    $coreClasspath = $testClasses + [IO.Path]::PathSeparator + $core
    $suites = @("SimulationChecks", "CoordinatorRetryChecks", "DistributedBatchChecks", "WorkerProtocolChecks",
        "WorkerBatchChecks", "WorkerConfigurationChecks", "WorkerMonitorChecks", "WorkerHealthIntegrationChecks",
        "SocketBatchBenchmarkChecks", "GraphCheckpointChecks", "CheckpointRecoveryProcessChecks",
        "WorkerSessionDeadlineChecks", "MpjOutputChecks", "MpjProcessTreeChecks", "ExperimentProvenanceChecks")
    $suites += @("DurableTaskIdentityChecks", "DurableTaskResultsChecks", "DurableWorkerChecks")
    foreach ($suite in $suites) {
        Invoke-Verification $suite { & $java -cp $coreClasspath "cybershield.$suite" }
    }
    foreach ($suite in @("test-worker-timeout", "test-coordinator-timeout", "test-persistent-worker")) {
        Invoke-Verification $suite { & (Join-Path $scripts "$suite.ps1") }
        Get-Content -LiteralPath (Join-Path $workspace "$suite.log") |
            Select-String "Total checks" | ForEach-Object { Write-Host $_.Line }
    }
    if (!$CoreOnly) {
        Invoke-Verification "test-mpj" { & powershell.exe -NoProfile -ExecutionPolicy Bypass -File (Join-Path $scripts "test-mpj.ps1") }
        Invoke-Verification "MpjBatchExecutionChecks" {
            & $java -cp $coreClasspath cybershield.MpjBatchExecutionChecks $core
        }
        Invoke-Verification "MpjGraphExecutionChecks" {
            & $java -cp $coreClasspath cybershield.MpjGraphExecutionChecks $core
        }
        Invoke-Verification "GraphCheckpointIntegrationChecks" {
            & $java -cp $coreClasspath cybershield.GraphCheckpointIntegrationChecks $core
        }
        Invoke-Verification "ExperimentArchiveChecks" {
            & $java -cp $coreClasspath cybershield.ExperimentArchiveChecks $core
        }
        $mpjClasspath = @($testClasses, $core, (Join-Path $core "mpi"), (Join-Path $env:MPJ_HOME "lib\mpj.jar")) -join
            [IO.Path]::PathSeparator
        $mpjTests = @(Get-ChildItem -LiteralPath (Join-Path $workspace "tests\cybershieldmpi") -Filter "*.java" -File |
            Select-Object -ExpandProperty FullName)
        Invoke-Verification "mpj-test-compilation" { & $javac -encoding UTF-8 -cp $mpjClasspath -d $testClasses @mpjTests }
        Invoke-Verification "DistributedBackendMatrixChecks" {
            & $java -cp $coreClasspath cybershield.DistributedBackendMatrixChecks $testClasses $core
        }
        Invoke-Verification "BatchResultChecks" { & $java -cp $mpjClasspath cybershieldmpi.BatchResultChecks }
        Invoke-Verification "ChainPartitionChecks" { & $java -cp $mpjClasspath cybershieldmpi.ChainPartitionChecks }
        Invoke-Verification "SequentialStepReferenceChecks" {
            & $java -cp $mpjClasspath cybershieldmpi.SequentialStepReferenceChecks
        }
        Invoke-Verification "GraphStepFaultChecks" {
            & $java -cp $mpjClasspath cybershieldmpi.GraphStepFaultChecks $testClasses $core
        }
        Invoke-Verification "BoundaryExchangeChecks" {
            & $java -cp $mpjClasspath cybershieldmpi.BoundaryExchangeChecks
        }
        Invoke-Verification "GraphTopologyChecks" { & $java -cp $mpjClasspath cybershieldmpi.GraphTopologyChecks }
        Invoke-Verification "GraphPartitionChecks" { & $java -cp $mpjClasspath cybershieldmpi.GraphPartitionChecks }
        Invoke-Verification "GraphReferenceChecks" { & $java -cp $mpjClasspath cybershieldmpi.GraphReferenceChecks }
        Invoke-Verification "GraphPartitionStateChecks" { & $java -cp $mpjClasspath cybershieldmpi.GraphPartitionStateChecks }
        Invoke-Verification "GraphExecutionConfigChecks" { & $java -cp $mpjClasspath cybershieldmpi.GraphExecutionConfigChecks }
        Invoke-Verification "GraphMpiEngineChecks" { & $java -cp $mpjClasspath cybershieldmpi.GraphMpiEngineChecks }
        Invoke-Verification "MpiMicrobenchmarkChecks" { & $java -cp $mpjClasspath cybershieldmpi.MpiMicrobenchmarkChecks }
    }

    $verified = $true
    Write-Host "Distributed verification passed."
} finally {
    if ($verified -and !$KeepArtifacts) {
        $resolvedWorkspace = (Resolve-Path -LiteralPath $workspace).ProviderPath
        if ($resolvedWorkspace -ne (Join-Path $tempRoot $workspaceName)) {
            throw "Unexpected verification directory. Preserved files at $resolvedWorkspace."
        }
        Remove-Item -LiteralPath $resolvedWorkspace -Recurse -Force
    } else {
        Write-Host "Verification logs and classes: $workspace"
    }
}
