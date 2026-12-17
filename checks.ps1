# Run only the headless suite. This script never launches Minecraft.
[CmdletBinding()]
param(
    [string]$Base=(Join-Path $PSScriptRoot 'inputs/pocket-phone-1.9.1+1.21.11.jar'),
    [string]$LibraryList=(Join-Path $PSScriptRoot 'inputs/libs.txt')
)
$ErrorActionPreference='Stop'
$Base=(Resolve-Path -LiteralPath $Base).Path
$LibraryList=(Resolve-Path -LiteralPath $LibraryList).Path
$work=Join-Path $PSScriptRoot '.work'
$id=(Get-Content -LiteralPath (Join-Path $work 'latest.txt') -Raw).Trim()
if($id -notmatch '^build-[0-9a-f]{32}$' -or (Get-Item -LiteralPath $work).LinkType){throw 'Invalid local build pointer'}
$run=Join-Path $work $id
if((Get-Item -LiteralPath $run).LinkType){throw 'The local build directory must not be a link'}
Push-Location $run
try{& "$run/checks-inner.ps1" -Base $Base -LibraryList $LibraryList}
finally{Pop-Location}