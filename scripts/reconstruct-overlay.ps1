param(
    [Parameter(Mandatory)][string]$RecoverySource,
    [Parameter(Mandatory)][string]$OutputDirectory
)
$ErrorActionPreference='Stop'
function Normalize([string]$s){
    return $s.Replace("`r`n","`n").Replace("`r","`n").TrimEnd("`n")+"`n"
}
function Digest([string]$s){
    return [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData([Text.Encoding]::UTF8.GetBytes($s))).ToLowerInvariant()
}
foreach($name in 'CameraFeed.java','Video.java','VideoRate.java'){
    $spec=Get-Content -LiteralPath (Join-Path $PSScriptRoot "../overlay/$name.json") -Raw | ConvertFrom-Json
    $raw=Normalize ([IO.File]::ReadAllText((Resolve-Path -LiteralPath (Join-Path $RecoverySource $name)).Path))
    if((Digest $raw) -ne $spec.baseSha256){throw "Local baseline source does not match: $name (see docs/PROVENANCE.md)"}
    $sb=[Text.StringBuilder]::new()
    foreach($p in $spec.parts){
        if($null -ne $p.insert){[void]$sb.Append([string]$p.insert)}
        else{
            if($p.from -lt 0 -or $p.count -lt 1 -or $p.from+$p.count -gt $raw.Length){throw 'Invalid copy span'}
            [void]$sb.Append($raw,[int]$p.from,[int]$p.count)
        }
    }
    $out=$sb.ToString()
    if((Digest $out) -ne $spec.targetSha256){throw "Overlay did not reproduce: $name"}
    [IO.File]::WriteAllText((Join-Path $OutputDirectory $name),$out,[Text.UTF8Encoding]::new($false))
}
'PASS three overlays reproduced from private inputs'