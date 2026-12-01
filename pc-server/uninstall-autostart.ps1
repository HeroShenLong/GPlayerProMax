$taskName = 'GPlayer Pro Max PC Video Server'
$shortcutName = 'GPlayer Pro Max - PC Video.lnk'
$desktop = [Environment]::GetFolderPath('Desktop')
$shortcutPath = Join-Path $desktop $shortcutName

Unregister-ScheduledTask -TaskName $taskName -Confirm:$false -ErrorAction SilentlyContinue
if (Test-Path -LiteralPath $shortcutPath) {
    Remove-Item -LiteralPath $shortcutPath -Force
}

Write-Host 'Logon startup task and desktop shortcut removed. The running server was not stopped.'
