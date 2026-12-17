# Requires PowerShell 7, JDK 21+, the original local inputs and populated caches.
[CmdletBinding()]
param(
    [string]$Base=(Join-Path $PSScriptRoot 'inputs/pocket-phone-1.9.1+1.21.11.jar'),
    [string]$RecoverySource=(Join-Path $PSScriptRoot 'inputs/recovery-source'),
    [string]$LibraryList=(Join-Path $PSScriptRoot 'inputs/libs.txt'),
    [string]$WebViewSdk=(Join-Path $PSScriptRoot 'inputs/webview2')
)
$ErrorActionPreference='Stop'
if($PSVersionTable.PSVersion.Major -lt 7){throw 'Use PowerShell 7 (pwsh).'}
$Base=(Resolve-Path -LiteralPath $Base).Path
if((Get-FileHash -LiteralPath $Base).Hash -ne '646913AAA0CC026B6EA082160BC831266F67E49EFF486A007E6FD4563C65D48E'){throw 'Original 1.9.1+1.21.11 donor digest mismatch'}
$RecoverySource=(Resolve-Path -LiteralPath $RecoverySource).Path
$LibraryList=(Resolve-Path -LiteralPath $LibraryList).Path
$WebViewSdk=(Resolve-Path -LiteralPath $WebViewSdk).Path
$work=Join-Path $PSScriptRoot '.work'
if(Test-Path -LiteralPath $work){if((Get-Item -LiteralPath $work).LinkType){throw 'The .work path must not be a link'}}
$id='build-'+[guid]::NewGuid().ToString('N')
$run=Join-Path $work $id
New-Item -ItemType Directory -Path "$run/src","$run/tests","$run/codec","$run/browser/webview2" -Force | Out-Null
foreach($f in 'Patch.java','LauncherPatch.java','CallPatch.java','Checks.java','PollTest.java'){
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot $f) -Destination $run
}
foreach($sub in 'src','tests'){
    Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot $sub) -File -Filter '*.java' |
        Copy-Item -Destination "$run/$sub"
}
foreach($f in 'browser/PocketPhoneWeb.cs','browser/PhoneVideo.cs','browser/build.ps1','codec/PocketCodec.cs','codec/build.ps1'){
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot $f) -Destination (Join-Path $run $f)
}
foreach($f in 'Microsoft.Web.WebView2.Core.dll','WebView2Loader.dll','LICENSE.txt','NOTICE.txt'){
    Copy-Item -LiteralPath (Join-Path $WebViewSdk $f) -Destination "$run/browser/webview2/$f"
}
foreach($f in 'assemble.ps1','classpath.ps1','checks-inner.ps1'){
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot "scripts/$f") -Destination $run
}
& "$PSScriptRoot/scripts/reconstruct-overlay.ps1" -RecoverySource $RecoverySource -OutputDirectory "$run/src"
& "$run/codec/build.ps1"
& "$run/browser/build.ps1"
Push-Location $run
try{& "$run/assemble.ps1" -Base $Base -LibraryList $LibraryList}
finally{Pop-Location}
$jar=Join-Path $run 'pocket-phone-2.0.30+1.21.11.jar'
if(!(Test-Path -LiteralPath $jar -PathType Leaf)){throw 'The build did not produce a JAR'}
[IO.File]::WriteAllText((Join-Path $work 'latest.txt'),$id)
[pscustomobject]@{ Jar=$jar; SHA256=(Get-FileHash -LiteralPath $jar).Hash }
