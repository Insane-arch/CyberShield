param(
    [int[]]$Ports = @(5001, 5002, 5003),

    [ValidateRange(1, 100)]
    [int]$LogLines = 5
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot

if ($Ports.Count -eq 0 -or @($Ports | Sort-Object -Unique).Count -ne $Ports.Count -or
        @($Ports | Where-Object { $_ -lt 1 -or $_ -gt 65535 }).Count -gt 0) {
    throw "Supply distinct worker ports between 1 and 65535."
}

Write-Host "CyberShield - LAN Worker Monitor"
Write-Host "Sultan Majeed - 247187"

$latest = Get-ChildItem `
    -LiteralPath (Join-Path $root "out") `
    -Directory -Filter "lan-workers-*" |
    Sort-Object LastWriteTime -Descending |
    Select-Object -First 1

$listeners = @(
    Get-NetTCPConnection -State Listen
)

$ready = 0

foreach ($port in $Ports) {
    Write-Host "`n=== WORKER PORT $port ==="

    $connections = @(
        $listeners | Where-Object LocalPort -eq $port
    )

    if ($connections.Count -eq 0) {
        Write-Warning "Worker is not listening."
        continue
    }

    foreach ($connection in $connections) {
        $process = Get-Process `
            -Id $connection.OwningProcess `
            -ErrorAction SilentlyContinue

        if (-not $process) {
            Write-Warning "Process no longer available."
            continue
        }

        Write-Host "Address: $($connection.LocalAddress)"
        Write-Host "Port: $port"
        Write-Host "PID: $($process.Id)"
        Write-Host "Process: $($process.ProcessName)"

        $memory = [math]::Round($process.WorkingSet64 / 1MB, 2)

        Write-Host "Memory: $memory MB"

        if ($process.ProcessName -eq "java") {
            Write-Host "Status: JAVA LISTENER READY" -ForegroundColor Green
        }
        else {
            Write-Warning "Unexpected listener process."
        }
    }

    if ($latest) {
        $log = Join-Path $latest.FullName "worker-$port.log"

        if (Test-Path $log) {
            Write-Host "--- Recent worker output ---"
            Get-Content -LiteralPath $log -Tail $LogLines

            $readyLog = Select-String `
                -LiteralPath $log `
                -Pattern "Waiting for coordinator" `
                -SimpleMatch -Quiet

            $javaListener = @(
                $connections | Where-Object {
                    (Get-Process -Id $_.OwningProcess `
                        -ErrorAction SilentlyContinue).ProcessName -eq "java"
                }
            )

            if ($readyLog -and $javaListener.Count -gt 0) {
                $ready++
            }
        }
    }
}

Write-Host "`n=== MONITOR SUMMARY ==="
Write-Host "Expected workers: $($Ports.Count)"
Write-Host "Ready indicators: $ready"

if ($ready -eq $Ports.Count) {
    Write-Host "WORKER MONITOR: PASS" -ForegroundColor Green
    exit 0
}

Write-Warning "Some workers could not be verified."
exit 1