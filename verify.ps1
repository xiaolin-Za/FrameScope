$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
$env:Path="$env:JAVA_HOME\bin;$env:Path"
if (!(Test-Path 'build/classes/local/calmpad/FrameWindow.class')){throw 'Run build.ps1 first'}
$cp='build/tests;build/classes;deps/android-35/android.jar'
$tests=@(Get-ChildItem qa,qa/regression -File -Filter '*Test.java')
$paths=$tests.FullName
javac.exe -encoding UTF-8 -cp $cp -d build/tests $paths
if($LASTEXITCODE){throw 'Test compilation failed'}
foreach($test in $tests){
 java.exe -ea -cp $cp "local.calmpad.$($test.BaseName)"
 if($LASTEXITCODE){throw "$($test.Name) failed"}
}
& .\test.ps1
if($LASTEXITCODE){throw 'Mock failed'}
Write-Output "PASS $($tests.Count) test programs plus mock checks"
