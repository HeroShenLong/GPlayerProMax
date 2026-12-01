$projectDir = Split-Path -Parent $PSScriptRoot
$source = Join-Path $projectDir 'app\src\main\res\mipmap-xxxhdpi\ic_launcher.png'
$target = Join-Path $PSScriptRoot 'gplayer-server.ico'

if (-not (Test-Path -LiteralPath $source)) {
    throw "GPlayer icon source not found: $source"
}

Add-Type -AssemblyName System.Drawing
Add-Type @"
using System;
using System.Runtime.InteropServices;
public static class GPlayerIconNativeMethods {
    [DllImport("user32.dll", SetLastError = true)]
    public static extern bool DestroyIcon(IntPtr handle);
}
"@
$bitmap = [System.Drawing.Bitmap]::FromFile($source)
$iconHandle = [IntPtr]::Zero
$icon = $null
$stream = $null
try {
    $iconHandle = $bitmap.GetHicon()
    $icon = [System.Drawing.Icon]::FromHandle($iconHandle)
    $stream = [System.IO.File]::Open($target, [System.IO.FileMode]::Create, [System.IO.FileAccess]::Write)
    $icon.Save($stream)
} finally {
    if ($stream) { $stream.Dispose() }
    if ($icon) { $icon.Dispose() }
    if ($iconHandle -ne [IntPtr]::Zero) {
        [GPlayerIconNativeMethods]::DestroyIcon($iconHandle) | Out-Null
    }
    if ($bitmap) { $bitmap.Dispose() }
}

Write-Host "Desktop shortcut icon created: $target"
