param(
    [Parameter(Mandatory)]
    [string]$BindAddress,

    [ValidateRange(1, 10000)]
    [int]$Sessions = 6
)

$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$classes = Join-Path $root "out"
$java = (Get-Command java.exe -ErrorAction Stop).Source

$ports = @(5001, 5002, 5003)

$workerClass = Join-Path $classes "cybershield\WorkerServer.class"

if (-not (Test-Path -LiteralPath $workerClass)) {
    throw "Compile the distributed backend first."
}

$addresses = @(
    Get-NetIPAddress -AddressFamily IPv4 |
    Select-Object -ExpandProperty IPAddress
)

if ($BindAddress -notin $addresses) {
    throw "Bind address does not belong to this machine."
}

if ($BindAddress -eq "0.0.0.0") {
    throw "Select a specific private LAN address."
}

$listeners = @(
    Get-NetTCPConnection -State Listen -ErrorAction SilentlyContinue
)

foreach ($port in $ports) {
    if ($port -in $listeners.LocalPort) {
        throw "Port $port is already occupied."
    }
}

$logDirectory = Join-Path $root (
    "out\lan-workers-" + [guid]::NewGuid().ToString("N")
)

New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null

$workers = @()

try {
    foreach ($port in $ports) {
        $arguments = @(
            "-cp"
            ('"' + $classes + '"')
            "cybershield.WorkerServer"
            $BindAddress
            "$port"
            "10000"
            "$Sessions"
        )

        $process = Start-Process `
            -FilePath $java `
            -ArgumentList $arguments `
            -WorkingDirectory $root `
            -WindowStyle Hidden `
            -RedirectStandardOutput (Join-Path $logDirectory "worker-$port.log") `
            -RedirectStandardError (Join-Path $logDirectory "worker-$port.err.log") `
            -PassThru

        $workers += $process
        $null = $process.Handle

        Write-Host "Worker $port started. PID: $($process.Id)"
    }

    Start-Sleep -Seconds 2

    for ($index = 0; $index -lt $workers.Count; $index++) {
        $worker = $workers[$index]
        $worker.Refresh()

        if ($worker.HasExited) {
            throw "Worker on port $($ports[$index]) exited with code $($worker.ExitCode) during startup."
        }
    }

    $active = @(
        Get-NetTCPConnection -State Listen -ErrorAction SilentlyContinue |
        Where-Object {
            $_.LocalAddress -eq $BindAddress -and
            $_.LocalPort -in $ports -and
            $_.OwningProcess -in $workers.Id
        }
    )

    $missing = @($ports | Where-Object { $_ -notin $active.LocalPort })
    if ($missing.Count -gt 0) {
        throw "Workers never listened on expected ports: $($missing -join ', ')."
    }

    $active |
        Select-Object LocalAddress, LocalPort, OwningProcess |
        Format-Table -AutoSize

    Write-Host "LAN WORKER DEPLOYMENT: PASS" -ForegroundColor Green
    Write-Host "Logs: $logDirectory"
    Write-Host "Worker PIDs: $($workers.Id -join ', ')"
}
catch {
    foreach ($worker in $workers) {
        if (-not $worker.HasExited) {
            Stop-Process -InputObject $worker -ErrorAction SilentlyContinue
        }
    }

    throw [InvalidOperationException]::new("$($_.Exception.Message) Logs: $logDirectory", $_.Exception)
}