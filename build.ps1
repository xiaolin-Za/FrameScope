$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$bt="$PSScriptRoot\deps\android-15"
$jar="$PSScriptRoot\deps\android-35\android.jar"
$env:Path="$env:JAVA_HOME\bin;$bt;$env:Path"
function Assert-Result {if($LASTEXITCODE -ne 0){throw "Build failed $LASTEXITCODE"}}
New-Item -Force -ItemType Directory build\classes,build\dex | Out-Null
aidl.exe -Isrc -obuild src\local\calmpad\IBridge.aidl
Assert-Result
aapt2.exe compile --dir res -o build\res.zip
Assert-Result
aapt2.exe link -I $jar --manifest AndroidManifest.xml -o build\base.apk build\res.zip
Assert-Result
$libs=(Get-ChildItem deps\*.jar).FullName
$src=(Get-ChildItem src,build\local -Recurse -Filter *.java).FullName
javac.exe "-J-Dfile.encoding=UTF-8" -encoding UTF-8 -source 8 -target 8 -bootclasspath "$jar;$bt\core-lambda-stubs.jar" -classpath ($libs -join ';') -d "$PSScriptRoot\build\classes" $src
Assert-Result
jar.exe cf build\code.jar -C "$PSScriptRoot\build\classes" .
Assert-Result
java.exe -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --min-api 30 --lib $jar --output build\dex build\code.jar $libs
Assert-Result
jar.exe uf build\base.apk -C build\dex classes.dex
Assert-Result
zipalign.exe -f 4 build\base.apk build\aligned.apk
Assert-Result
if(!(Test-Path build\local.p12)){
$env:CALMPASS=[Guid]::NewGuid().ToString('N')
$env:CALMPASS | ConvertTo-SecureString -AsPlainText -Force | ConvertFrom-SecureString | Set-Content build\key.dpapi
keytool.exe -genkeypair -alias calm -keystore build\local.p12 -storepass:env CALMPASS -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=CalmPad Local"
Assert-Result
}else{$env:CALMPASS=[Net.NetworkCredential]::new('',(Get-Content build\key.dpapi | ConvertTo-SecureString)).Password}
java.exe -jar "$bt\lib\apksigner.jar" sign --ks build\local.p12 --ks-pass env:CALMPASS --out CalmPad.apk build\aligned.apk
Assert-Result
Remove-Item Env:CALMPASS
java.exe -jar "$bt\lib\apksigner.jar" verify --verbose CalmPad.apk
Assert-Result





