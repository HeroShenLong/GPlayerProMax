@echo off
setlocal EnableExtensions
chcp 65001 >nul
title GPlayer PC Video Server

cd /d "%~dp0.."
set "PROJECT_DIR=%CD%"
set "SERVER_BIN=%PROJECT_DIR%\pc-server\build\install\pc-server\bin\pc-server.bat"
if not exist "%SERVER_BIN%" if exist "%PROJECT_DIR%\pc-server\bin\pc-server.bat" set "SERVER_BIN=%PROJECT_DIR%\pc-server\bin\pc-server.bat"
set "BUNDLED_JAVA_HOME=%PROJECT_DIR%\runtime"

rem The installer bundles a small runtime so a separate JDK is not required on the target PC.
if not defined JAVA_HOME if exist "%BUNDLED_JAVA_HOME%\bin\java.exe" set "JAVA_HOME=%BUNDLED_JAVA_HOME%"

rem Find the JDK bundled with Android Studio first.
if not defined JAVA_HOME if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe" set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
if not defined JAVA_HOME if exist "%LOCALAPPDATA%\Programs\Android Studio\jbr\bin\java.exe" set "JAVA_HOME=%LOCALAPPDATA%\Programs\Android Studio\jbr"

rem Do not keep an invalid JAVA_HOME from the user's environment.
if defined JAVA_HOME if not exist "%JAVA_HOME%\bin\java.exe" set "JAVA_HOME="

if not defined JAVA_HOME (
    where java >nul 2>&1
    if errorlevel 1 goto NO_JAVA
)

rem An optional local ffmpeg.exe can handle HEVC, thumbnails, transcode, and V7.0 AI subtitle audio extraction.
if not defined FFMPEG_PATH if exist "%PROJECT_DIR%\pc-server\tools\ffmpeg.exe" set "FFMPEG_PATH=%PROJECT_DIR%\pc-server\tools\ffmpeg.exe"
if not defined FFMPEG_PATH if exist "%LOCALAPPDATA%\ffmpeg-portable\bin\ffmpeg.exe" set "FFMPEG_PATH=%LOCALAPPDATA%\ffmpeg-portable\bin\ffmpeg.exe"
if not defined GPLAYER_PYTHON if exist "%PROJECT_DIR%\pc-server\.ai-venv\Scripts\python.exe" set "GPLAYER_PYTHON=%PROJECT_DIR%\pc-server\.ai-venv\Scripts\python.exe"
if not defined GPLAYER_AI_WORKER if exist "%PROJECT_DIR%\pc-server\ai_subtitle_worker.py" set "GPLAYER_AI_WORKER=%PROJECT_DIR%\pc-server\ai_subtitle_worker.py"

rem Use the already installed distribution when available, so Gradle is not needed every time.
if exist "%SERVER_BIN%" goto START_SERVER

rem Building from source needs a full JDK, while the installed distribution only needs java.exe.
if defined JAVA_HOME if not exist "%JAVA_HOME%\bin\javac.exe" set "JAVA_HOME="
if not defined JAVA_HOME (
    where javac >nul 2>&1
    if errorlevel 1 goto NO_JAVA
)

echo [INFO] First run: building the GPlayer PC server...
if not exist "%PROJECT_DIR%\gradlew.bat" goto NO_GRADLE
call "%PROJECT_DIR%\gradlew.bat" :pc-server:installDist
if errorlevel 1 goto BUILD_FAILED
if not exist "%SERVER_BIN%" goto BUILD_FAILED

:START_SERVER
echo.
echo [INFO] Starting GPlayer PC Video Server on port 8787...
echo [INFO] Keep this window open while using the phone app.
echo.
call "%SERVER_BIN%" --port 8787
set "EXIT_CODE=%ERRORLEVEL%"
echo.
if "%EXIT_CODE%"=="0" (
    echo [INFO] Server stopped.
) else (
    echo [ERROR] Server exited with code %EXIT_CODE%.
)
echo.
if not defined GPLAYER_NO_PAUSE pause
endlocal & exit /b %EXIT_CODE%

:NO_JAVA
echo [ERROR] Java JDK 17 or newer was not found.
echo Install Android Studio, or install a JDK and set JAVA_HOME to its folder.
echo Example: C:\Program Files\Android\Android Studio\jbr
goto KEEP_OPEN_ERROR

:NO_GRADLE
echo [ERROR] gradlew.bat was not found in the project root:
echo %PROJECT_DIR%
goto KEEP_OPEN_ERROR

:BUILD_FAILED
echo [ERROR] The PC server could not be built. The detailed Gradle error is above.
goto KEEP_OPEN_ERROR

:KEEP_OPEN_ERROR
echo.
if not defined GPLAYER_NO_PAUSE pause
endlocal & exit /b 1
