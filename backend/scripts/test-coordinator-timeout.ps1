$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$java = (Get-Command java.exe).Source

$tempDir = Join-Path ([System.IO.Path]::GetTempPath()) (
    "CyberShield-Coordinator-" + [guid]::NewGuid().ToString()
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

function Get-FreePort {
    $listener = [System.Net.Sockets.TcpListener]::new(
        [System.Net.IPAddress]::Loopback, 0
    )

    try {
        $listener.Start()
        return $listener.LocalEndpoint.Port
    }
    finally {
        $listener.Stop()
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

function Get-TestOutput {
    param($Test)

    $stdout = Get-Content $Test.Stdout -Raw
    $stderr = Get-Content $Test.Stderr -Raw

    return "$stdout`n$stderr"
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

function Start-Worker {
    param([string]$Name)

    $port = Get-FreePort

    $worker = Start-JavaTest `
        -Name $Name `
        -JavaArguments @(
            "-cp", "out",
            "cybershield.WorkerServer",
            "127.0.0.1", "$port"
        )

    Wait-WorkerReady $worker

    return [PSCustomObject]@{
        Port = $port
        Test = $worker
    }
}

function Test-SuccessfulExecution {
    param(
        [string]$Name,
        [string[]]$Properties,
        [int]$ConnectTimeout,
        [int]$ReadTimeout
    )

    $workers = @()

    for ($i = 1; $i -le 3; $i++) {
        $workers += Start-Worker "$Name-worker-$i"
    }

    $arguments = @($Properties) + @(
        "-cp", "out",
        "cybershield.MultiWorkerCoordinator",
        "127.0.0.1", "$($workers[0].Port)",
        "127.0.0.1", "$($workers[1].Port)",
        "127.0.0.1", "$($workers[2].Port)"
    )

    $coordinator = Start-JavaTest `
        -Name "$Name-coordinator" `
        -JavaArguments $arguments

    Wait-TestProcess $coordinator

    $output = Get-TestOutput $coordinator

    Assert-Test `
        "$Name - connection timeout configuration" `
        ($output -match "Connection timeout: $ConnectTimeout ms")

    Assert-Test `
        "$Name - read timeout configuration" `
        ($output -match "Read timeout: $ReadTimeout ms")

    Assert-Test `
        "$Name - coordinator exit code 0" `
        ($coordinator.Process.ExitCode -eq 0)

    Assert-Test `
        "$Name - all simulation results match" `
        ($output -match "All 3 worker totals match local execution")

    $allWorkersSuccessful = $true

    foreach ($worker in $workers) {
        Wait-TestProcess $worker.Test

        if ($worker.Test.Process.ExitCode -ne 0) {
            $allWorkersSuccessful = $false
        }
    }

    Assert-Test `
        "$Name - all workers completed successfully" `
        $allWorkersSuccessful
}

Write-Host ""
Write-Host "============================================" -ForegroundColor Cyan
Write-Host " CyberShield - Coordinator Timeout Tests" -ForegroundColor Cyan
Write-Host "============================================" -ForegroundColor Cyan

Write-Host "Muhammad Hamza Naseer - 247121"
Write-Host "Sultan Majeed - 247187"
Write-Host ""

try {
    $classFile = Join-Path $root `
        "out/cybershield/MultiWorkerCoordinator.class"

    if (-not (Test-Path $classFile)) {
        throw "Compiled coordinator not found. Compile Java source first."
    }

    # GROUP 1: Invalid timeout configurations.

    Write-Host "TEST GROUP 1: Configuration validation" `
        -ForegroundColor Cyan

    $properties = @(
        "cybershield.connectTimeoutMs",
        "cybershield.readTimeoutMs"
    )

    $invalidValues = @("0", "-100", "abc")

    foreach ($property in $properties) {

        foreach ($value in $invalidValues) {

            $test = Start-JavaTest `
                -Name "$property-$value" `
                -JavaArguments @(
                    "-D$property=$value",
                    "-cp", "out",
                    "cybershield.MultiWorkerCoordinator"
                )

            Wait-TestProcess $test

            $output = Get-TestOutput $test

            Assert-Test `
                "Reject $property=$value" `
                ($test.Process.ExitCode -eq 2)

            Assert-Test `
                "Report error for $property=$value" `
                ($output -match "Configuration error:")
        }
    }

    $invalidArguments = @(
        @{ Name = "wrong-pair-count"; Endpoints = @("127.0.0.1", "5001"); Error = "three host-port pairs" },
        @{ Name = "out-of-range-port"; Endpoints = @("127.0.0.1", "65536", "127.0.0.1", "5002", "127.0.0.1", "5003"); Error = "between 1 and 65535" },
        @{ Name = "duplicate-endpoint"; Endpoints = @("127.0.0.1", "5001", "127.0.0.1", "5001", "127.0.0.1", "5003"); Error = "distinct endpoint" }
    )
    foreach ($case in $invalidArguments) {
        $test = Start-JavaTest -Name $case.Name -JavaArguments (
            @("-cp", "out", "cybershield.MultiWorkerCoordinator") + $case.Endpoints
        )
        Wait-TestProcess $test
        $output = Get-TestOutput $test
        Assert-Test "Reject $($case.Name)" ($test.Process.ExitCode -eq 2)
        Assert-Test "Describe $($case.Name)" ($output -match $case.Error)
    }

    # GROUP 2: Successful custom timeout execution.

    Write-Host ""
    Write-Host "TEST GROUP 2: Custom timeout execution" `
        -ForegroundColor Cyan

    Test-SuccessfulExecution `
        -Name "Custom" `
        -Properties @(
            "-Dcybershield.connectTimeoutMs=2000",
            "-Dcybershield.readTimeoutMs=3000"
        ) `
        -ConnectTimeout 2000 `
        -ReadTimeout 3000

    # GROUP 3: Default timeout compatibility.

    Write-Host ""
    Write-Host "TEST GROUP 3: Default timeout compatibility" `
        -ForegroundColor Cyan

    Test-SuccessfulExecution `
        -Name "Default" `
        -Properties @() `
        -ConnectTimeout 5000 `
        -ReadTimeout 10000

    # GROUP 4: Unresponsive worker detection.

    Write-Host ""
    Write-Host "TEST GROUP 4: Unresponsive worker detection" `
        -ForegroundColor Cyan

    $listener = [System.Net.Sockets.TcpListener]::new(
        [System.Net.IPAddress]::Loopback, 0
    )

    $client = $null

    try {
        $listener.Start()

        $silentPort = $listener.LocalEndpoint.Port

        $worker2 = Start-Worker "failure-worker-2"
        $worker3 = Start-Worker "failure-worker-3"

        $coordinator = Start-JavaTest `
            -Name "failure-coordinator" `
            -JavaArguments @(
                "-Dcybershield.connectTimeoutMs=2000",
                "-Dcybershield.readTimeoutMs=1500",
                "-cp", "out",
                "cybershield.MultiWorkerCoordinator",
                "127.0.0.1", "$silentPort",
                "127.0.0.1", "$($worker2.Port)",
                "127.0.0.1", "$($worker3.Port)"
            )

        $timer = [System.Diagnostics.Stopwatch]::StartNew()

        while (-not $listener.Pending()) {

            if ($coordinator.Process.HasExited) {
                throw "Coordinator exited before connecting."
            }

            if ($timer.ElapsedMilliseconds -gt 10000) {
                throw "Coordinator connection was not received."
            }

            Start-Sleep -Milliseconds 50
        }

        $client = $listener.AcceptTcpClient()

        # Accept the connection but deliberately send no response.

        Wait-TestProcess $coordinator

        $timer.Stop()

        $output = Get-TestOutput $coordinator

        Write-Host "Observed failure duration: $($timer.ElapsedMilliseconds) ms"

        Assert-Test `
            "Unresponsive worker read timeout detected" `
            ($output -match "Read timeout after 1500 ms")

        Assert-Test `
            "Coordinator returns failure exit code 1" `
            ($coordinator.Process.ExitCode -eq 1)

        Assert-Test `
            "Successful comparison is not reported" `
            ($output -notmatch "All 3 worker totals match local execution")

        Wait-TestProcess $worker2.Test
        Wait-TestProcess $worker3.Test

        Assert-Test `
            "Remaining healthy workers completed successfully" `
            (
                ($worker2.Test.Process.ExitCode -eq 0) -and
                ($worker3.Test.Process.ExitCode -eq 0)
            )
    }
    finally {
        if ($null -ne $client) {
            $client.Dispose()
        }

        $listener.Stop()
    }
}
catch {
    Write-Host "[ERROR] $($_.Exception.Message)" `
        -ForegroundColor Red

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
    Write-Host "Overall result: ALL TESTS PASSED" `
        -ForegroundColor Green

    exit 0
}
else {
    Write-Host "Overall result: TEST FAILURE" `
        -ForegroundColor Red

    exit 1
}