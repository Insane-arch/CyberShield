param(
    [Parameter(Mandatory)]
    [string]$BindAddress,

    [ValidateRange(1, 10000)]
    [int]$Sessions = 6,

    [string]$ClassDirectory = "out"
)

$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$classes = if ([IO.Path]::IsPathRooted($ClassDirectory)) {
    [IO.Path]::GetFullPath($ClassDirectory)
} else {
    [IO.Path]::GetFullPath((Join-Path $root $ClassDirectory))
}
$java = (Get-Command java.exe -CommandType Application -ErrorAction Stop).Source

$ports = @(5001, 5002, 5003)

$workerClass = Join-Path $classes "cybershield\WorkerServer.class"

if (-not (Test-Path -LiteralPath $workerClass -PathType Leaf)) {
    throw "WorkerServer.class is missing in $classes. Compile the distributed backend first."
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

    $startup = [Diagnostics.Stopwatch]::StartNew()
    do {
        $listeners = @(Get-NetTCPConnection -State Listen -ErrorAction SilentlyContinue |
            Where-Object LocalAddress -eq $BindAddress)
        $active = @()
        $missing = @()

        for ($index = 0; $index -lt $workers.Count; $index++) {
            $worker = $workers[$index]
            $port = $ports[$index]
            $worker.Refresh()

            if ($worker.HasExited) {
                throw "Worker on port $port exited with code $($worker.ExitCode) during startup."
            }

            $listener = $listeners | Where-Object { $_.LocalPort -eq $port -and $_.OwningProcess -eq $worker.Id }
            if ($listener) {
                $active += $listener
            } else {
                $missing += $port
            }
        }

        if ($missing.Count -gt 0 -and $startup.ElapsedMilliseconds -lt 5000) {
            Start-Sleep -Milliseconds 100
        }
    } while ($missing.Count -gt 0 -and $startup.ElapsedMilliseconds -lt 5000)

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