param(
    [string]$OutputDirectory = (Join-Path $env:USERPROFILE 'Downloads')
)

$ErrorActionPreference = 'Stop'
$projectDir = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$pcServerDir = $PSScriptRoot
$distDir = Join-Path $pcServerDir 'build\install\pc-server'
$installerScript = Join-Path $pcServerDir 'GPlayerProMax-PC-Server.iss'
$version = '3.0.4'

$jdkCandidates = @(
    $env:JAVA_HOME,
    (Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'),
    (Join-Path $env:LOCALAPPDATA 'Programs\Android Studio\jbr')
) | Where-Object { -not [string]::IsNullOrWhiteSpace($_) }
$jdkHome = $jdkCandidates | Where-Object {
    (Test-Path -LiteralPath (Join-Path $_ 'bin\java.exe'))
} | Select-Object -First 1
if (-not $jdkHome) {
    throw '需要 Android Studio 自带的 Java 运行环境，或设置 JAVA_HOME 指向可运行的 JDK/JRE。'
}
$env:JAVA_HOME = $jdkHome

$compilerCandidates = @(
    (Join-Path ${env:ProgramFiles(x86)} 'Inno Setup 6\ISCC.exe'),
    (Join-Path $env:ProgramFiles 'Inno Setup 6\ISCC.exe')
)
$iscc = $compilerCandidates | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
if (-not $iscc) {
    throw '未找到 Inno Setup 6 的 ISCC.exe，无法生成 Windows 安装程序。'
}

if (-not (Test-Path -LiteralPath $installerScript)) {
    throw "安装脚本不存在：$installerScript"
}
if (-not (Test-Path -LiteralPath (Join-Path $pcServerDir 'tools\ffmpeg.exe'))) {
    throw '缺少 pc-server\tools\ffmpeg.exe，安装包将无法转码 H.265 等视频。'
}

& (Join-Path $projectDir 'gradlew.bat') ':pc-server:installDist' '--no-daemon'
if ($LASTEXITCODE -ne 0) { throw '电脑端服务构建失败。' }
if (-not (Test-Path -LiteralPath (Join-Path $distDir 'bin\pc-server.bat'))) {
    throw "电脑端运行文件未生成：$distDir"
}

$outputFullPath = [System.IO.Path]::GetFullPath($OutputDirectory)
New-Item -ItemType Directory -Path $outputFullPath -Force | Out-Null
$stageName = 'GPlayerProMax-PC-Server-' + [Guid]::NewGuid().ToString('N')
$stageRoot = Join-Path ([System.IO.Path]::GetTempPath()) $stageName
$stagePcServer = Join-Path $stageRoot 'pc-server'
$stageRuntime = Join-Path $stageRoot 'runtime'

try {
    New-Item -ItemType Directory -Path $stagePcServer -Force | Out-Null
    Copy-Item -Path (Join-Path $distDir '*') -Destination $stagePcServer -Recurse -Force
    New-Item -ItemType Directory -Path (Join-Path $stagePcServer 'tools') -Force | Out-Null
    Copy-Item -LiteralPath (Join-Path $pcServerDir 'tools\ffmpeg.exe') -Destination (Join-Path $stagePcServer 'tools\ffmpeg.exe') -Force
    Copy-Item -LiteralPath (Join-Path $pcServerDir 'gplayer-server.ico') -Destination (Join-Path $stagePcServer 'gplayer-server.ico') -Force
    Copy-Item -LiteralPath (Join-Path $pcServerDir 'run-server.bat') -Destination (Join-Path $stagePcServer 'run-server.bat') -Force
    Copy-Item -LiteralPath (Join-Path $pcServerDir 'launch-server.ps1') -Destination (Join-Path $stagePcServer 'launch-server.ps1') -Force
    Copy-Item -LiteralPath (Join-Path $pcServerDir 'uninstall-autostart.ps1') -Destination (Join-Path $stagePcServer 'uninstall-autostart.ps1') -Force
    Copy-Item -LiteralPath (Join-Path $pcServerDir 'README-PC-Server.txt') -Destination (Join-Path $stageRoot 'README-PC-Server.txt') -Force

    # Android Studio's JBR is already compact (~90 MB here) and includes every service
    # module used by FFmpeg thumbnailing/JCodec. Copy it intact because some JBR builds omit
    # the jmods directory required by jlink.
    New-Item -ItemType Directory -Path $stageRuntime -Force | Out-Null
    Copy-Item -Path (Join-Path $jdkHome '*') -Destination $stageRuntime -Recurse -Force
    if (-not (Test-Path -LiteralPath (Join-Path $stageRuntime 'bin\java.exe'))) {
        throw 'Java 运行环境没有生成 java.exe。'
    }

    & $iscc "/DSourceRoot=$stageRoot" "/DOutputDir=$outputFullPath" $installerScript
    if ($LASTEXITCODE -ne 0) { throw 'Inno Setup 编译安装包失败。' }

    $installerPath = Join-Path $outputFullPath "GPlayerProMax_PC_Server_v${version}_Setup.exe"
    if (-not (Test-Path -LiteralPath $installerPath)) { throw "安装包没有生成：$installerPath" }
    $installer = Get-Item -LiteralPath $installerPath
    $sha256 = (Get-FileHash -LiteralPath $installerPath -Algorithm SHA256).Hash
    Write-Host "安装包：$($installer.FullName)"
    Write-Host "大小：$([Math]::Round($installer.Length / 1MB, 1)) MB"
    Write-Host "SHA256：$sha256"
} finally {
    $tempRoot = [System.IO.Path]::GetFullPath([System.IO.Path]::GetTempPath()).TrimEnd('\') + '\'
    $stageFullPath = [System.IO.Path]::GetFullPath($stageRoot)
    if ($stageFullPath.StartsWith($tempRoot, [System.StringComparison]::OrdinalIgnoreCase) -and
        (Split-Path -Leaf $stageFullPath).StartsWith('GPlayerProMax-PC-Server-', [System.StringComparison]::Ordinal)) {
        Remove-Item -LiteralPath $stageFullPath -Recurse -Force -ErrorAction SilentlyContinue
    }
}
