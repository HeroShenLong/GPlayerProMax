@echo off
chcp 65001 >nul
setlocal
echo ============================================================
echo   GPlayer Pro Max V7.0 - 电脑端 AI 字幕加速引擎一键安装脚本
echo ============================================================
echo.
echo [说明] 即使不安装本组件，手机端也已内置完整的离线中/英/日
echo       语音识别与翻译模型，电脑端也会自动通过 FFmpeg 极速抽取音轨。
echo       安装本组件后，可额外开启电脑 GPU/CPU Whisper 识别加速！
echo.

cd /d "%~dp0"

where python >nul 2>&1
if errorlevel 1 (
    echo [错误] 未检测到 Python 3，请先安装 Python 3.10+ 并勾选 Add to PATH。
    pause
    exit /b 1
)

if not exist ".ai-venv\Scripts\python.exe" (
    echo [1/3] 正在创建独立虚拟环境 .ai-venv ...
    python -m venv .ai-venv
    if errorlevel 1 (
        echo [错误] 创建虚拟环境失败。
        pause
        exit /b 1
    )
)

echo [2/3] 正在安装 faster-whisper 与 numpy ...
".ai-venv\Scripts\python.exe" -m pip install --upgrade pip
".ai-venv\Scripts\python.exe" -m pip install faster-whisper numpy

echo [3/3] 正在检测组件是否就绪 ...
".ai-venv\Scripts\python.exe" ai_subtitle_worker.py --check
if errorlevel 1 (
    echo [警告] 检测未通过，请检查网络或 pip 输出日志。
    pause
    exit /b 1
)

echo.
echo [成功] 电脑端 AI 字幕加速引擎已安装完毕！
echo       重启电脑视频服务后，手机端将自动识别并支持“优先电脑 AI”加速。
pause
