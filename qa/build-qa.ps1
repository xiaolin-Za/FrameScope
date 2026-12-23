$ErrorActionPreference = 'Continue'
$root = Split-Path $PSScriptRoot -Parent
$jdk = Join-Path $root 'deps\jdk'
$bt = Join-Path $root 'deps\android-15'
$jar = Join-Path $root 'deps\android-35\android.jar'
$out = Join-Path $root 'qa-build'

if (!(Test-Path -LiteralPath (Join-Path $jdk 'bin\javac.exe'))) {
    throw 'Missing deps\jdk. Put JDK 17 under deps\jdk first.'
}
if (!(Test-Path -LiteralPath (Join-Path $bt 'aapt2.exe'))) {
    throw 'Missing deps\android-15. Put Android SDK Build Tools 35 under deps\android-15 first.'
}
foreach ($p in @('classes', 'dex')) {
    $path = Join-Path $out $p
    if (Test-Path -LiteralPath $path) { Remove-Item -LiteralPath $path -Recurse -Force }
    New-Item -ItemType Directory -Path $path -Force | Out-Null
}

$source = @(
    (Join-Path $root 'src\local\calmpad\GpuEngine.java'),
    (Join-Path $root 'src\local\calmpad\BatteryGauge.java'),
    (Join-Path $PSScriptRoot 'src\local\calmpad\bench\GpuBenchInstrumentation.java')
)
& (Join-Path $jdk 'bin\javac.exe') "-J-Dfile.encoding=UTF-8" -encoding UTF-8 -source 8 -target 8 `
    -bootclasspath "$jar;$bt\core-lambda-stubs.jar" -d (Join-Path $out 'classes') @source
if ($LASTEXITCODE -ne 0) { throw 'QA javac failed' }

$testJar = Join-Path $out 'test-code.jar'
& (Join-Path $jdk 'bin\jar.exe') cf $testJar -C (Join-Path $out 'classes') .
if ($LASTEXITCODE -ne 0) { throw 'QA jar failed' }

& (Join-Path $jdk 'bin\java.exe') -cp (Join-Path $bt 'lib\d8.jar') com.android.tools.r8.D8 `
    --min-api 30 --lib $jar --output (Join-Path $out 'dex') $testJar
if ($LASTEXITCODE -ne 0) { throw 'QA d8 failed' }

$base = Join-Path $out 'base.apk'
& (Join-Path $bt 'aapt2.exe') link -I $jar --manifest (Join-Path $PSScriptRoot 'AndroidManifest.xml') -o $base
if ($LASTEXITCODE -ne 0) { throw 'QA aapt2 link failed' }
& (Join-Path $jdk 'bin\jar.exe') uf $base -C (Join-Path $out 'dex') classes.dex
if ($LASTEXITCODE -ne 0) { throw 'QA dex package failed' }

$aligned = Join-Path $out 'aligned.apk'
& (Join-Path $bt 'zipalign.exe') -f 4 $base $aligned
if ($LASTEXITCODE -ne 0) { throw 'QA zipalign failed' }

$keystore = Join-Path $root 'build\local.p12'
$encoded = Join-Path $root 'build\key.dpapi'
if (!(Test-Path -LiteralPath $keystore) -or !(Test-Path -LiteralPath $encoded)) {
    throw 'Missing build\local.p12 or build\key.dpapi. Run build.ps1 on this working copy first.'
}
$env:CALMPASS = [Net.NetworkCredential]::new('', (Get-Content -LiteralPath $encoded | ConvertTo-SecureString)).Password
try {
    & (Join-Path $jdk 'bin\java.exe') -jar (Join-Path $bt 'lib\apksigner.jar') sign `
        --ks $keystore --ks-pass env:CALMPASS --out (Join-Path $out 'ignite-check.apk') $aligned
    if ($LASTEXITCODE -ne 0) { throw 'QA signing failed' }
} finally {
    Remove-Item Env:CALMPASS -ErrorAction SilentlyContinue
}
Write-Output (Join-Path $out 'ignite-check.apk')
