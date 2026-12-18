param(
    [string]$Jdk = $env:JAVA_HOME,
    [string]$Mpj = $env:MPJ_HOME,
    [string]$Wix,
    [string]$Version = '3.0.2'
)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$build = Join-Path $root ("out\standalone-" + [guid]::NewGuid().ToString('N'))
$release = "$build\release"
$inputDir = "$build\input"
$resources = "$inputDir\resources"
$core = "$resources\backend\out"
$classes = "$build\classes"
$native = "$build\native"
$legal = "$resources\licenses"
New-Item -ItemType Directory -Path $classes,$release,$legal,"$core\mpi","$resources\scripts","$resources\mpj\lib","$resources\mpj\conf","$resources\mpj\logs" | Out-Null
Write-Host "Build $build"
if (!$Jdk) {
    Start-Process java.exe -ArgumentList '-XshowSettings:properties -version' -WindowStyle Hidden -RedirectStandardError "$build\settings.txt" -Wait
    $Jdk = [regex]::Match((Get-Content "$build\settings.txt" -Raw),'java\.home = ([^\r\n]+)').Groups[1].Value.Trim()
}
if (!$Wix) { $Wix = Split-Path (Get-Command candle.exe).Source }
$Jdk = (Resolve-Path -LiteralPath $Jdk).Path
$Mpj = (Resolve-Path -LiteralPath $Mpj).Path
$Wix = (Resolve-Path -LiteralPath $Wix).Path
$env:Path = "$Wix;$Jdk\bin;$env:Path"
foreach ($file in @("$Jdk\LICENSE","$Jdk\bin\jpackage.exe","$Mpj\LICENSE.txt","$Wix\light.exe","$env:CUDA_PATH\EULA.txt")) {
    if (!(Test-Path -LiteralPath $file)) { throw "Missing release input $file" }
}
if (!(Select-String -SimpleMatch 'Oracle No-Fee' "$Jdk\LICENSE")) { throw 'Review the JDK license and update the notice for this toolchain.' }
if (!(Select-String -SimpleMatch 'JAVA_VERSION="27.0.1.0.3"' "$Jdk\release") -or
    !(Select-String -SimpleMatch 'mpjexpress.version=0.44' "$Mpj\conf\mpjexpress.conf") -or
    !(Select-String -SimpleMatch '12.8.' "$env:CUDA_PATH\version.json")) {
    throw 'Release inputs differ from the reviewed notices. Verify versions and licenses first.'
}
function Invoke-JdkTool($tool) {
    & "$Jdk\bin\$tool.exe" @args
    if ($LASTEXITCODE) { throw "$tool exited with $LASTEXITCODE" }
}
function Get-Sources($folder) { Get-ChildItem "$root\$folder\*.java" -File | ForEach-Object FullName }

$desktop = @(Get-Sources 'src\cybershield')
$backend = @(Get-Sources 'backend\src\cybershield')
$mpi = @(Get-Sources 'backend\mpi-java\src\cybershieldmpi')
Invoke-JdkTool javac --release 21 -encoding UTF-8 -d $classes @desktop
Invoke-JdkTool javac --release 25 -encoding UTF-8 -d $core @backend
Invoke-JdkTool javac --release 25 -encoding UTF-8 -cp "$core;$Mpj\lib\mpj.jar" -d "$core\mpi" @mpi
Invoke-JdkTool java -cp $classes cybershield.DesktopIcon "$build\CyberShield.ico"
Invoke-JdkTool jar --create --file "$inputDir\CyberShield.jar" -C $classes .
Copy-Item "$root\scripts\compare-cuda-memory.ps1" "$resources\scripts"
(Get-Content "$Mpj\conf\mpjexpress.conf") -replace 'loglevel=DEBUG','loglevel=OFF' | Set-Content "$resources\mpj\conf\mpjexpress.conf" -Encoding ASCII
foreach ($jar in 'commons-cli-1.2','commons-codec-1.8','commons-io-2.4','daemon','daemonmanager','hybdev','loader1','loader2','log4j-1.2.11','mpi','mpiExp','mpj','mpjbuf','mpjdev','niodev','runtimecommon','smpdev','starter','xdev') {
    Copy-Item "$Mpj\lib\$jar.jar" "$resources\mpj\lib"
}
Copy-Item "$Mpj\LICENSE.txt","$Mpj\THIRDPARTY*.txt" $legal
Copy-Item "$env:CUDA_PATH\EULA.txt" "$legal\CUDA.txt"
Copy-Item "$env:CUDA_PATH\LICENSE" "$legal\CUDA-LICENSE.txt"
Copy-Item "$Wix\LICENSE.TXT" "$legal\WiX.txt"
Copy-Item "$Jdk\LICENSE" "$legal\Java.txt"

Copy-Item "$root\docs\windows\Installation-Guide.md","$root\docs\windows\Release-Notes.md","$root\docs\windows\Third-Party-Licenses.txt" $release
Copy-Item "$release\Third-Party-Licenses.txt" $legal
Copy-Item "$release\Installation-Guide.md" $resources
Get-ChildItem $legal -File | Where-Object Name -ne 'Third-Party-Licenses.txt' | Sort-Object Name | ForEach-Object {
    Add-Content "$release\Third-Party-Licenses.txt" -Value ("`r`n---- " + $_.Name + " ----") -Encoding UTF8
    Add-Content "$release\Third-Party-Licenses.txt" -Value (Get-Content $_.FullName -Raw -Encoding UTF8) -Encoding UTF8
}
& "$PSScriptRoot\build-release-native.cmd" $native
if ($LASTEXITCODE) { throw 'Native compilation or system import validation failed' }
New-Item "$resources\out" -ItemType Directory | Out-Null
Copy-Item "$native\*.exe" "$resources\out"
function Write-Manifest($directory,$target) {
    $list = Get-ChildItem $directory -File -Recurse | Sort-Object FullName | ForEach-Object {
        (Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash + '  ' + $_.FullName.Substring($directory.Length+1)
    }
    $list | Set-Content -LiteralPath $target -Encoding ASCII
}
Write-Manifest $inputDir "$inputDir\SHA256SUMS.txt"
$worker = "$build\worker.properties"
@('main-class=cybershield.CyberShieldWorker','win-menu=true','win-shortcut=false') | Set-Content $worker -Encoding ASCII
$image = "$build\CyberShield"
# Keep MPJ libraries off the desktop application class path.
New-Item "$build\launcher" -ItemType Directory | Out-Null
Copy-Item "$inputDir\CyberShield.jar" "$build\launcher"
Invoke-JdkTool jpackage --type app-image --name CyberShield --vendor CyberShield --app-version $Version --dest $build --input "$build\launcher" --main-jar CyberShield.jar --main-class cybershield.CyberShieldGUI --runtime-image $Jdk --icon "$build\CyberShield.ico" --java-options '-Dcybershield.packaged=true' --java-options '-Dcybershield.standalone=true' --add-launcher "CyberShield-Worker=$worker"
Copy-Item "$inputDir\resources","$inputDir\SHA256SUMS.txt" "$image\app" -Recurse
# jpackage can omit development files. Preserve the original Oracle distribution intact.
Get-ChildItem $Jdk -Recurse -File | ForEach-Object {
    $target = Join-Path "$image\runtime" $_.FullName.Substring($Jdk.Length+1)
    if (!(Test-Path -LiteralPath $target)) {
        [IO.Directory]::CreateDirectory((Split-Path $target)) | Out-Null
        Copy-Item -LiteralPath $_.FullName -Destination $target
    }
    if ((Get-FileHash -LiteralPath $target).Hash -ne (Get-FileHash -LiteralPath $_.FullName).Hash) { throw "Modified Java file $target" }
}
Write-Host 'Building installer'
Invoke-JdkTool jpackage --type exe --app-image $image --dest $build --name CyberShield --vendor CyberShield --app-version $Version --icon "$build\CyberShield.ico" --install-dir "CyberShield Desktop" --win-with-ui --win-menu-group CyberShield --win-menu --win-shortcut --win-shortcut-prompt --win-dir-chooser --win-per-user-install --win-upgrade-uuid 7fd9512b-bb50-4b30-9aba-129dd0375f2b
Copy-Item "$build\CyberShield-$Version.exe" "$release\CyberShield-Setup.exe"
Add-Type -AssemblyName System.IO.Compression.FileSystem
Set-Content "$image\portable.flag" 'Portable preferences' -Encoding ASCII
function Compress-Image($from,$name) {
    [IO.Compression.ZipFile]::CreateFromDirectory($from,"$release\$name.zip",[IO.Compression.CompressionLevel]::Fastest,$false)
}
Compress-Image $image 'CyberShield-Portable'
$peer = "$build\Worker"
New-Item "$peer\app" -ItemType Directory | Out-Null
Copy-Item "$image\runtime","$image\CyberShield-Worker.exe","$image\portable.flag" $peer -Recurse
Copy-Item "$image\app\CyberShield-Worker.cfg","$image\app\CyberShield.jar" "$peer\app"
New-Item "$peer\app\resources" -ItemType Directory | Out-Null
Copy-Item "$resources\backend","$resources\licenses","$resources\mpj","$resources\Installation-Guide.md" "$peer\app\resources" -Recurse
Write-Manifest "$peer\app" "$peer\app\SHA256SUMS.txt"
Compress-Image $peer 'CyberShield-Worker'
Write-Manifest $release "$release\SHA256SUMS.txt"
Write-Host "Release $release"
