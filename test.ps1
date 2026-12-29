$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
New-Item build -ItemType Directory -Force | Out-Null
$code=Get-Content src/local/calmpad/Bridge.java -Raw
$fake=Get-Content mock.txt -Raw
$out=$code.Substring(0,$code.IndexOf(' static String exec'))+$fake+$code.Substring($code.IndexOf(' static String mode('))
$out+="`n"+(Get-Content src/local/calmpad/FrameWindow.java -Raw).Substring((Get-Content src/local/calmpad/FrameWindow.java -Raw).IndexOf("final class FrameWindow"))
$out+="`n"+(Get-Content src/local/calmpad/ClockSnapshot.java -Raw).Substring((Get-Content src/local/calmpad/ClockSnapshot.java -Raw).IndexOf("final class ClockSnapshot"))
$out.Replace("Frequency.trace()",'""').Replace('package local.calmpad;','').Replace('import android.os.Binder;','').Replace(' extends IBridge.Stub','').Replace('android.os.Process.myUid()','2000') | Set-Content -Encoding utf8NoBOM build/Bridge.java
& "$env:JAVA_HOME\bin\java.exe" "-Dfile.encoding=UTF-8" -ea build/Bridge.java
if($LASTEXITCODE){throw 'test failed'}
