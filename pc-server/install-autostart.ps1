$ErrorActionPreference = 'Stop'
$projectDir = Split-Path -Parent $PSScriptRoot
$pcServerDir = $PSScriptRoot
$runBat = Join-Path $pcServerDir 'run-server.bat'
$silentVbs = Join-Path $pcServerDir 'launch-silent.vbs'
$manageVbs = Join-Path $pcServerDir 'launch-manage-silent.vbs'
$iconScript = Join-Path $pcServerDir 'create-icon.ps1'
$iconFile = Join-Path $pcServerDir 'gplayer-server.ico'
$taskName = 'GPlayer Pro Max PC Video Server'
$legacyDuplicateTasks = @(
    'GPlayer Pro Max PC Video Server Test',
    'GPlayer Pro Max PC Video Server Test2'
)
$shortcutName = 'GPlayer Pro Max - PC Video.lnk'
$desktop = [Environment]::GetFolderPath('Desktop')
$shortcutPath = Join-Path $desktop $shortcutName
$wscriptExe = Join-Path $env:WINDIR 'System32\wscript.exe'
$powerShellExe = Join-Path $env:WINDIR 'System32\WindowsPowerShell\v1.0\powershell.exe'

if (-not (Test-Path -LiteralPath $runBat)) {
    throw "Server launcher not found: $runBat"
}
if (-not (Test-Path -LiteralPath $silentVbs)) {
    throw "Silent VBS launcher not found: $silentVbs"
}

if (-not (Test-Path -LiteralPath $iconFile)) {
    & $powerShellExe -NoProfile -ExecutionPolicy Bypass -File $iconScript
}

# Remove legacy duplicate test tasks if present
foreach ($dup in $legacyDuplicateTasks) {
    $existing = Get-ScheduledTask -TaskName $dup -ErrorAction SilentlyContinue
    if ($existing) {
        Unregister-ScheduledTask -TaskName $dup -Confirm:$false -ErrorAction SilentlyContinue
        Write-Host "Removed duplicate legacy task: $dup"
    }
}

# Update Desktop shortcut to launch V7.0.0 silently and open management page
$shell = New-Object -ComObject WScript.Shell
$shortcut = $shell.CreateShortcut($shortcutPath)
$shortcut.TargetPath = $wscriptExe
$shortcut.Arguments = "//B //Nologo `"$manageVbs`""
$shortcut.WorkingDirectory = $projectDir
if (Test-Path -LiteralPath $iconFile) {
    $shortcut.IconLocation = "$iconFile,0"
}
$shortcut.Description = 'GPlayer Pro Max V7.0 电脑视频共享与 AI 字幕服务（静默启动）'
$shortcut.Save()

# Register clean, zero-flash silent logon Scheduled Task (starts both 8787 PC Server + 8788 AI Subtitle Worker)
$action = New-ScheduledTaskAction -Execute $wscriptExe -Argument "//B //Nologo `"$silentVbs`"" -WorkingDirectory $projectDir
$trigger = New-ScheduledTaskTrigger -AtLogOn -User "$env:USERDOMAIN\$env:USERNAME"
$principal = New-ScheduledTaskPrincipal -UserId "$env:USERDOMAIN\$env:USERNAME" -LogonType Interactive -RunLevel Limited
$settings = New-ScheduledTaskSettingsSet `
    -AllowStartIfOnBatteries `
    -DontStopIfGoingOnBatteries `
    -ExecutionTimeLimit ([TimeSpan]::Zero) `
    -RestartCount 3 `
    -RestartInterval (New-TimeSpan -Minutes 1) `
    -MultipleInstances IgnoreNew

Register-ScheduledTask `
    -TaskName $taskName `
    -Action $action `
    -Trigger $trigger `
    -Principal $principal `
    -Settings $settings `
    -Description 'GPlayer Pro Max V7.0 电脑视频共享服务 + 桌面 AI 字幕加速引擎（开机静默自启动）' `
    -Force | Out-Null

Write-Host "Desktop shortcut updated: $shortcutPath"
Write-Host "Silent logon startup task registered: $taskName"
