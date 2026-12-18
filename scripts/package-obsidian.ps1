param([switch]$Installer, [switch]$SmokeTest, [string]$RuntimeHome)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$build = Join-Path $root ("out\release-" + [guid]::NewGuid().ToString("N"))
$classes = Join-Path $build "classes"
$stage = Join-Path $build "input"
$image = Join-Path $build "CyberShield"
New-Item -ItemType Directory -Path $classes,$stage | Out-Null
if (!$RuntimeHome) {
    $settings = Start-Process java.exe -ArgumentList '-XshowSettings:properties -version' -WindowStyle Hidden -RedirectStandardError "$build\java-settings.txt" -Wait -PassThru
    $settings = Get-Content "$build\java-settings.txt" -Raw
    $RuntimeHome = [regex]::Match($settings,'java\.home = ([^\r\n]+)').Groups[1].Value.Trim()
}
if (!(Test-Path (Join-Path $RuntimeHome 'bin\java.exe'))) { throw "Provide a compatible runtime with bin\java.exe." }
$sources = @(Get-ChildItem "$root\src\cybershield\*.java" -File | ForEach-Object FullName)
& javac.exe --release 21 -encoding UTF-8 -d $classes @sources
if ($LASTEXITCODE) {throw 'Compilation failed'}
& java.exe -cp $classes cybershield.DesktopIcon "$build\CyberShield.ico"
if ($LASTEXITCODE) {throw 'Icon generation failed'}
& jar.exe --create --file "$stage\CyberShield.jar" -C $classes .
if ($LASTEXITCODE) {throw 'Jar creation failed'}
& jpackage.exe --type app-image --name CyberShield --app-version 3.0.0 --dest $build --input $stage --main-jar CyberShield.jar --main-class cybershield.CyberShieldGUI --runtime-image $RuntimeHome --icon "$build\CyberShield.ico" --java-options '-Dcybershield.packaged=true'
if ($LASTEXITCODE) {throw 'Application image failed'}
Write-Host "Launcher $image\CyberShield.exe"
if ($SmokeTest) {
    $clean = New-Item -ItemType Directory -Path "$build\clean working directory"
    $app = Start-Process -FilePath "$image\CyberShield.exe" -ArgumentList "--smoke-test" -WorkingDirectory $clean.FullName -PassThru
    try {
        for ($n=0; $n -lt 60; $n++) {
            Start-Sleep -Milliseconds 500
            $app.Refresh()
            if ($app.HasExited) {throw 'Application exited at startup'}
            $window = Get-Process -Name CyberShield -ErrorAction SilentlyContinue |
                Where-Object { $_.Path -eq "$image\CyberShield.exe" -and $_.MainWindowTitle -like 'CyberShield*' } |
                Select-Object -First 1
            if ($window -and $window.Responding) {break}
        }
        if (!$window -or !$window.Responding) {throw 'No responsive CyberShield window'}
        if (!$window.CloseMainWindow() -or !$app.WaitForExit(15000) -or $app.ExitCode) {throw 'Shutdown failed'}
        Write-Host 'Application startup and shutdown passed'
    } finally {
        if ($window -and !$window.HasExited) { $window.Kill() }
        if (!$app.HasExited) { $app.Kill() }
        $app.Dispose()
    }
}
if ($Installer) {
    & jpackage.exe --type msi --app-image $image --dest $build --name CyberShield --app-version 3.0.0 --win-menu --win-shortcut --win-shortcut-prompt --win-per-user-install --win-upgrade-uuid 7fd9512b-bb50-4b30-9aba-129dd0375f2b
    if ($LASTEXITCODE) {throw 'MSI creation failed. Check WiX on PATH.'}
    Get-FileHash "$build\*.msi"
}
