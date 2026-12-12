$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$java = (Get-Command java.exe).Source

$tempDir = Join-Path ([System.IO.Path]::GetTempPath()) (
    "CyberShield-Persistent-" + [guid]::NewGuid().ToString()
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

function Wait-WorkerOutput {
    param(
        $Test,
        [string]$Pattern
    )

    $timer = [System.Diagnostics.Stopwatch]::StartNew()

    while ($timer.ElapsedMilliseconds -lt 10000) {

        $output = Get-Content $Test.Stdout -Raw

        if ($output -match $Pattern) {
            return
        }

        if ($Test.Process.HasExited) {
            throw "Worker exited before expected output: $Pattern"
        }

        Start-Sleep -Milliseconds 100
    }

    throw "Worker output timed out: $Pattern"
}

function Start-Worker {
    param(
        [string]$Name,
        [string[]]$Options = @()
    )

    $port = Get-FreePort

    $arguments = @(
        "-cp", "out",
        "cybershield.WorkerServer",
        "127.0.0.1", "$port"
    ) + $Options

    $test = Start-JavaTest `
        -Name $Name `
        -JavaArguments $arguments

    Wait-WorkerOutput `
        -Test $test `
        -Pattern "Waiting for coordinator on"

    return [PSCustomObject]@{
        Port = $port
        Test = $test
    }
}

function Send-SimulationTask {
    param(
        [int]$Port,
        [int]$Scenario
    )

    $client = [System.Net.Sockets.TcpClient]::new()

    try {
        $client.Connect("127.0.0.1", $Port)

        $stream = $client.GetStream()
        $stream.ReadTimeout = 5000
        $stream.WriteTimeout = 5000

        # Protocol:
        # Task count, task ID, network size, steps, scenario.

        foreach ($value in @(1, 1, 100, 99, $Scenario)) {

            $networkValue = [System.Net.IPAddress]::HostToNetworkOrder(
                [int]$value
            )

            $bytes = [System.BitConverter]::GetBytes(
                $networkValue
            )

            $stream.Write($bytes, 0, $bytes.Length)
        }

        $stream.Flush()

        # Read task ID and compromised computer count.

        $response = New-Object byte[] 8
        $offset = 0

        while ($offset -lt 8) {

            $received = $stream.Read(
                $response,
                $offset,
                8 - $offset
            )

            if ($received -eq 0) {
                throw "Worker closed connection before returning a result."
            }

            $offset += $received
        }

        $taskId = [System.Net.IPAddress]::NetworkToHostOrder(
            [System.BitConverter]::ToInt32($response, 0)
        )

        $result = [System.Net.IPAddress]::NetworkToHostOrder(
            [System.BitConverter]::ToInt32($response, 4)
        )

        if ($taskId -ne 1) {
            throw "Unexpected returned task ID: $taskId"
        }

        return $result
    }
    finally {
        $client.Dispose()
    }
}

Write-Host ""
Write-Host "============================================" -ForegroundColor Cyan
Write-Host " CyberShield - Persistent Worker Tests" -ForegroundColor Cyan
Write-Host "============================================" -ForegroundColor Cyan
Write-Host "Muhammad Hamza Naseer - 247121"
Write-Host "Sultan Majeed - 247187"
Write-Host ""

try {
    $classFile = Join-Path $root `
        "out/cybershield/WorkerServer.class"

    if (-not (Test-Path $classFile)) {
        throw "Compile WorkerServer before executing tests."
    }

    # GROUP 1: Invalid session configuration.

    Write-Host "TEST GROUP 1: Session configuration" `
        -ForegroundColor Cyan

    foreach ($value in @("0", "-1", "abc")) {

        $port = Get-FreePort

        $test = Start-JavaTest `
            -Name "invalid-session-$value" `
            -JavaArguments @(
                "-cp", "out",
                "cybershield.WorkerServer",
                "127.0.0.1", "$port",
                "10000", $value
            )

        Wait-TestProcess $test

        $output = Get-TestOutput $test

        Assert-Test `
            "Reject maximum sessions: $value" `
            ($test.Process.ExitCode -eq 2)

        Assert-Test `
            "Report configuration error for: $value" `
            ($output -match "Configuration error:")
    }

    # GROUP 2: Three consecutive successful sessions.

    Write-Host ""
    Write-Host "TEST GROUP 2: Persistent execution" `
        -ForegroundColor Cyan

    $worker = Start-Worker `
        -Name "persistent-success" `
        -Options @("10000", "3")

    $originalPid = $worker.Test.Process.Id

    $output = Get-TestOutput $worker.Test

    Assert-Test `
        "Persistent mode enabled" `
        ($output -match "Worker mode: Persistent")

    Assert-Test `
        "Maximum sessions configured as 3" `
        ($output -match "Maximum sessions: 3")

    $expected = @(100, 1, 50)

    for ($scenario = 0; $scenario -lt 3; $scenario++) {

        $result = Send-SimulationTask `
            -Port $worker.Port `
            -Scenario $scenario

        Assert-Test `
            "Session $($scenario + 1) returns expected total $($expected[$scenario])" `
            ($result -eq $expected[$scenario])

        if ($scenario -lt 2) {

            Assert-Test `
                "Worker remains available after session $($scenario + 1)" `
                (-not $worker.Test.Process.HasExited)
        }
    }

    Wait-TestProcess $worker.Test

    $output = Get-TestOutput $worker.Test

    Assert-Test `
        "Same worker process handled all sessions" `
        ($worker.Test.Process.Id -eq $originalPid)

    Assert-Test `
        "Exactly three sessions accepted" `
        ($output -match "Accepted sessions\s*:\s*3")

    Assert-Test `
        "Three successful sessions recorded" `
        ($output -match "Successful sessions\s*:\s*3")

    Assert-Test `
        "Zero failed sessions recorded" `
        ($output -match "Failed sessions\s*:\s*0")

    Assert-Test `
        "Three completed tasks recorded" `
        ($output -match "Tasks in successful sessions:\s*3")

    Assert-Test `
        "Worker exits successfully after session limit" `
        ($worker.Test.Process.ExitCode -eq 0)

    # GROUP 3: Failed session recovery.

    Write-Host ""
    Write-Host "TEST GROUP 3: Failed session recovery" `
        -ForegroundColor Cyan

    $worker = Start-Worker `
        -Name "persistent-recovery" `
        -Options @("1500", "2")

    $client = [System.Net.Sockets.TcpClient]::new()

    try {
        $client.Connect("127.0.0.1", $worker.Port)

        # Deliberately transmit no task data.

        Wait-WorkerOutput `
            -Test $worker.Test `
            -Pattern "Next session: 2/2"
    }
    finally {
        $client.Dispose()
    }

    $output = Get-TestOutput $worker.Test

    Assert-Test `
        "Failed session timeout detected" `
        ($output -match "Worker read timeout exceeded")

    Assert-Test `
        "Worker remains available after failure" `
        (-not $worker.Test.Process.HasExited)

    Assert-Test `
        "Recovery availability reported" `
        ($output -match "Worker remains available")

    $result = Send-SimulationTask `
        -Port $worker.Port `
        -Scenario 0

    Assert-Test `
        "Recovery session returns expected result" `
        ($result -eq 100)

    Wait-TestProcess $worker.Test

    $output = Get-TestOutput $worker.Test

    Assert-Test `
        "Two accepted sessions recorded" `
        ($output -match "Accepted sessions\s*:\s*2")

    Assert-Test `
        "One successful session recorded" `
        ($output -match "Successful sessions\s*:\s*1")

    Assert-Test `
        "One failed session recorded" `
        ($output -match "Failed sessions\s*:\s*1")

    Assert-Test `
        "One completed task recorded" `
        ($output -match "Tasks in successful sessions:\s*1")

    Assert-Test `
        "Mixed session result reported" `
        ($output -match "COMPLETED WITH FAILURES")

    Assert-Test `
        "Worker reports exit code 1 after mixed results" `
        ($worker.Test.Process.ExitCode -eq 1)

    # GROUP 4: Backward compatibility.

    Write-Host ""
    Write-Host "TEST GROUP 4: Single-session compatibility" `
        -ForegroundColor Cyan

    $worker = Start-Worker -Name "default-worker"

    $output = Get-TestOutput $worker.Test

    Assert-Test `
        "Default mode remains single session" `
        ($output -match "Worker mode: Single session")

    Assert-Test `
        "Default session limit remains one" `
        ($output -match "Maximum sessions: 1")

    Assert-Test `
        "Default read timeout remains 10000 ms" `
        ($output -match "Read timeout: 10000 ms")

    $result = Send-SimulationTask `
        -Port $worker.Port `
        -Scenario 1

    Assert-Test `
        "Default worker returns expected result" `
        ($result -eq 1)

    Wait-TestProcess $worker.Test

    $output = Get-TestOutput $worker.Test

    Assert-Test `
        "Single accepted session recorded" `
        ($output -match "Accepted sessions\s*:\s*1")

    Assert-Test `
        "Default worker exits successfully" `
        ($worker.Test.Process.ExitCode -eq 0)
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