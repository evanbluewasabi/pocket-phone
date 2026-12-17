param([Parameter(Mandatory)][string]$Base,[Parameter(Mandatory)][string]$LibraryList)
$ErrorActionPreference="Stop"
Set-Location $PSScriptRoot
. "$PSScriptRoot\classpath.ps1"
$build=(Get-Content .build-path -Raw).Trim()
$folder="checks-"+[guid]::NewGuid().ToString('N').Substring(0,8)
$cp="$folder;$build;named.jar;"+($libs -join ';')
javac --release 21 -proc:none -encoding UTF-8 -cp $cp -d $folder Checks.java PollTest.java tests\GroupTest.java tests\VideoRetryTest.java tests\BrowserEngineTest.java tests\BrowserTest.java tests\DiagnosticLogTest.java tests\HandsetTurnTest.java tests\HudClearanceTest.java tests\HomeLayoutTest.java tests\CallDefaultsTest.java tests\MicDenialTest.java tests\FaceCommandTest.java tests\FacePairTest.java tests\FrameRateTest.java tests\PortraitQualityTest.java tests\PortraitTransportTest.java tests\NativeCallTest.java
if($LASTEXITCODE){throw 'compile checks'}
java -cp $cp dev.pocket.HandsetTurnTest
if($LASTEXITCODE){throw 'turn geometry'}
java -cp $cp dev.pocket.HudClearanceTest
if($LASTEXITCODE){throw 'vanilla HUD geometry'}
java -cp $cp dev.pocket.Checks $Base pocket-phone-2.0.30+1.21.11.jar
if($LASTEXITCODE){throw 'checks'}
java -cp $cp dev.pocket.BrowserEngineTest
if($LASTEXITCODE){throw 'web URL checks'}
java -cp $cp dev.pocket.DiagnosticLogTest
if($LASTEXITCODE){throw 'diagnostic redaction'}
java -cp $cp dev.pocket.BrowserTest
if($LASTEXITCODE){throw 'video URL checks'}
java -cp $cp dev.pocket.PollTest
if($LASTEXITCODE){throw 'poll'}
java -cp $cp dev.pocket.VideoRetryTest
if($LASTEXITCODE){throw 'video replay'}

java -cp $cp dev.pocket.MicDenialTest
if($LASTEXITCODE){throw "Mic fallback checks failed"}
java -cp $cp dev.pocket.CallDefaultsTest
if($LASTEXITCODE){throw "Call defaults checks failed"}
java -cp $cp dev.pocket.HomeLayoutTest
if($LASTEXITCODE){throw 'launcher'}

$livecp="$folder;pocket-phone-2.0.30+1.21.11.jar;$mc;"+($libs -join ';')
java -cp $livecp dev.pocket.FaceCommandTest
if($LASTEXITCODE){throw "Patched command hook"}
java -cp $livecp dev.pocket.FacePairTest
if($LASTEXITCODE){throw "Two-endpoint call test"}
java -cp $livecp dev.pocket.PortraitQualityTest
if($LASTEXITCODE){throw "Portrait quality, bounds, and RGB"}
java -cp $livecp dev.pocket.PortraitTransportTest
if($LASTEXITCODE){throw "Portrait loss fallback"}
java -cp $livecp dev.pocket.NativeCallTest
if($LASTEXITCODE){throw "Native media recovery/fallback"}