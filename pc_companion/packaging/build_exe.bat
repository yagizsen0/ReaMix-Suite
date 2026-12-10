@echo off
setlocal EnableDelayedExpansion

echo ========================================================
echo   ReaMix PC Companion - PyInstaller Standalone Build
echo ========================================================

cd /d "%~dp0\.."

where python >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Python 3.10+ not found on PATH.
    exit /b 1
)

if exist "..\reaper_script\ReaMix_Bridge.lua" (
    if not exist "assets" mkdir "assets"
    copy /Y "..\reaper_script\ReaMix_Bridge.lua" "assets\ReaMix_Bridge.lua" >nul
    echo [OK] Synced latest ReaMix_Bridge.lua into pc_companion\assets\
)

if not exist "assets\ReaMix_Bridge.lua" (
    echo [ERROR] Missing assets\ReaMix_Bridge.lua
    exit /b 1
)

echo [INFO] Installing/verifying Python dependencies...
python -m pip install -r requirements.txt --quiet
if errorlevel 1 (
    echo [ERROR] pip install failed.
    exit /b 1
)

set "ADB_ARG="
if exist "adb\adb.exe" (
    echo [OK] Found optional bundled adb\ directory - including in executable.
    set "ADB_ARG=--add-data adb;adb"
) else (
    echo [INFO] No optional adb\ folder found - users can install ADB in one click inside the app.
)

echo [INFO] Running PyInstaller...
python -m PyInstaller ^
    --noconfirm ^
    --clean ^
    --onefile ^
    --windowed ^
    --name ReaMix_Companion ^
    --icon="assets\reamix_logo.ico" ^
    --add-data "assets\ReaMix_Bridge.lua;assets" ^
    --add-data "assets\reamix_logo.ico;assets" ^
    --add-data "assets\reamix_logo.png;assets" ^
    --add-data "assets\reamix_tray.png;assets" ^
    %ADB_ARG% ^
    --hidden-import PyQt6.QtNetwork ^
    main.py

if errorlevel 1 (
    echo [ERROR] PyInstaller build failed.
    exit /b 1
)

echo.
echo [SUCCESS] Standalone executable built:
echo   %CD%\dist\ReaMix_Companion.exe
echo.
endlocal
