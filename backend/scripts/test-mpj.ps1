param(
    [ValidateRange(5, 300)]
    [int]$TimeoutSeconds = 30
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot

function Assert-MpjRun {
    param(
        [string]$Name,
        [string]$LauncherArguments,
        [bool]$ShouldSucceed,
        [string[]]$ExpectedOutput
    )

    $command = "& .\scripts\run-mpj.ps1 $LauncherArguments"
    $encoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($command))
    $process = [Diagnostics.Process]::new()
    $process.StartInfo.FileName = Join-Path $PSHOME "powershell.exe"
    $process.StartInfo.Arguments = "-NoProfile -NonInteractive -ExecutionPolicy Bypass -EncodedCommand $encoded"
    $process.StartInfo.WorkingDirectory = $projectRoot
    $process.StartInfo.UseShellExecute = $false
    $process.StartInfo.CreateNoWindow = $true
    $process.StartInfo.RedirectStandardOutput = $true
    $process.StartInfo.RedirectStandardError = $true

    try {
        [void]$process.Start()
        $stdout = $process.StandardOutput.ReadToEndAsync()
        $stderr = $process.StandardError.ReadToEndAsync()
        if (!$process.WaitForExit($TimeoutSeconds * 1000)) {
            & taskkill.exe /PID $process.Id /T /F | Out-Null
            throw "$Name exceeded the ${TimeoutSeconds}s deadline."
        }

        $output = $stdout.GetAwaiter().GetResult() + "`n" + $stderr.GetAwaiter().GetResult()
        if (($process.ExitCode -eq 0) -ne $ShouldSucceed) {
            throw "$Name returned exit code $($process.ExitCode).`n$output"
        }
        foreach ($marker in $ExpectedOutput) {
            if (!$output.Contains($marker)) {
                throw "$Name did not report '$marker'.`n$output"
            }
        }
        Write-Host "PASS: $Name"
    } finally {
        $process.Dispose()
    }
}

Assert-MpjRun -Name "Valid communicator size" -LauncherArguments "-Program RankDemo -Ranks 2" `
    -ShouldSucceed $true -ExpectedOutput @("Hello from rank 0 of 2", "Hello from rank 1 of 2")
Assert-MpjRun -Name "Unsupported launcher program" -LauncherArguments "-Program UnknownSimulation -Ranks 2" `
    -ShouldSucceed $false -ExpectedOutput @("UnknownSimulation", "Program")
Assert-MpjRun -Name "Invalid rank range" -LauncherArguments "-Program RankDemo -Ranks 0" `
    -ShouldSucceed $false -ExpectedOutput @("Ranks")
Assert-MpjRun -Name "Invalid rank count for point-to-point" -LauncherArguments "-Program PointToPointDemo -Ranks 3" `
    -ShouldSucceed $false -ExpectedOutput @("PointToPointDemo requires exactly 2 ranks.")

$pointToPointResult = @("Returned task ID: 1", "Local total: 50", "Worker total: 50")
Assert-MpjRun -Name "Blocking point-to-point" -LauncherArguments "-Program PointToPointDemo -Ranks 2" `
    -ShouldSucceed $true -ExpectedOutput $pointToPointResult
Assert-MpjRun -Name "Non-blocking point-to-point" `
    -LauncherArguments "-Program PointToPointDemo -Ranks 2 -ProgramArguments '--non-blocking'" `
    -ShouldSucceed $true -ExpectedOutput ($pointToPointResult + "Communication mode: non-blocking")

Assert-MpjRun -Name "Fixed collective with zero steps" `
    -LauncherArguments "-Program CollectiveSimulation -Ranks 3 -ProgramArguments @(8,0)" `
    -ShouldSucceed $true -ExpectedOutput @("Steps per task: 0", "All 3 gathered results match local and expected totals.")
Assert-MpjRun -Name "Balanced contiguous batch" -LauncherArguments "-Program BatchSimulation -Ranks 3" `
    -ShouldSucceed $true -ExpectedOutput @("Task allocation policy: contiguous", "Rank 0: 4 tasks",
        "Rank 1: 4 tasks", "Rank 2: 4 tasks", "Compromised total across all tasks: 604")
Assert-MpjRun -Name "Uneven batch and reduced total" -LauncherArguments "-Program BatchSimulation -Ranks 5" `
    -ShouldSucceed $true -ExpectedOutput @("Rank 0: 3 tasks", "Rank 4: 2 tasks", "Compromised total across all tasks: 604")
Assert-MpjRun -Name "Round-robin batch matches contiguous batch totals" `
    -LauncherArguments "-Program BatchSimulation -Ranks 5 -ProgramArguments @(100,99,12,'--round-robin')" `
    -ShouldSucceed $true -ExpectedOutput @("Task allocation policy: round-robin",
        "Compromised total across all tasks: 604", ("{0,5} {1,5} {2,-12}" -f 6, 0, "Protection"))
Assert-MpjRun -Name "Batch with idle ranks" `
    -LauncherArguments "-Program BatchSimulation -Ranks 5 -ProgramArguments @(8,7,2)" `
    -ShouldSucceed $true -ExpectedOutput @("Rank 4: 0 tasks", "Compromised total across all tasks: 9")
Assert-MpjRun -Name "Invalid collective workload" `
    -LauncherArguments "-Program BatchSimulation -Ranks 3 -ProgramArguments @(8,7,0)" `
    -ShouldSucceed $false -ExpectedOutput @("Task count must be a whole number between 1 and 100.")

Assert-MpjRun -Name "Single-rank graph execution" -LauncherArguments "-Program GraphSimulation -Ranks 1" `
    -ShouldSucceed $true -ExpectedOutput @("Partition sizes: [100]", "Compromised computers: 100")
Assert-MpjRun -Name "Uneven graph propagates across a boundary" `
    -LauncherArguments "-Program GraphSimulation -Ranks 3 -ProgramArguments @(11,5,0)" `
    -ShouldSucceed $true -ExpectedOutput @("Partition sizes: [4, 4, 3]", "Compromised computers: 6")
Assert-MpjRun -Name "Graph execution with idle ranks" `
    -LauncherArguments "-Program GraphSimulation -Ranks 5 -ProgramArguments @(3,2,0)" `
    -ShouldSucceed $true -ExpectedOutput @("Partition sizes: [1, 1, 1, 0, 0]", "Compromised computers: 3")
Assert-MpjRun -Name "Graph without simulation steps" `
    -LauncherArguments "-Program GraphSimulation -Ranks 3 -ProgramArguments @(11,0,0)" `
    -ShouldSucceed $true -ExpectedOutput @("steps: 0", "Compromised computers: 1")
Assert-MpjRun -Name "Isolated graph source" `
    -LauncherArguments "-Program GraphSimulation -Ranks 3 -ProgramArguments @(11,10,1)" `
    -ShouldSucceed $true -ExpectedOutput @("scenario: 1", "Compromised computers: 1")
Assert-MpjRun -Name "Protection blocks graph propagation" `
    -LauncherArguments "-Program GraphSimulation -Ranks 3 -ProgramArguments @(11,10,2)" `
    -ShouldSucceed $true -ExpectedOutput @("scenario: 2", "Compromised computers: 5")

foreach ($mode in @("collective", "blocking", "nonblocking")) {
    Assert-MpjRun -Name "Graph convergence with $mode exchange" `
        -LauncherArguments "-Program GraphSimulation -Ranks 5 -ProgramArguments @(11,30,0,'$mode','--converge')" `
        -ShouldSucceed $true -ExpectedOutput @("Boundary exchange: $mode", "Simulated steps: 11",
            "Compromised computers: 11", "GRAPH PASS")
}
foreach ($mode in @("blocking", "nonblocking")) {
    Assert-MpjRun -Name "Idle graph ranks with $mode exchange" `
        -LauncherArguments "-Program GraphSimulation -Ranks 5 -ProgramArguments @(3,2,0,'$mode')" `
        -ShouldSucceed $true -ExpectedOutput @("Boundary exchange: $mode", "Partition sizes: [1, 1, 1, 0, 0]",
            "Compromised computers: 3", "GRAPH PASS")
}

foreach ($mode in @("collective", "blocking", "nonblocking")) {
    Assert-MpjRun -Name "Verify each step across an uneven partition with $mode" `
        -LauncherArguments "-Program GraphSimulation -Ranks 3 -ProgramArguments @(11,4,0,'$mode','--verify-steps')" `
        -ShouldSucceed $true -ExpectedOutput @("Verified graph snapshots: 5", "Partition sizes: [4, 4, 3]",
            "Compromised computers: 5", "GRAPH PASS")
    Assert-MpjRun -Name "Verify each step with idle ranks using $mode" `
        -LauncherArguments "-Program GraphSimulation -Ranks 5 -ProgramArguments @(3,2,0,'$mode','--verify-steps')" `
        -ShouldSucceed $true -ExpectedOutput @("Verified graph snapshots: 3", "Partition sizes: [1, 1, 1, 0, 0]",
            "Compromised computers: 3", "GRAPH PASS")
    Assert-MpjRun -Name "Verify protection at a partition boundary with $mode" `
        -LauncherArguments "-Program GraphSimulation -Ranks 2 -ProgramArguments @(8,7,2,'$mode','--verify-steps')" `
        -ShouldSucceed $true -ExpectedOutput @("Verified graph snapshots: 8", "Partition sizes: [4, 4]",
            "Compromised computers: 4", "GRAPH PASS")
    Assert-MpjRun -Name "Verify zero-step initial state with $mode" `
        -LauncherArguments "-Program GraphSimulation -Ranks 3 -ProgramArguments @(11,0,0,'$mode','--verify-steps')" `
        -ShouldSucceed $true -ExpectedOutput @("Simulated steps: 0", "Verified graph snapshots: 1",
            "Compromised computers: 1", "GRAPH PASS")
    Assert-MpjRun -Name "Verify immediate convergence after isolation with $mode" `
        -LauncherArguments "-Program GraphSimulation -Ranks 3 -ProgramArguments @(11,20,1,'$mode','--verify-steps','--converge')" `
        -ShouldSucceed $true -ExpectedOutput @("Simulated steps: 1", "Verified graph snapshots: 2",
            "Compromised computers: 1", "GRAPH PASS")
    Assert-MpjRun -Name "Verify propagation through all twelve ranks with $mode" `
        -LauncherArguments "-Program GraphSimulation -Ranks 12 -ProgramArguments @(19,18,0,'$mode','--verify-steps')" `
        -ShouldSucceed $true -ExpectedOutput @("Simulated steps: 18", "Verified graph snapshots: 19",
            "Compromised computers: 19", "GRAPH PASS")
}

Assert-MpjRun -Name "Verify convergence at the protected rank boundary" `
    -LauncherArguments "-Program GraphSimulation -Ranks 2 -ProgramArguments @(8,20,2,'blocking','--converge','--verify-steps')" `
    -ShouldSucceed $true -ExpectedOutput @("Simulated steps: 4", "Verified graph snapshots: 5",
        "Compromised computers: 4", "GRAPH PASS")
Assert-MpjRun -Name "Verify graph at the maximum step limit" `
    -LauncherArguments "-Program GraphSimulation -Ranks 1 -ProgramArguments @(3,1000,0,'nonblocking','--verify-steps')" `
    -ShouldSucceed $true -ExpectedOutput @("Simulated steps: 1000", "Verified graph snapshots: 1001",
        "Compromised computers: 3", "GRAPH PASS")

foreach ($mode in @("COLLECTIVE", "BLOCKING", "NONBLOCKING", "COMPACT", "DELTA")) {
    Assert-MpjRun -Name "Arbitrary graph equivalence with $mode" `
        -LauncherArguments "-Program GraphMpiSimulation -Ranks 5 -ProgramArguments @('grid','6x7','4','$mode','--verify-steps')" `
        -ShouldSucceed $true -ExpectedOutput @("ARBITRARY GRAPH PASS: vertices=42 steps=4 exchange=$mode compromised=15 ranks=5")
}
Assert-MpjRun -Name "Delta graph with idle ranks" `
    -LauncherArguments "-Program GraphMpiSimulation -Ranks 5 -ProgramArguments @('ring','3','2','DELTA','--verify-steps')" `
    -ShouldSucceed $true -ExpectedOutput @("ARBITRARY GRAPH PASS: vertices=3 steps=2 exchange=DELTA compromised=3 ranks=5")
Assert-MpjRun -Name "Reject unknown arbitrary graph exchange" `
    -LauncherArguments "-Program GraphMpiSimulation -Ranks 3 -ProgramArguments @('ring','7','2','UNKNOWN')" `
    -ShouldSucceed $false -ExpectedOutput @("GraphMpiSimulation did not report verified completion")
Assert-MpjRun -Name "Report local MPI measurement capabilities" `
    -LauncherArguments "-Program MpiRuntimeCapabilities -Ranks 2" `
    -ShouldSucceed $true -ExpectedOutput @("MPI CAPABILITIES PASS: ranks=2", "measurement_clock=System.nanoTime",
        "runtime_collective_messages=unavailable runtime_transport_bytes=unavailable")
Assert-MpjRun -Name "Verify graph delta profiling counts and timing output" `
    -LauncherArguments "-Program GraphMpiSimulation -Ranks 5 -ProgramArguments @('star','171','8','DELTA','--profile')" `
    -ShouldSucceed $true -ExpectedOutput @("ARBITRARY GRAPH PASS: vertices=171 steps=8 exchange=DELTA compromised=171 ranks=5",
        "MPI APPLICATION CALLS: allreduce=0 sendrecv=0 irecv=64 isend=64 waitall=40",
        "MPI APPLICATION SUM_RANK_NS: allreduce=0 sendrecv=0")
Assert-MpjRun -Name "Verify local MPI bandwidth payloads and statistics" `
    -LauncherArguments "-Program MpiMicrobenchmark -Ranks 2 -ProgramArguments @('BANDWIDTH','4096','1','3')" `
    -ShouldSucceed $true -ExpectedOutput @("MPI MICROBENCH PASS: operation=BANDWIDTH ranks=2 words=4096 warmups=1 trials=3",
        "MPI MICROBENCH STATS:")

foreach ($mode in @("COLLECTIVE", "COMPACT", "DELTA")) {
    Assert-MpjRun -Name "Verify scheduled isolation and protection with $mode" `
        -LauncherArguments "-Program GraphMpiSimulation -Ranks 5 -ProgramArguments @('ring','9','4','$mode','--isolate-at=2:1','--protect-at=2:7','--verify-steps','--step-stats','--containment')" `
        -ShouldSucceed $true -ExpectedOutput @("ARBITRARY GRAPH STEP: step=2 compromised=3 isolated=1 protected=1",
            "ARBITRARY GRAPH CONTAINMENT: baseline=9 defended=3 prevented=6 propagation_reduction=0.750000",
            "ARBITRARY GRAPH PASS: vertices=9 steps=4 exchange=$mode compromised=3 ranks=5")
}
foreach ($mode in @("BLOCKING", "NONBLOCKING")) {
    Assert-MpjRun -Name "Verify repeatable seeded containment with $mode" `
        -LauncherArguments "-Program GraphMpiSimulation -Ranks 5 -ProgramArguments @('ring','31','4','$mode','--scenario-seed=435','--verify-steps')" `
        -ShouldSucceed $true -ExpectedOutput @("ARBITRARY GRAPH SCENARIO: seed=435 seeds=[14, 22, 29] isolated=[4, 6, 13, 17, 18] protected=[2, 3, 19, 26, 30]",
            "ARBITRARY GRAPH PASS: vertices=31 steps=4 exchange=$mode compromised=12 ranks=5")
}
Assert-MpjRun -Name "Verify scheduled reference without per-step collection" `
    -LauncherArguments "-Program GraphMpiSimulation -Ranks 5 -ProgramArguments @('ring','9','4','DELTA','--protect-at=2:2,2:7')" `
    -ShouldSucceed $true -ExpectedOutput @("ARBITRARY GRAPH PASS: vertices=9 steps=4 exchange=DELTA compromised=3 ranks=5")
