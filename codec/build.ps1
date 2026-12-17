$ErrorActionPreference='Stop'
$exe=Join-Path $PSScriptRoot 'PocketCodec.exe'
$source=Join-Path $PSScriptRoot 'PocketCodec.cs'
$csc=Join-Path $env:WINDIR 'Microsoft.NET\Framework64\v4.0.30319\csc.exe'
if(!(Test-Path -LiteralPath $csc -PathType Leaf)){throw 'The in-box 64-bit Windows C# compiler is required for this helper'}
& $csc /nologo /optimize+ /platform:x64 /target:winexe "/out:$exe" $source
if($LASTEXITCODE){throw 'codec helper compilation failed'}
$sha=(Get-FileHash -LiteralPath $exe -Algorithm SHA256).Hash.ToLowerInvariant()
$p=Join-Path (Split-Path -Parent $PSScriptRoot) 'src\NativeVideo.java'
$text=[IO.File]::ReadAllText($p)
$pattern='DIGEST="[0-9a-fA-F]{64}"'
if(([regex]::Matches($text,$pattern)).Count -ne 1){throw 'Expected exactly one helper digest in the Java bridge'}
$text=$text -replace $pattern,('DIGEST="'+$sha+'"')
[IO.File]::WriteAllText($p,$text)
Write-Host "Pinned PocketCodec SHA-256: $sha"