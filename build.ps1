$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$bt="$PSScriptRoot\deps\android-15"
$jar="$PSScriptRoot\deps\android-35\android.jar"
$env:Path="$env:JAVA_HOME\bin;$bt;$env:Path"
function Assert-Result {if($LASTEXITCODE -ne 0){throw "Build failed $LASTEXITCODE"}}
New-Item -Force -ItemType Directory build\classes,build\dex | Out-Null
$ndk="$PSScriptRoot\deps\android-ndk-r27c"
if($env:ANDROID_NDK_HOME){$ndk=$env:ANDROID_NDK_HOME}
$bin="$ndk\toolchains\llvm\prebuilt\windows-x86_64\bin"
New-Item -Force -ItemType Directory build/lib/arm64-v8a | Out-Null
& "$bin\clang.exe" --target=aarch64-linux-android30 -std=c11 -fPIC -O3 -Wall -shared "-Wl,-z,max-page-size=16384" "-Wl,--no-undefined" -o build/lib/arm64-v8a/libtide.so native/tide.c -lvulkan -llog -lm
Assert-Result
& "$ndk\shader-tools\windows-x86_64\glslc.exe" --target-env=vulkan1.2 -O native/tidal.comp -o assets/tidal.spv
Assert-Result
& "$ndk\shader-tools\windows-x86_64\spirv-val.exe" --target-env vulkan1.2 assets/tidal.spv
Assert-Result
aidl.exe -Isrc -obuild src\local\calmpad\IBridge.aidl
Assert-Result
aapt2.exe compile --dir res -o build\res.zip
Assert-Result
aapt2.exe link -A assets -I $jar --manifest AndroidManifest.xml -o build\base.apk build\res.zip
Assert-Result
$libs=(Get-ChildItem deps\*.jar).FullName
$src=(Get-ChildItem src,build\local -Recurse -Filter *.java).FullName
javac.exe "-J-Dfile.encoding=UTF-8" -encoding UTF-8 -source 8 -target 8 -bootclasspath "$jar;$bt\core-lambda-stubs.jar" -classpath ($libs -join ';') -d "$PSScriptRoot\build\classes" $src
Assert-Result
jar.exe cf build\code.jar -C "$PSScriptRoot\build\classes" .
Assert-Result
java.exe -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --min-api 30 --lib $jar --output build\dex build\code.jar $libs
Assert-Result
jar.exe uf build\base.apk -C build\dex classes.dex -C build lib/arm64-v8a/libtide.so
Assert-Result
zipalign.exe -f 4 build\base.apk build\aligned.apk
Assert-Result
$keyDir=if($env:FRAMESCOPE_KEY_DIR){$env:FRAMESCOPE_KEY_DIR}else{"$PSScriptRoot\build"}
$keyFile=Join-Path $keyDir 'local.p12'
$keyPass=Join-Path $keyDir 'key.dpapi'
if($env:FRAMESCOPE_KEY_DIR -and (!(Test-Path $keyFile) -or !(Test-Path $keyPass))){throw 'Configured signing key not available'}
if(!(Test-Path $keyFile)){
$env:CALMPASS=[Guid]::NewGuid().ToString('N')
$env:CALMPASS | ConvertTo-SecureString -AsPlainText -Force | ConvertFrom-SecureString | Set-Content build\key.dpapi
keytool.exe -genkeypair -alias calm -keystore build\local.p12 -storepass:env CALMPASS -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=CalmPad Local"
Assert-Result
}else{$env:CALMPASS=[Net.NetworkCredential]::new('',(Get-Content $keyPass | ConvertTo-SecureString)).Password}
java.exe -jar "$bt\lib\apksigner.jar" sign --ks $keyFile --ks-pass env:CALMPASS --out CalmPad.apk build\aligned.apk
Assert-Result
Remove-Item Env:CALMPASS
java.exe -jar "$bt\lib\apksigner.jar" verify --verbose CalmPad.apk
Assert-Result
