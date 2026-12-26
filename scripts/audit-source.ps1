# Reports file names and categories only; never prints candidate values.
[CmdletBinding()]
param([switch]$FromIndex,[switch]$FromHead)
$ErrorActionPreference='Stop'
Set-Location (Split-Path -Parent $PSScriptRoot)
if($FromIndex -and $FromHead){throw 'Select one tree'}
if($FromIndex){$files=@(& git ls-files)}
elseif($FromHead){$files=@(& git ls-tree -r --name-only HEAD)}
else{
 $files=@(Get-ChildItem -LiteralPath $PWD -File -Force|% Name)
 foreach($dir in 'src','tests','scripts','browser','codec','docs','overlay','26.3','26.3/src','26.3/game','26.3/tests','26.3/resources'){
  $files+=@(Get-ChildItem -LiteralPath $dir -File -Force|% {"$dir/$($_.Name)"})
 }
}
if(($FromIndex -or $FromHead) -and $LASTEXITCODE){throw 'Git could not list the selected tree'}
$allow='^(?:\.gitignore|\.gitattributes|README\.md|CHANGELOG\.md|LICENSE|LICENSE-SCOPE\.md|26\.3/(?:README\.md|build\.gradle|settings\.gradle|gradle\.properties|(?:src|game|tests)/[A-Za-z][A-Za-z0-9]*\.java|game/fabric\.mod\.json|resources/(?:fabric\.mod|pocket\.mixins)\.json)|[A-Za-z][A-Za-z0-9-]*\.ps1|[A-Za-z][A-Za-z0-9]*\.java|docs/[A-Za-z0-9_-]+\.md|scripts/[A-Za-z0-9_-]+\.ps1|overlay/(?:Video|VideoRate|CameraFeed)\.java\.json|(?:src|tests)/[A-Za-z][A-Za-z0-9]*\.java|tests/fabric\.mod\.json|(?:browser|codec)/[A-Za-z][A-Za-z0-9]*\.(?:cs|ps1))$'
$domains='(?:^|\.)(?:example\.(?:com|net|org)|invalid|test|localhost|github\.com|githubusercontent\.com|google\.com|googlevideo\.com|googleapis\.com|gstatic\.com|googleusercontent\.com|microsoft\.com|mozilla\.(?:org|net)|youtube\.com|youtu\.be|youtube-nocookie\.com|ytimg\.com|minecraft\.net|wikipedia\.org|wikimedia\.org|fabricmc\.net|w3\.org|w3schools\.com|modrinth\.com|maxhenkel\.de|instagram\.com|tiktok\.com|bing\.com|duckduckgo\.com|reddit\.com|redd\.it|netflix\.com|vimeo\.com|twitch\.tv)$'
$sensitive='(?i)[A-Z]:[\\/]+Users[\\/]|/home/[a-z0-9_.-]+/|-----BEGIN [A-Z ]*PRIVATE KEY-----|\b(?:gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{25,}|AKIA[0-9A-Z]{16}|sk-(?:proj-)?[A-Za-z0-9_-]{25,})\b|eyJ[A-Za-z0-9_-]{14,}\.[A-Za-z0-9_-]{14,}\.[A-Za-z0-9_-]{14,}'
$credential='(?im)\b(?:api[_-]?key|client[_-]?secret|access[_-]?token|refresh[_-]?token|password)\s*[:=]\s*["''](?!dummy|fixture|test|example|not-a|never)[A-Za-z0-9_-]{12,}["'']'
$findings=[Collections.Generic.List[string]]::new()
# 26.3/src may only hold ports of files already in src/, or these files written for the port. Everything else is recovered code.
$ported='Keys','FilePicker','FrontExtractMixin','FrontSectionsMixin','FrontSkyMixin','GameRendererAccess'|% {"26.3/src/$_.java"}
foreach($file in $files){
 if($file -like '26.3/src/*' -and $file -notin $ported -and $file.Substring(5) -notin $files){$findings.Add("$file [not authored]");continue}
 if($file -notmatch $allow -or $file -in 'src/Video.java','src/VideoRate.java','src/CameraFeed.java','src/Memo.java'){ $findings.Add("$file [path]"); continue }
 if($FromIndex){$s=(& git show ":$file") -join "`n"; if($LASTEXITCODE){throw 'Failed to read staged blob'}}
 elseif($FromHead){$s=(& git show "HEAD:$file") -join "`n"; if($LASTEXITCODE){throw 'Failed to read committed blob'}}
 else{
  $item=Get-Item -LiteralPath $file
  if($item.LinkType -or $item.Length -gt 150000){$findings.Add("$file [file attributes]");continue}
  $s=[IO.File]::ReadAllText($item.FullName)
 }
 if($s.IndexOf([char]0) -ge 0){$findings.Add("$file [binary]")}
 if($file -eq 'scripts/audit-source.ps1'){continue} # rules themselves contain the patterns
 if($s -match $sensitive -or $s -match $credential){$findings.Add("$file [possible secret or personal path]")}
 $addresses=@([regex]::Matches($s,'(?i)[\w.%+-]+@[\w.-]+\.[a-z]{2,}')|where {$file -notmatch '^tests/(?:Browser|BrowserEngine)Test\.java$' -or $_.Value -notmatch '^fixture@'})
 if($addresses.Count){$findings.Add("$file [address]")}
 foreach($m in [regex]::Matches($s,'(?i)(?:https?|wss?)://(?<h>[a-z0-9][a-z0-9._-]+(?:\.[a-z0-9_-]+)+|localhost)')){
  $h=$m.Groups['h'].Value
  if($h -match $domains){continue}
  if(($file -match 'Test\.java$|^PhoneTest\.java$') -and $h -match '^(?:\d+\.){3}\d+$'){continue} # literal addresses in negative-only URL fixtures
  $findings.Add("$file [unreviewed host]")
 }
}
if($findings.Count){$findings|Sort-Object -Unique;throw 'Source audit found entries requiring review'}
"PASS source-only path and secret scan: $($files.Count) files"
