# Rebuild the transparent x64 helper using the .NET Framework compiler included in Windows.
# The two runtime DLLs are Microsoft's redistributables from Microsoft.Web.WebView2 1.0.4370.26.
$ErrorActionPreference='Stop'
Push-Location $PSScriptRoot
try {
 $out='webview2'
 $core='43319ABB99F77A74CC7E05C987E8E3DC9029BFD95BB2BBB9EEF61C4976998313'
 $loader='37996D81F0F3A13E93549F74F722FCE25D70B00E93E4A470C34B75D7231BFD1D'
 if((Get-FileHash "$out\Microsoft.Web.WebView2.Core.dll" -Algorithm SHA256).Hash -ne $core -or
    (Get-FileHash "$out\WebView2Loader.dll" -Algorithm SHA256).Hash -ne $loader){throw 'SDK digest mismatch'}
 & "$env:windir\Microsoft.NET\Framework64\v4.0.30319\csc.exe" /nologo /optimize+ /target:winexe /platform:x64 /out:webview2\PocketPhoneWeb.exe /r:webview2\Microsoft.Web.WebView2.Core.dll /r:System.Drawing.dll /r:System.Windows.Forms.dll /r:System.Runtime.Serialization.dll PocketPhoneWeb.cs PhoneVideo.cs
 if($LASTEXITCODE){throw 'WebView2 helper compilation failed'}
 $exe=(Get-FileHash "$out\PocketPhoneWeb.exe" -Algorithm SHA256).Hash
 "package dev.pocket; final class BrowserHashes {static final String EXE=""$exe"", CORE=""$core"", LOADER=""$loader"";}" | Set-Content -LiteralPath '..\src\BrowserHashes.java' -Encoding ASCII
 Write-Host "Pinned helper SHA-256 $exe"
}finally{Pop-Location}