param(
    [ValidateSet("Strong", "Weak")]
    [string]$Scaling = "Strong",
    [ValidateRange(1, 64)]
    [int[]]$WorkerCounts = @(1, 2, 4),
    [ValidateRange(1, 100)]
    [int[]]$TaskCounts = @(12),
    [ValidateRange(3, 1000)]
    [int]$Computers = 200,
    [ValidateRange(0, 1000)]
    [int]$Steps = 199,
    [ValidateRange(0, 2147483647)]
    [int]$Warmups = 2,
    [ValidateRange(1, 2147483647)]
    [int]$Trials = 5,
    [ValidateRange(1, 2147483647)]
    [int]$TimeoutSeconds = 90,
    [string]$OutputDirectory,
    [string]$ClassDirectory = "out"
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
$java = (Get-Command java.exe -CommandType Application).Source

function Resolve-ProjectPath([string]$Path) {
    if ([IO.Path]::IsPathRooted($Path)) {
        return [IO.Path]::GetFullPath($Path)
    }
    return [IO.Path]::GetFullPath((Join-Path $projectRoot $Path))
}

function Start-LoggedJava([string]$Name, [string[]]$Arguments) {
    $log = Join-Path $OutputDirectory "$Name.log"
    $errors = Join-Path $OutputDirectory "$Name.err.log"
    $process = Start-Process -FilePath $java -ArgumentList $Arguments -WorkingDirectory $projectRoot `
        -WindowStyle Hidden -RedirectStandardOutput $log -RedirectStandardError $errors -PassThru
    $null = $process.Handle
    return [PSCustomObject]@{ Process = $process; Log = $log; Errors = $errors }
}

function Start-ScalingWorker([string]$Name, [int]$Sessions) {
    $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, 0)
    try {
        $listener.Start()
        $port = $listener.LocalEndpoint.Port
    } finally {
        $listener.Stop()
    }
    $process = Start-LoggedJava $Name @("-cp", "`"$ClassDirectory`"", "cybershield.WorkerServer",
        "127.0.0.1", "$port", "10000", [string][Math]::Max(1, $Sessions))
    $process | Add-Member -NotePropertyName Port -NotePropertyValue $port
    $process | Add-Member -NotePropertyName Sessions -NotePropertyValue $Sessions
    return $process
}

function Wait-ScalingWorker($Worker) {
    $timer = [Diagnostics.Stopwatch]::StartNew()
    while ($timer.Elapsed.TotalSeconds -lt 10 -and !$Worker.Process.HasExited) {
        if (Select-String -LiteralPath $Worker.Log -Pattern "Waiting for coordinator" -Quiet) {
            return
        }
        Start-Sleep -Milliseconds 50
    }
    throw "Worker failed to become ready. See $($Worker.Errors)"
}

$ClassDirectory = Resolve-ProjectPath $ClassDirectory
if (!(Test-Path -LiteralPath (Join-Path $ClassDirectory "cybershield\SocketBenchmark.class"))) {
    throw "Build the core Java classes before running the scaling benchmark."
}
if (!$OutputDirectory) {
    $OutputDirectory = "out\benchmarks\socket-scaling-$([Guid]::NewGuid().ToString('N'))"
}
$OutputDirectory = Resolve-ProjectPath $OutputDirectory
if (Test-Path -LiteralPath $OutputDirectory) {
    throw "Choose a new output directory to preserve existing measurements."
}
$workerCounts = @($WorkerCounts | Sort-Object -Unique)
$baseTaskCounts = @($TaskCounts | Sort-Object -Unique)
if ($workerCounts.Count -eq 0 -or $baseTaskCounts.Count -eq 0) {
    throw "Supply at least one worker count and one task count."
}
if ($Scaling -eq "Weak" -and $baseTaskCounts[-1] * $workerCounts[-1] -gt 100) {
    throw "Weak scaling must stay within 100 tasks at the largest worker count."
}
$trialPairs = [long]$Warmups + $Trials
[void](New-Item -ItemType Directory -Path $OutputDirectory)

$summary = foreach ($baseTasks in $baseTaskCounts) {
    $baselineMean = $null
    $baselineWorkers = $workerCounts[0]
    foreach ($count in $workerCounts) {
        $tasks = if ($Scaling -eq "Weak") { $baseTasks * $count } else { $baseTasks }
        if ([Math]::Ceiling($tasks / $count) * $trialPairs -gt [int]::MaxValue) {
            throw "The warmup and trial counts exceed the worker session budget for this case."
        }
        $name = "$($Scaling.ToLowerInvariant())-$tasks-tasks-$count-workers"
        $csv = Join-Path $OutputDirectory "$name.csv"
        $workers = @()
        $benchmark = $null
        try {
            for ($index = 0; $index -lt $count; $index++) {
                $perTrial = [int][Math]::Floor($tasks / $count)
                if ($index -lt ($tasks % $count)) { $perTrial++ }
                $workers += Start-ScalingWorker "$name-worker-$($index + 1)" ($perTrial * $trialPairs)
                Wait-ScalingWorker $workers[-1]
            }
            $endpoints = @($workers | ForEach-Object { "127.0.0.1"; [string]$_.Port })
            $benchmark = Start-LoggedJava $name (
                @("-cp", "`"$ClassDirectory`"", "cybershield.SocketBenchmark", "$Computers", "$Steps",
                    "$tasks", "$Warmups", "$Trials", "contiguous", "`"$csv`"") + $endpoints
            )
            $timer = [Diagnostics.Stopwatch]::StartNew()
            while (!$benchmark.Process.HasExited -and $timer.Elapsed.TotalSeconds -lt $TimeoutSeconds) {
                [void]$benchmark.Process.WaitForExit(500)
            }
            if (!$benchmark.Process.HasExited -or $benchmark.Process.ExitCode -ne 0) {
                throw "Benchmark did not complete successfully. See $($benchmark.Errors)"
            }
            foreach ($worker in $workers | Where-Object Sessions -gt 0) {
                if (!$worker.Process.WaitForExit(5000) -or $worker.Process.ExitCode -ne 0) {
                    throw "Worker did not finish its expected sessions. See $($worker.Log)"
                }
            }
            $rows = @(Import-Csv -LiteralPath $csv)
            if ($rows.Count -ne $Trials) {
                throw "Expected $Trials measured rows for $name. CSV: $csv"
            }
            $timings = foreach ($row in $rows) {
                $duration = 0L
                if (![long]::TryParse($row.distributed_end_to_end_ns, [ref]$duration) -or $duration -lt 0) {
                    throw "Invalid TCP duration for $name. CSV: $csv"
                }
                $duration
            }
            $mean = ($timings | Measure-Object -Average).Average
            if ($null -eq $baselineMean) { $baselineMean = $mean }
            $ratio = if ($mean -gt 0 -and $baselineMean -gt 0) { $baselineMean / $mean }
            $efficiency = if ($null -ne $ratio) {
                if ($Scaling -eq "Strong") { $ratio * $baselineWorkers / $count } else { $ratio }
            }
            [PSCustomObject]@{
                scaling = $Scaling
                base_tasks = $baseTasks
                tasks = $tasks
                workers = $count
                mean_tcp_ns = $mean
                relative_time_speedup = $ratio
                relative_scaling_efficiency = $efficiency
                trials_csv = [IO.Path]::GetFileName($csv)
            }
            Write-Host "Verified $tasks tasks with $count workers. CSV $csv"
        } finally {
            $processes = @($workers | ForEach-Object Process)
            if ($null -ne $benchmark) { $processes += $benchmark.Process }
            foreach ($process in $processes) {
                if (!$process.HasExited) {
                    try {
                        $process.Kill()
                    } catch [InvalidOperationException] {
                        if (!$process.HasExited) { throw }
                    }
                }
            }
            $cleanup = [Diagnostics.Stopwatch]::StartNew()
            foreach ($process in $processes) {
                try {
                    $remaining = [Math]::Max(0, 5000 - $cleanup.ElapsedMilliseconds)
                    if (!$process.WaitForExit([int]$remaining)) {
                        Write-Warning "Benchmark process $($process.Id) did not exit after termination."
                    }
                } finally {
                    $process.Dispose()
                }
            }
        }
    }
}
$summary | Export-Csv -LiteralPath (Join-Path $OutputDirectory "scaling-summary.csv") -NoTypeInformation
