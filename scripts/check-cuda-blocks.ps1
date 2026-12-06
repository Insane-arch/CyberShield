
$ErrorActionPreference = "Stop"

Write-Host "CyberShield - CUDA Block Size Checks"
Write-Host "Muhammad Hamza Naseer - 247121"
Write-Host "Sultan Majeed - 247187"
Write-Host ""

$projectRoot = Split-Path -Parent $PSScriptRoot
$executable = Join-Path $projectRoot "out\CudaContainment.exe"

if (-not (Test-Path $executable)) {
    throw "Build CudaContainment.exe before running these checks."
}

$cases = @(
    @{
        Name = "32 threads per block"
        Arguments = @("128", "129", "32")
        Threads = 32
        Steps = 128
        Valid = $true
    },
    @{
        Name = "64 threads per block"
        Arguments = @("128", "129", "64")
        Threads = 64
        Steps = 128
        Valid = $true
    },
    @{
        Name = "128 threads per block"
        Arguments = @("128", "129", "128")
        Threads = 128
        Steps = 128
        Valid = $true
    },
    @{
        Name = "256 threads per block"
        Arguments = @("128", "129", "256")
        Threads = 256
        Steps = 128
        Valid = $true
    },
    @{
        Name = "512 threads per block"
        Arguments = @("128", "129", "512")
        Threads = 512
        Steps = 128
        Valid = $true
    },
    @{
        Name = "1024 threads per block"
        Arguments = @("128", "129", "1024")
        Threads = 1024
        Steps = 128
        Valid = $true
    },
    @{
        Name = "Default block size"
        Arguments = @("128", "129")
        Threads = 128
        Steps = 128
        Valid = $true
    },
    @{
        Name = "Zero simulation steps"
        Arguments = @("0", "129", "32")
        Threads = 32
        Steps = 0
        Valid = $true
    },
    @{
        Name = "Zero block size"
        Arguments = @("128", "129", "0")
        Valid = $false
        ErrorText = "Threads per block must be a whole number"
    },
    @{
        Name = "Negative block size"
        Arguments = @("128", "129", "-32")
        Valid = $false
        ErrorText = "Threads per block must be a whole number"
    },
    @{
        Name = "Below minimum block size"
        Arguments = @("128", "129", "31")
        Valid = $false
        ErrorText = "Threads per block must be a whole number"
    },
    @{
        Name = "Above maximum block size"
        Arguments = @("128", "129", "1025")
        Valid = $false
        ErrorText = "Threads per block must be a whole number"
    },
    @{
        Name = "Non-power-of-two block size"
        Arguments = @("128", "129", "48")
        Valid = $false
        ErrorText = "Threads per block must be a power of two"
    },
    @{
        Name = "Decimal block size"
        Arguments = @("128", "129", "64.5")
        Valid = $false
        ErrorText = "Threads per block must be a whole number"
    },
    @{
        Name = "Non-numeric block size"
        Arguments = @("128", "129", "abc")
        Valid = $false
        ErrorText = "Threads per block must be a whole number"
    },
    @{
        Name = "Block size integer overflow"
        Arguments = @("128", "129", "99999999999999999999")
        Valid = $false
        ErrorText = "Threads per block must be a whole number"
    }
)

$passedCount = 0
$failedCount = 0
$computerCount = 129

foreach ($case in $cases) {

    $caseArguments = $case.Arguments
    $previousPreference = $ErrorActionPreference
    $ErrorActionPreference = "Continue"

    try {
        $output = & $executable @caseArguments 2>&1
        $exitCode = $LASTEXITCODE
    }
    finally {
        $ErrorActionPreference = $previousPreference
    }

    $outputText = (
        $output | ForEach-Object { "$_" }
    ) -join "`n"

    $passed = $false

    if ($case.Valid) {

        $threads = $case.Threads

        $blocks = [int][Math]::Ceiling(
            $computerCount / $threads
        )

        $launched = $blocks * $threads
        $unused = $launched - $computerCount

        $expectedLines = @(
            "Computers: $computerCount",
            "Simulation steps: $($case.Steps)",
            "Threads per block: $threads",
            "GPU blocks: $blocks",
            "Configured threads per launch: $launched",
            "Active simulation threads: $computerCount",
            "Unused threads per launch: $unused"
        )

        $outputLines = $outputText -split '\r?\n'

        $passed = (
            $exitCode -eq 0 -and
            $outputText.Contains(
                "All 4 CPU/GPU state comparisons passed."
            )
        )

        foreach ($line in $expectedLines) {

            if ($outputLines -cnotcontains $line) {

                $passed = $false

                Write-Host "Missing expected output: $line"
            }
        }

        if ($case.Steps -eq 0) {

            $expectedTotals = @(1, 1, 1, 1)

        }
        else {

            $expectedTotals = @(129, 1, 64, 64)
        }

        $rowPattern = '(?m)^(?:No defence|Isolate Computer \d+|Protect Computer \d+)\s+(\d+)\s+(\d+)\s+YES\s+PASS\s*$'

        $rows = [regex]::Matches(
            $outputText,
            $rowPattern
        )

        if ($rows.Count -ne 4) {

            $passed = $false

        }
        else {

            for ($index = 0; $index -lt 4; $index++) {

                $cpuTotal = [int]$rows[$index].Groups[1].Value
                $gpuTotal = [int]$rows[$index].Groups[2].Value
                $expected = $expectedTotals[$index]

                if ($cpuTotal -ne $expected -or
                    $gpuTotal -ne $expected) {

                    $passed = $false
                }
            }
        }

    }
    else {

        $passed = (
            $exitCode -ne 0 -and
            $outputText.Contains("Error:") -and
            $outputText.Contains($case.ErrorText)
        )
    }

    if ($passed) {

        $passedCount++

        Write-Host (
            "PASS  {0}" -f $case.Name
        ) -ForegroundColor Green

    }
    else {

        $failedCount++

        Write-Host (
            "FAIL  {0} (exit code: {1})" -f
            $case.Name,
            $exitCode
        ) -ForegroundColor Red

        Write-Host $outputText
    }
}

Write-Host ""
Write-Host "=== CUDA BLOCK SIZE CHECK SUMMARY ==="
Write-Host "Total checks: $($cases.Count)"
Write-Host "Passed: $passedCount"
Write-Host "Failed: $failedCount"

if ($failedCount -gt 0) {

    Write-Host ""
    Write-Host "CUDA BLOCK SIZE VERIFICATION FAILED" `
        -ForegroundColor Red

    exit 1
}

Write-Host ""

Write-Host "All $($cases.Count) CUDA block size checks passed." `
    -ForegroundColor Green

exit 0
