param(
    [switch]$OpenManagementPage
)

$ErrorActionPreference = 'Stop'
$projectDir = Split-Path -Parent $PSScriptRoot
$pcServerDir = $PSScriptRoot
$serverPort = 8787
$aiWorkerPort = 8788
$llmPort = 8789
$expectedVersion = '7.3.0'
$expectedAiModel = 'large-v3-turbo'
$runBat = Join-Path $pcServerDir 'run-server.bat'
$aiWorkerScript = Join-Path $pcServerDir 'ai_subtitle_worker.py'
$aiVenvPythonW = Join-Path $pcServerDir '.ai-venv\Scripts\pythonw.exe'
$aiVenvPython = Join-Path $pcServerDir '.ai-venv\Scripts\python.exe'
$llamaServerExe = Join-Path $pcServerDir '.ai-llm\llama-server.exe'
$llamaModel7B = Join-Path $pcServerDir '.ai-models\qwen2.5-7b-instruct-q4_k_m-00001-of-00002.gguf'
$llamaModel3B = Join-Path $pcServerDir '.ai-models\qwen2.5-3b-instruct-q4_k_m.gguf'
$llamaModelPath = if (Test-Path -LiteralPath $llamaModel7B) { $llamaModel7B } else { $llamaModel3B }
$localAppData = [Environment]::GetFolderPath('LocalApplicationData')
if ([string]::IsNullOrWhiteSpace($localAppData)) {
    $localAppData = Join-Path $env:USERPROFILE 'AppData\Local'
}
$logDir = Join-Path $localAppData 'GPlayerProMax\logs'
New-Item -ItemType Directory -Path $logDir -Force | Out-Null
$stamp = Get-Date -Format 'yyyyMMdd-HHmmss-fff'
$launcherLog = Join-Path $logDir "launcher-$stamp.log"
$stdoutLog = Join-Path $logDir "server-$stamp.stdout.log"
$stderrLog = Join-Path $logDir "server-$stamp.stderr.log"

function Write-LauncherLog([string]$Message) {
    $line = "$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss.fff') $Message"
    Add-Content -LiteralPath $launcherLog -Value $line -Encoding UTF8
}

function Show-LauncherError([string]$Message) {
    Write-LauncherLog "ERROR: $Message"
    if (-not $OpenManagementPage) { return }
    try {
        Add-Type -AssemblyName System.Windows.Forms
        [System.Windows.Forms.MessageBox]::Show(
            $Message,
            'GPlayer Pro Max 电脑视频服务',
            [System.Windows.Forms.MessageBoxButtons]::OK,
            [System.Windows.Forms.MessageBoxIcon]::Error
        ) | Out-Null
    } catch {
        Write-LauncherLog "Could not show Windows dialog: $($_.Exception.Message)"
    }
}

function Get-ServerHealth {
    try {
        return Invoke-RestMethod -Uri "http://127.0.0.1:$serverPort/health" -Method Get -TimeoutSec 2
    } catch {
        return $null
    }
}

function Get-AiWorkerHealth {
    try {
        return Invoke-RestMethod -Uri "http://127.0.0.1:$aiWorkerPort/health" -Method Get -TimeoutSec 2
    } catch {
        return $null
    }
}

function Stop-LegacyAlwaysResidentGpuDaemons {
    # In V7.3.1+ on-demand GPU mode, port 8788 is a 0-VRAM supervisor that spawns/reaps
    # 8789 (llama-server) and 8790 (whisper GPU) automatically when videos actually play.
    foreach ($pPort in @($llmPort, 8790)) {
        try {
            $pids = @(Get-NetTCPConnection -LocalPort $pPort -State Listen -ErrorAction SilentlyContinue | Select-Object -ExpandProperty OwningProcess -Unique)
            foreach ($p in $pids) { Stop-Process -Id ([int]$p) -Force -ErrorAction SilentlyContinue }
        } catch {}
    }
}

function Ensure-AiWorkerDaemonStarted {
    if (-not (Test-Path -LiteralPath $aiWorkerScript)) { return }
    $pyExe = if (Test-Path -LiteralPath $aiVenvPythonW) { $aiVenvPythonW }
             elseif (Test-Path -LiteralPath $aiVenvPython) { $aiVenvPython }
             else { $null }
    if (-not $pyExe) {
        Write-LauncherLog "AI subtitle worker venv not installed yet; skipping 8788 supervisor."
        return
    }
    $aiHealth = Get-AiWorkerHealth
    $isOnDemandSupervisor = $aiHealth -and $aiHealth.ok -and ($aiHealth.mode -eq 'on-demand-gpu') -and ($aiHealth.model -eq $expectedAiModel)
    if ($isOnDemandSupervisor) {
        Write-LauncherLog "AI zero-VRAM on-demand supervisor already healthy on port $aiWorkerPort (state=$($aiHealth.state), idleSec=$($aiHealth.idleUnloadSec))."
        return
    }
    if ($aiHealth -and $aiHealth.ok) {
        Write-LauncherLog "Upgrading AI subtitle daemon on port $aiWorkerPort to zero-VRAM on-demand GPU supervisor..."
        try {
            $oldAiPids = @(Get-NetTCPConnection -LocalPort $aiWorkerPort -State Listen -ErrorAction SilentlyContinue | Select-Object -ExpandProperty OwningProcess -Unique)
            foreach ($p in $oldAiPids) { Stop-Process -Id ([int]$p) -Force -ErrorAction SilentlyContinue }
            Stop-LegacyAlwaysResidentGpuDaemons
            Start-Sleep -Milliseconds 500
        } catch {}
    } else {
        Stop-LegacyAlwaysResidentGpuDaemons
    }
    try {
        Write-LauncherLog "Starting silent zero-VRAM on-demand AI supervisor on 127.0.0.1:$aiWorkerPort using $pyExe"
        Start-Process -FilePath $pyExe `
            -ArgumentList @("`"$aiWorkerScript`"", '--serve', '--host', '127.0.0.1', '--port', "$aiWorkerPort", '--idle-sec', '180') `
            -WorkingDirectory $pcServerDir `
            -WindowStyle Hidden | Out-Null
    } catch {
        Write-LauncherLog "Could not launch AI subtitle supervisor: $($_.Exception.Message)"
    }
}

function Get-PortOwnerIds {
    try {
        $connections = @(Get-NetTCPConnection -LocalPort $serverPort -State Listen -ErrorAction Stop)
        return @($connections | Select-Object -ExpandProperty OwningProcess -Unique)
    } catch {
        $lines = & netstat.exe -ano -p tcp 2>$null
        $owners = @()
        foreach ($line in $lines) {
            if ($line -match "\sTCP\s+\S+:$serverPort\s+\S+\s+LISTENING\s+(\d+)\s*$") {
                $owners += [int]$Matches[1]
            }
        }
        return @($owners | Select-Object -Unique)
    }
}

function Get-GPlayerPortProcesses {
    $owners = @(Get-PortOwnerIds)
    if ($owners.Count -eq 0) { return @() }
    $matchedProcesses = @()
    foreach ($ownerId in $owners) {
        $processInfo = Get-CimInstance Win32_Process -Filter "ProcessId = $ownerId" -ErrorAction SilentlyContinue
        if (-not $processInfo) { continue }
        $commandLine = [string]$processInfo.CommandLine
        $isGPlayerServer = $commandLine -match 'com\.gaorfan\.gplayerpromax\.pcserver\.GPlayerPcServer'
        if ($isGPlayerServer) {
            $matchedProcesses += $processInfo
        }
    }
    return @($matchedProcesses)
}

function Get-RecentServerOutput {
    $lines = @()
    foreach ($path in @($stderrLog, $stdoutLog)) {
        if (Test-Path -LiteralPath $path) {
            $lines += Get-Content -LiteralPath $path -Tail 12 -ErrorAction SilentlyContinue
        }
    }
    if ($lines.Count -eq 0) { return '服务尚未写入启动日志。' }
    return ($lines -join [Environment]::NewLine)
}

Write-LauncherLog "Launcher started. Install=$projectDir; port=$serverPort; expected=$expectedVersion; openPage=$OpenManagementPage"

# Always ensure silent zero-VRAM on-demand AI supervisor (8788) is running (spawns/reaps GPU workers on demand!)
Ensure-AiWorkerDaemonStarted

$health = Get-ServerHealth
if ($health -and $health.running -and [int]$health.port -eq $serverPort -and $health.version -eq $expectedVersion) {
    Write-LauncherLog "GPlayer server already healthy at version $($health.version)."
    if ($OpenManagementPage) { Start-Process "http://127.0.0.1:$serverPort/" | Out-Null }
    exit 0
}

$portOwners = @(Get-PortOwnerIds)
if ($portOwners.Count -gt 0) {
    $oldServerProcesses = @(Get-GPlayerPortProcesses)
    if ($oldServerProcesses.Count -eq 0) {
        $ownerText = ($portOwners -join ', ')
        $message = "端口 $serverPort 已被其他程序占用（PID: $ownerText），GPlayer 电脑视频服务无法启动。请关闭占用端口的程序后，再双击桌面快捷方式。`n`n排查日志：$launcherLog"
        Show-LauncherError $message
        exit 1
    }

    foreach ($processInfo in $oldServerProcesses) {
        Write-LauncherLog "Stopping previous GPlayer service PID $($processInfo.ProcessId) before V$expectedVersion upgrade/restart."
        Stop-Process -Id ([int]$processInfo.ProcessId) -Force -ErrorAction SilentlyContinue
    }

    $releaseDeadline = [DateTime]::UtcNow.AddSeconds(8)
    while ([DateTime]::UtcNow -lt $releaseDeadline -and @(Get-PortOwnerIds).Count -gt 0) {
        Start-Sleep -Milliseconds 250
    }
    if (@(Get-PortOwnerIds).Count -gt 0) {
        Show-LauncherError "旧版 GPlayer 服务已尝试关闭，但端口 $serverPort 仍被占用。请重启电脑后再次双击桌面快捷方式。`n`n排查日志：$launcherLog"
        exit 1
    }
}

if (-not (Test-Path -LiteralPath $runBat)) {
    Show-LauncherError "找不到服务启动文件：`n$runBat`n`n请重新安装电脑端服务。排查日志：$launcherLog"
    exit 1
}

$previousNoPause = $env:GPLAYER_NO_PAUSE
$env:GPLAYER_NO_PAUSE = '1'
try {
    $serverProcess = Start-Process -FilePath 'cmd.exe' `
        -ArgumentList @('/d', '/c', 'call', "`"$runBat`"") `
        -WorkingDirectory $projectDir `
        -WindowStyle Hidden `
        -RedirectStandardOutput $stdoutLog `
        -RedirectStandardError $stderrLog `
        -PassThru
} catch {
    Show-LauncherError "无法启动电脑视频服务：$($_.Exception.Message)`n`n排查日志：$launcherLog"
    exit 1
} finally {
    if ($null -eq $previousNoPause) { Remove-Item Env:GPLAYER_NO_PAUSE -ErrorAction SilentlyContinue }
    else { $env:GPLAYER_NO_PAUSE = $previousNoPause }
}

$deadline = [DateTime]::UtcNow.AddSeconds(25)
while ([DateTime]::UtcNow -lt $deadline) {
    $health = Get-ServerHealth
    if ($health -and $health.running -and [int]$health.port -eq $serverPort -and $health.version -eq $expectedVersion) {
        Write-LauncherLog "GPlayer server healthy at version $($health.version). PID=$($serverProcess.Id)"
        if ($OpenManagementPage) { Start-Process "http://127.0.0.1:$serverPort/" | Out-Null }
        exit 0
    }
    $serverProcess.Refresh()
    if ($serverProcess.HasExited) { break }
    Start-Sleep -Milliseconds 500
}

$output = Get-RecentServerOutput
$message = "电脑视频服务没有成功启动，或启动后未能响应健康检查。请确认 Windows 防火墙允许专用网络访问；如果问题仍在，请把下面日志发给开发者。`n`n启动日志：$launcherLog`n服务标准输出：$stdoutLog`n服务错误输出：$stderrLog`n`n最近输出：`n$output"
Show-LauncherError $message
exit 1
