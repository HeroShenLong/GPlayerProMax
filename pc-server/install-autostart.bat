@echo off
setlocal
chcp 65001 >nul
cd /d "%~dp0.."
set "PS_EXE=%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe"
if not exist "%PS_EXE%" (
    echo [ERROR] Windows PowerShell not found.
    pause
    exit /b 1
)
"%PS_EXE%" -NoProfile -ExecutionPolicy Bypass -File "%~dp0install-autostart.ps1"
set "EXIT_CODE=%ERRORLEVEL%"
if not "%EXIT_CODE%"=="0" (
    echo [ERROR] Installation failed with code %EXIT_CODE%.
    pause
)
endlocal & exit /b %EXIT_CODE%
