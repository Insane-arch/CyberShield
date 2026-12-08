param(
    [Parameter(Mandatory)]
    [ValidateSet("Worker", "Coordinator", "Demo")]
    [string]$Mode,
    [string]$ClassDirectory = "out",
    [string]$BindAddress = "127.0.0.1",
    [ValidateRange(1, 65535)]
    [int]$Port = 5000,
    [ValidateRange(1, 2147483647)]
    [int]$ReadTimeoutMs = 10000,
    [ValidateRange(1, 2147483647)]
    [int]$MaxSessions = 1,
    [ValidateRange(0, 65535)]
    [int]$HealthPort = 0,
    [string[]]$Endpoints = @(),
    [ValidateRange(1, 2147483647)]
    [int]$ConnectTimeoutMs = 5000,
    [ValidateRange(0, 5)]
    [int]$MaxRetries = 0,
    [ValidateRange(0, 2147483647)]
    [int]$RetryDelayMs = 0
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
if (![IO.Path]::IsPathRooted($ClassDirectory)) {
    $ClassDirectory = Join-Path $projectRoot $ClassDirectory
}

if ($Mode -eq "Demo") {
    $out = Join-Path $projectRoot "out\benchmarks\socket-demo-$([Guid]::NewGuid().ToString('N'))"
    & (Join-Path $PSScriptRoot "run-socket-scaling.ps1") -WorkerCounts 3 -TaskCounts 3 -Computers 100 -Steps 99 `
        -Warmups 0 -Trials 1 -OutputDirectory $out -ClassDirectory $ClassDirectory
    Get-Content -LiteralPath (Join-Path $out "strong-3-tasks-3-workers.log")
    Get-ChildItem -LiteralPath $out -Filter "strong-3-tasks-3-workers-worker-*.log" |
        Where-Object Name -NotLike "*.err.log" |
        Select-String -Pattern "Sent task" |
        ForEach-Object Line
    exit 0
}

$java = (Get-Command java.exe -CommandType Application).Source
$program = if ($Mode -eq "Worker") { "WorkerServer" } else { "MultiWorkerCoordinator" }
if (!(Test-Path -LiteralPath (Join-Path $ClassDirectory "cybershield\$program.class"))) {
    throw "Build the core Java classes before running $program."
}
if ($Mode -eq "Worker") {
    $arguments = @("-cp", $ClassDirectory, "cybershield.WorkerServer", $BindAddress, "$Port",
        "$ReadTimeoutMs", "$MaxSessions")
    if ($HealthPort -gt 0) { $arguments += "$HealthPort" }
} else {
    $arguments = @("-Dcybershield.connectTimeoutMs=$ConnectTimeoutMs", "-Dcybershield.readTimeoutMs=$ReadTimeoutMs",
        "-Dcybershield.maxRetries=$MaxRetries", "-Dcybershield.retryDelayMs=$RetryDelayMs",
        "-cp", $ClassDirectory, "cybershield.MultiWorkerCoordinator") + $Endpoints
}
$ErrorActionPreference = "Continue"
& $java @arguments
exit $LASTEXITCODE
