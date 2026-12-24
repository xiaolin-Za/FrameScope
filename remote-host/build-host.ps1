param([switch]$SkipImage)

$ErrorActionPreference = "Stop"
$repo = Split-Path -Parent $PSScriptRoot
$outRoot = Join-Path $repo "qa-build\remote-host"
$classes = Join-Path $outRoot "classes"
$jarDir = Join-Path $outRoot "jar"
$jar = Join-Path $jarDir "FrameScopeRemoteHost.jar"
$imageRoot = Join-Path $outRoot "image"

$env:JAVA_HOME = $env:JAVA_HOME
$jdk = $env:JAVA_HOME
if ([string]::IsNullOrWhiteSpace($jdk) -or -not (Test-Path -LiteralPath (Join-Path $jdk "bin\javac.exe"))) {
    $bundled = Join-Path $repo "deps\jdk"
    if (-not (Test-Path -LiteralPath (Join-Path $bundled "bin\javac.exe"))) {
        throw "JDK 17 not found. Set JAVA_HOME or restore deps\jdk."
    }
    $jdk = $bundled
}

New-Item -ItemType Directory -Path $classes, $jarDir -Force | Out-Null
$sources = @(Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot "src\local\calmpad\remote\host") -Filter "*.java" |
    ForEach-Object { $_.FullName })
$sources += (Join-Path $repo "src\local\calmpad\remote\RemoteWire.java")
$sources += (Join-Path $repo "src\local\calmpad\remote\ProcessSummary.java")
& (Join-Path $jdk "bin\javac.exe") -encoding UTF-8 -d $classes @sources
if ($LASTEXITCODE -ne 0) { throw "javac failed ($LASTEXITCODE)" }

& (Join-Path $jdk "bin\jar.exe") --create --file $jar --main-class local.calmpad.remote.host.HostApp -C $classes .
if ($LASTEXITCODE -ne 0) { throw "jar failed ($LASTEXITCODE)" }
& (Join-Path $jdk "bin\jar.exe") --update --file $jar -C $repo LICENSE
if ($LASTEXITCODE -ne 0) { throw "jar license update failed ($LASTEXITCODE)" }
Write-Output "JAR: $jar ($((Get-Item -LiteralPath $jar).Length) bytes)"

if ($SkipImage) { exit 0 }
$jpackage = Join-Path $jdk "bin\jpackage.exe"
if (-not (Test-Path -LiteralPath $jpackage)) {
    Write-Output "jpackage not found; JAR is still runnable with Java 17."
    exit 0
}
if (Test-Path -LiteralPath $imageRoot) { Remove-Item -LiteralPath $imageRoot -Recurse -Force }
New-Item -ItemType Directory -Path $imageRoot -Force | Out-Null
& $jpackage --type app-image --input $jarDir --main-jar "FrameScopeRemoteHost.jar" `
    --main-class local.calmpad.remote.host.HostApp --name "FrameScopeRemoteHost" `
    --dest $imageRoot --java-options "-Dfile.encoding=UTF-8"
if ($LASTEXITCODE -ne 0) { throw "jpackage failed ($LASTEXITCODE)" }
$appDir = Join-Path $imageRoot "FrameScopeRemoteHost"
Copy-Item -LiteralPath (Join-Path $PSScriptRoot "README.md") -Destination (Join-Path $appDir "README.md") -Force
Copy-Item -LiteralPath (Join-Path $repo "LICENSE") -Destination (Join-Path $appDir "LICENSE") -Force
Write-Output "APP: $appDir"
