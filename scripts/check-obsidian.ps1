param([switch]$Desktop)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Push-Location $root
try {
    & powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/build-desktop.ps1
    if ($LASTEXITCODE) { throw 'Desktop compilation failed' }
    $classes = (Get-ChildItem out -Directory -Filter 'desktop-*' | Sort-Object LastWriteTime -Descending | Select-Object -First 1).FullName
    $backend = Join-Path $root ("out\checks-backend-" + [guid]::NewGuid().ToString('N'))
    $sources = @(Get-ChildItem 'backend\src\cybershield\*.java' -File | ForEach-Object FullName)
    & javac.exe --release 25 -encoding UTF-8 -d $backend @sources
    if ($LASTEXITCODE) { throw 'Backend compilation failed' }
    foreach ($test in @('SimulationChecks','CpuSchedulingChecks','CpuExecutionChecks','ComparisonChecks',
            'HistoryReportingChecks','ComparisonIntegrationChecks','LabScenarioChecks','ExecutionAdvisorChecks',
            'DistributionChecks','PrintReportChecks','RecoveryChecks')) {
        & java.exe '-Djava.awt.headless=true' -cp $classes "cybershield.$test"
        if ($LASTEXITCODE) { throw "$test failed" }
    }
    foreach ($test in @('ClusterChecks','DistributedIntegrationChecks')) {
        & java.exe -cp $classes "cybershield.$test" $backend
        if ($LASTEXITCODE) { throw "$test failed" }
    }
    foreach ($test in @('DesktopAppearanceChecks','DesktopShellChecks','DesktopCommandChecks',
            'LabInteractionChecks','LocalApplicationChecks')) {
        & java.exe -cp $classes "cybershield.$test"
        if ($LASTEXITCODE) { throw "$test failed" }
    }
    if ($Desktop) {
        foreach ($test in @('DesktopNetworkChecks','DesktopFullscreenChecks')) {
            & java.exe -cp $classes "cybershield.$test"
            if ($LASTEXITCODE) { throw "$test failed" }
        }
    }
} finally {
    Pop-Location
}
