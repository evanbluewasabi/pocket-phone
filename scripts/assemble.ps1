param([Parameter(Mandatory)][string]$Base,[Parameter(Mandatory)][string]$LibraryList)
$ErrorActionPreference="Stop"
Set-Location $PSScriptRoot
. "$PSScriptRoot\classpath.ps1"
java -cp "$asm;$tr" net.fabricmc.tinyremapper.Main $Base named.jar $map intermediary named $mc
if($LASTEXITCODE){throw "remap local donor"}
$folder="build-"+[guid]::NewGuid().ToString('N').Substring(0,8)
$files=(Get-ChildItem src\*.java).FullName
javac --release 21 -proc:none -encoding UTF-8 -cp ("named.jar;"+($libs -join ';')) -d $folder @files
if($LASTEXITCODE){throw 'compile'}
$mapped="$folder-mapped.jar"
java -cp "$asm;$tr" net.fabricmc.tinyremapper.Main $folder $mapped $map named intermediary named.jar $libs[0] $libs[1]
if($LASTEXITCODE){throw 'map'}
javac --release 21 -proc:none -cp $asm Patch.java LauncherPatch.java CallPatch.java
if($LASTEXITCODE){throw 'compile patch'}
java -cp ".;$asm" Patch $Base $mapped
if($LASTEXITCODE){throw 'assemble'}
Set-Content -LiteralPath .build-path -Value $folder -Encoding utf8