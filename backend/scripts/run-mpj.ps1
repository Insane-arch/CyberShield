# CyberShield - MPJ Launcher
# Project members:
# Muhammad Hamza Naseer - 247121
# Sultan Majeed - 247187
#
# Implementation: Sultan Majeed

param(
    [ValidateSet(
        "RankDemo",
        "PointToPointDemo",
        "MultiRankSimulation",
        "CollectiveSimulation",
        "BatchSimulation",
        "GraphSimulation",
        "GraphMpiSimulation",
        "MpiRuntimeCapabilities",
        "MpiMicrobenchmark",
        "BatchSpeedupBenchmark"
    )]
    [string]$Program = "RankDemo",

    [ValidateRange(1, 12)]
    [int]$Ranks = 4,

    [string[]]$ProgramArguments = @(),

    [string]$ClassDirectory = "out"
)

$ErrorActionPreference = "Stop"

try {
    $projectRoot = Split-Path -Parent $PSScriptRoot

    Write-Host "CyberShield - MPJ Launcher"
    Write-Host "Muhammad Hamza Naseer - 247121"
    Write-Host "Sultan Majeed - 247187"
    Write-Host ""

    $javaCommand = Get-Command java -CommandType Application `
        -ErrorAction SilentlyContinue |
        Select-Object -First 1

    if ($null -eq $javaCommand) {
        throw "Java was not found. Add your JDK bin folder to PATH."
    }

    if ([string]::IsNullOrWhiteSpace($env:MPJ_HOME)) {
        throw "MPJ_HOME is not set in this terminal."
    }

    $mpjHome = Get-Item -LiteralPath $env:MPJ_HOME -ErrorAction SilentlyContinue
    if (!$mpjHome -or $mpjHome.PSProvider.Name -ne 'FileSystem' -or !$mpjHome.PSIsContainer) {
        throw "MPJ_HOME must point to an existing MPJ Express installation directory. Current value: $env:MPJ_HOME"
    }

    $starterJar = Join-Path $mpjHome.FullName "lib\starter.jar"
    $mpjJar = Join-Path $mpjHome.FullName "lib\mpj.jar"

    if (!(Test-Path -LiteralPath $starterJar -PathType Leaf)) {
        throw "MPJ starter.jar was not found: $starterJar"
    }

    if (!(Test-Path -LiteralPath $mpjJar -PathType Leaf)) {
        throw "MPJ mpj.jar was not found: $mpjJar"
    }

    $requiredRanks = @{
        PointToPointDemo = 2
        MultiRankSimulation = 4
        CollectiveSimulation = 3
    }

    if ($requiredRanks.ContainsKey($Program)) {
        $required = $requiredRanks[$Program]

        if ($Ranks -ne $required) {
            throw "$Program requires exactly $required ranks."
        }
    }

    $batchTaskCount = 12
    if ($Program -in @("CollectiveSimulation", "BatchSimulation")) {
        $argumentCount = if ($Program -eq "BatchSimulation") { 3 } else { 2 }
        $batchOptions = @()
        if ($Program -eq "BatchSimulation" -and $ProgramArguments.Count -gt $argumentCount) {
            $batchOptions = @($ProgramArguments | Select-Object -Skip $argumentCount)
            if ($batchOptions.Count -gt 2 -or
                    ($batchOptions | Where-Object { $_ -cnotin @("--round-robin", "--structured") }) -or
                    ($batchOptions | Sort-Object -Unique).Count -ne $batchOptions.Count) {
                throw "Use --round-robin and --structured at most once each."
            }
        }
        if ($ProgramArguments.Count -notin @(0, ($argumentCount + $batchOptions.Count))) {
            throw "$Program expects no arguments or $argumentCount workload arguments."
        }

        if ($ProgramArguments.Count -ge $argumentCount) {
            $computerCount = 0
            $stepCount = 0

            if (![int]::TryParse(
                    $ProgramArguments[0], [ref]$computerCount)) {
                throw "Computer count must be a whole number."
            }

            if (![int]::TryParse(
                    $ProgramArguments[1], [ref]$stepCount)) {
                throw "Step count must be a whole number."
            }

            if ($computerCount -lt 3 -or $computerCount -gt 1000) {
                throw "Computer count must be between 3 and 1000."
            }

            if ($stepCount -lt 0 -or $stepCount -gt 1000) {
                throw "Step count must be between 0 and 1000."
            }
            if ($Program -eq "BatchSimulation" -and (
                    ![int]::TryParse($ProgramArguments[2], [ref]$batchTaskCount) -or
                    $batchTaskCount -lt 1 -or $batchTaskCount -gt 100)) {
                throw "Task count must be a whole number between 1 and 100."
            }
            $ProgramArguments = @([string]$computerCount, [string]$stepCount)
            if ($Program -eq "BatchSimulation") {
                $ProgramArguments += [string]$batchTaskCount
            }
            $ProgramArguments += $batchOptions
        }
    } elseif ($Program -in @("GraphSimulation", "GraphMpiSimulation")) {
        if ($Program -eq "GraphMpiSimulation" -and $ProgramArguments.Count -lt 4) {
            throw "GraphMpiSimulation requires topology, dimensions, steps and exchange before optional flags."
        }
        if ($ProgramArguments.Count -in @(1, 2)) {
            throw "Use computers steps scenario [exchange] [--converge] [--verify-steps] [--checkpoint directory interval] [--stop-after-checkpoint] [--resume directory]."
        }
    } elseif ($Program -eq "PointToPointDemo") {
        if ($ProgramArguments.Count -gt 0 -and
                ($ProgramArguments.Count -ne 1 -or $ProgramArguments[0] -cne "--non-blocking")) {
            throw "PointToPointDemo expects no arguments or --non-blocking."
        }
    } elseif ($Program -eq "MpiMicrobenchmark") {
        if ($ProgramArguments.Count -ne 4) {
            throw "MpiMicrobenchmark requires operation, words, warmups and trials."
        }
    } elseif ($ProgramArguments.Count -gt 0) {
        throw "$Program does not accept application arguments in this launcher."
    }

    $coreOutput = if ([IO.Path]::IsPathRooted($ClassDirectory)) {
        [IO.Path]::GetFullPath($ClassDirectory)
    } else {
        [IO.Path]::GetFullPath((Join-Path $projectRoot $ClassDirectory))
    }
    $mpjOutput = Join-Path $coreOutput "mpi"
    $classFile = Join-Path $mpjOutput "cybershieldmpi\$Program.class"

    if (!(Test-Path -LiteralPath $classFile -PathType Leaf)) {
        throw "Compiled demo missing. Run scripts/build-mpj.ps1 first."
    }

    if ($Program -ne "RankDemo") {
        foreach ($coreClass in @(
            "ComputerNode",
            "Network",
            "NetworkFactory",
            "SequentialSimulator",
            "ScenarioTask"
        )) {
            $coreFile = Join-Path $coreOutput `
                "cybershield\$coreClass.class"

            if (!(Test-Path -LiteralPath $coreFile -PathType Leaf)) {
                throw "Missing $coreClass.class. Run scripts/build-mpj.ps1 first."
            }
        }
    }

    if ($Program -eq "BatchSpeedupBenchmark") {
        $exporterClass = Join-Path $mpjOutput `
            "cybershieldmpi\BatchBenchmarkCsvExporter.class"

        if (!(Test-Path -LiteralPath $exporterClass -PathType Leaf)) {
            throw "CSV exporter class missing. Run scripts/build-mpj.ps1 first."
        }
    }

    $classpath = $mpjOutput `
        + [System.IO.Path]::PathSeparator `
        + $coreOutput

    $javaArguments = @(
        "-jar",
        $starterJar,
        "-np",
        [string]$Ranks,
        "-dev",
        "multicore",
        "-cp",
        $classpath,
        "cybershieldmpi.$Program"
    )

    $javaArguments += $ProgramArguments

    Write-Host "Program: $Program"
    Write-Host "Ranks: $Ranks"
    Write-Host "Execution mode: local multicore"
    Write-Host "Application arguments: $($ProgramArguments -join ' ')"

    if ($Program -eq "BatchSpeedupBenchmark") {
        Write-Host "Benchmark CSV folder: $(Join-Path $projectRoot 'out/benchmarks')"
        Write-Host "Check both result verification and CSV EXPORT PASS."
    }

    Write-Host ""

    # MPJ Express 0.44 can return 0 when a rank throws an exception.
    $requiredOutput = switch ($Program) {
        RankDemo {
            for ($rank = 0; $rank -lt $Ranks; $rank++) {
                "Hello from rank $rank of $Ranks"
            }
        }
        PointToPointDemo { "PASS: Worker result matches local and expected totals." }
        MultiRankSimulation { "All 3 MPJ worker results match local and expected totals." }
        CollectiveSimulation { "All 3 gathered results match local and expected totals." }
        BatchSimulation { "All $batchTaskCount batch results match local and expected totals." }
        GraphMpiSimulation {
            "ARBITRARY GRAPH PASS:*"
        }
        MpiRuntimeCapabilities {
            "MPI CAPABILITIES PASS:*"
        }
        MpiMicrobenchmark {
            "MPI MICROBENCH PASS:*"
        }
        GraphSimulation {
            if ($ProgramArguments -ccontains "--stop-after-checkpoint") {
                "GRAPH STOPPED AFTER CHECKPOINT at step *"
            } else {
                "GRAPH PASS: Distributed state matches the sequential chain."
            }
            if ($ProgramArguments -ccontains "--resume") {
                "GRAPH CHECKPOINT RESTORED at step *"
            }
        }
        BatchSpeedupBenchmark {
            "All 12 task totals passed verification*"
            "CSV EXPORT PASS"
        }
    }
    $observedOutput = [System.Collections.Generic.HashSet[string]]::new()
    $rankFailed = $false
    $configuredMpjHome = $env:MPJ_HOME
    Push-Location -LiteralPath $projectRoot

    try {
        $env:MPJ_HOME = $mpjHome.FullName
        $ErrorActionPreference = "Continue"
        & $javaCommand.Source @javaArguments 2>&1 | ForEach-Object {
            $line = $_.ToString().Trim()
            Write-Host $_
            foreach ($marker in $requiredOutput) {
                if ($line -like $marker) {
                    [void]$observedOutput.Add($marker)
                }
            }
            if ($line -match 'InvocationTargetException|^Caused by:|^Exception in thread') {
                $rankFailed = $true
            }
        }
        $runExitCode = $LASTEXITCODE
    } finally {
        $env:MPJ_HOME = $configuredMpjHome
        Pop-Location
        $ErrorActionPreference = "Stop"
    }

    if ($runExitCode -ne 0) {
        Write-Host "MPJ launcher returned exit code $runExitCode."
        exit $runExitCode
    }

    if ($rankFailed -or $observedOutput.Count -ne @($requiredOutput).Count) {
        throw "$Program did not report verified completion for this launch. Review the MPJ output above."
    }

    Write-Host ""
    Write-Host "MPJ launcher exited with code 0. Verified completion reported by $Program."
    exit 0
} catch {
    Write-Host "LAUNCH FAILED: $($_.Exception.Message)"
    exit 1
}
