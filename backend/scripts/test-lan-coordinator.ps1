param(
    [Parameter(Mandatory)]
    [string]$WorkerAddress,

    [string]$ClassDirectory
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot

if (-not $ClassDirectory) {
    $ClassDirectory = Join-Path $root "out"
}

$ClassDirectory = (Resolve-Path -LiteralPath $ClassDirectory).Path

$mainClass = Join-Path $ClassDirectory `
    "cybershield\MultiWorkerCoordinator.class"

if (-not (Test-Path $mainClass)) {
    throw "Coordinator class missing."
}

$parsedAddress = $null

if (-not [System.Net.IPAddress]::TryParse(
    $WorkerAddress, [ref]$parsedAddress
)) {
    throw "Invalid worker IP address."
}

if ($parsedAddress.IsIPv4MappedToIPv6) {
    $parsedAddress = $parsedAddress.MapToIPv4()
}
$WorkerAddress = $parsedAddress.ToString()

Write-Host "CyberShield - TCP Integration Validator"
Write-Host "Worker address: $WorkerAddress"

$watch = [System.Diagnostics.Stopwatch]::StartNew()

$output = @(
    & java -cp $ClassDirectory `
        cybershield.MultiWorkerCoordinator `
        $WorkerAddress 5001 `
        $WorkerAddress 5002 `
        $WorkerAddress 5003
)

$result = $LASTEXITCODE
$watch.Stop()

$output | ForEach-Object { Write-Host $_ }

if ($result -ne 0) {
    throw "Coordinator failed with exit code $result."
}

$expected = @(
    @{ Name = "No defence"; Total = 100; Port = 5001 },
    @{ Name = "Isolate Computer 1"; Total = 1; Port = 5002 },
    @{ Name = "Protect Computer 51"; Total = 50; Port = 5003 }
)

$passed = 0

foreach ($scenario in $expected) {
    $name = [regex]::Escape($scenario.Name)
    $endpoint = '(?<address>\[[^\]]+\]|[^:\s]+):' + $scenario.Port
    $total = $scenario.Total

    $pattern = "^\s*$name\s+$endpoint\s+$total\s+$total\s+YES\s*$"

    $row = @($output -match $pattern)
    $reported = $null
    if ($row.Count -ne 1 -or $row[0] -notmatch $pattern -or
            ![System.Net.IPAddress]::TryParse($Matches.address.Trim('[', ']'), [ref]$reported) -or
            !$parsedAddress.Equals($reported)) {
        throw "Incorrect or missing result: $($scenario.Name)"
    }

    Write-Host "PASS: $($scenario.Name)" -ForegroundColor Green
    $passed++
}

if (-not ($output -match "All 3 worker totals match local execution")) {
    throw "Completion confirmation missing."
}

Write-Host "`n=== INTEGRATION SUMMARY ==="
Write-Host "Passed: $passed/3"
Write-Host "Failed: 0"
Write-Host "Process elapsed: $($watch.ElapsedMilliseconds) ms"
Write-Host "TCP INTEGRATION: PASS" -ForegroundColor Green

exit 0