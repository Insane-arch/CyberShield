$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$java = (Get-Command java.exe -ErrorAction Stop).Source

$tempDir = Join-Path ([System.IO.Path]::GetTempPath()) (
    "CyberShield-Timeout-" + [guid]::NewGuid().ToString()
)

New-Item -ItemType Directory -Path $tempDir | Out-Null

$script:processes = @()
$script:passed = 0
$script:failed = 0

function Assert-Test {
    param(
        [string]$Name,
        [bool]$Condition
    )

    if ($Condition) {
        Write-Host "[PASS] $Name" -ForegroundColor Green
        $script:passed++
    }
    else {
        Write-Host "[FAIL] $Name" -ForegroundColor Red
        $script:failed++
    }
}

function Get-FreePorts {
    param([int]$Count)

    $listeners = @()

    try {
        for ($i = 0; $i -lt $Count; $i++) {
            $listener = [System.Net.Sockets.TcpListener]::new(
                [System.Net.IPAddress]::Loopback, 0
            )

            $listener.Start()
            $listeners += $listener
        }

        foreach ($listener in $listeners) {
            $listener.LocalEndpoint.Port
        }
    }
    finally {
        foreach ($listener in $listeners) {
            $listener.Stop()
        }
    }
}

function Start-JavaTest {
    param(
        [string]$Name,
        [string[]]$JavaArguments
    )

    $stdout = Join-Path $tempDir "$Name.stdout.txt"
    $stderr = Join-Path $tempDir "$Name.stderr.txt"

    $process = Start-Process `
        -FilePath $java `
        -ArgumentList $JavaArguments `
        -WorkingDirectory $root `
        -RedirectStandardOutput $stdout `
        -RedirectStandardError $stderr `
        -NoNewWindow `
        -PassThru

    $null = $process.Handle
    $script:processes += $process

    return [PSCustomObject]@{
        Process = $process
        Stdout = $stdout
        Stderr = $stderr
    }
}

function Get-TestOutput {
    param($Test)

    $stdout = Get-Content $Test.Stdout -Raw
    $stderr = Get-Content $Test.Stderr -Raw

    return "$stdout`n$stderr"
}

function Wait-TestProcess {
    param(
        $Test,
        [int]$TimeoutMs = 15000
    )

    if (-not $Test.Process.WaitForExit($TimeoutMs)) {
        $Test.Process.Kill()
        $Test.Process.WaitForExit()

        throw "Test process exceeded its execution deadline."
    }

    $Test.Process.WaitForExit()
}

function Wait-WorkerReady {
    param($Test)

    $timer = [System.Diagnostics.Stopwatch]::StartNew()

    while ($timer.ElapsedMilliseconds -lt 10000) {

        if ($Test.Process.HasExited) {
            throw "Worker exited before becoming ready."
        }

        $output = Get-Content $Test.Stdout -Raw

        if ($output -match "Waiting for coordinator on") {
            return
        }

        Start-Sleep -Milliseconds 100
    }

    throw "Worker startup timed out."
}

Write-Host ""
Write-Host "============================================" -ForegroundColor Cyan
Write-Host " CyberShield - Automated Worker Timeout Tests" -ForegroundColor Cyan
Write-Host "============================================" -ForegroundColor Cyan
Write-Host "Muhammad Hamza Naseer - 247121"
Write-Host "Sultan Majeed - 247187"
Write-Host ""

try {
    $classFile = Join-Path $root "out/cybershield/WorkerServer.class"

    if (-not (Test-Path $classFile)) {
        throw "Compiled WorkerServer.class not found. Compile the Java source first."
    }

    $ports = @(Get-FreePorts -Count 4)

    # Test 1: Reject invalid timeout values.

    Write-Host "TEST GROUP 1: Configuration validation" -ForegroundColor Cyan

    $invalidValues = @("0", "-100", "abc")

    foreach ($value in $invalidValues) {

        $test = Start-JavaTest `
            -Name "invalid-$value" `
            -JavaArguments @(
                "-cp", "out",
                "cybershield.WorkerServer",
                "127.0.0.1",
                "$($ports[0])",
                $value
            )

        Wait-TestProcess $test

        $output = Get-TestOutput $test

        Assert-Test `
            "Reject timeout value: $value" `
            ($test.Process.ExitCode -eq 2)

        Assert-Test `
            "Report configuration error for: $value" `
            ($output -match "Configuration error:")
    }

    # Test 2: Custom timeout and unresponsive coordinator.

    Write-Host ""
    Write-Host "TEST GROUP 2: Custom socket read timeout" -ForegroundColor Cyan

    $worker = Start-JavaTest `
        -Name "custom-timeout" `
        -JavaArguments @(
            "-cp", "out",
            "cybershield.WorkerServer",
            "127.0.0.1",
            "$($ports[0])",
            "1500"
        )

    Wait-WorkerReady $worker

    $client = [System.Net.Sockets.TcpClient]::new()

    try {
        $client.Connect("127.0.0.1", $ports[0])

        $timer = [System.Diagnostics.Stopwatch]::StartNew()

        Wait-TestProcess $worker -TimeoutMs 10000

        $timer.Stop()

        Write-Host "Observed timeout duration: $($timer.ElapsedMilliseconds) ms"
    }
    finally {
        $client.Dispose()
    }

    $output = Get-TestOutput $worker

    Assert-Test `
        "Custom timeout configuration displayed" `
        ($output -match "Read timeout: 1500 ms")

    Assert-Test `
        "Unresponsive coordinator detected" `
        ($output -match "Worker read timeout exceeded")

    Assert-Test `
        "Configured timeout reported" `
        ($output -match "Configured timeout: 1500 ms")

    Assert-Test `
        "Timeout returns exit code 1" `
        ($worker.Process.ExitCode -eq 1)

    # Test 3: Existing worker commands remain compatible.

    Write-Host ""
    Write-Host "TEST GROUP 3: Backward compatibility" -ForegroundColor Cyan

    $workers = @()

    for ($i = 1; $i -le 3; $i++) {

        $test = Start-JavaTest `
            -Name "default-worker-$i" `
            -JavaArguments @(
                "-cp", "out",
                "cybershield.WorkerServer",
                "127.0.0.1",
                "$($ports[$i])"
            )

        Wait-WorkerReady $test

        $workers += $test

        $output = Get-TestOutput $test

        Assert-Test `
            "Worker $i uses default timeout of 10000 ms" `
            ($output -match "Read timeout: 10000 ms")
    }

    $coordinator = Start-JavaTest `
        -Name "compatibility-coordinator" `
        -JavaArguments @(
            "-cp", "out",
            "cybershield.MultiWorkerCoordinator",
            "127.0.0.1", "$($ports[1])",
            "127.0.0.1", "$($ports[2])",
            "127.0.0.1", "$($ports[3])"
        )

    Wait-TestProcess $coordinator

    $output = Get-TestOutput $coordinator

    Assert-Test `
        "Coordinator execution successful" `
        ($coordinator.Process.ExitCode -eq 0)

    Assert-Test `
        "All three worker results match local execution" `
        ($output -match "All 3 worker totals match local execution")

    for ($i = 0; $i -lt $workers.Count; $i++) {

        Wait-TestProcess $workers[$i]

        Assert-Test `
            "Worker $($i + 1) completed successfully" `
            ($workers[$i].Process.ExitCode -eq 0)
    }
}
catch {
    Write-Host "[ERROR] $($_.Exception.Message)" -ForegroundColor Red
    $script:failed++
}
finally {
    foreach ($process in $script:processes) {

        if (-not $process.HasExited) {
            $process.Kill()
            $process.WaitForExit()
        }

        $process.Dispose()
    }

    if ($script:failed -gt 0) {
        Write-Host "Failure logs: $tempDir"
    } else {
        $resolvedTempDir = (Resolve-Path -LiteralPath $tempDir).ProviderPath
        if ($resolvedTempDir -ne $tempDir) {
            throw "Unexpected test directory. Preserved files at $resolvedTempDir."
        }
        Remove-Item -LiteralPath $resolvedTempDir -Recurse -Force
    }
}

$total = $script:passed + $script:failed

Write-Host ""
Write-Host "============================================" -ForegroundColor Cyan
Write-Host " AUTOMATED TEST SUMMARY" -ForegroundColor Cyan
Write-Host "============================================" -ForegroundColor Cyan

Write-Host "Total checks : $total"
Write-Host "Passed       : $script:passed" -ForegroundColor Green
Write-Host "Failed       : $script:failed"

if ($script:failed -eq 0) {
    Write-Host "Overall result: ALL TESTS PASSED" -ForegroundColor Green
    exit 0
}
else {
    Write-Host "Overall result: TEST FAILURE" -ForegroundColor Red
    exit 1
}