@echo off
setlocal enabledelayedexpansion

set "PORT=%~1"
if "%PORT%"=="" set "PORT=8080"

echo ========================================================
echo   ReaMix Remote - USB Low-Latency Mode (ADB Reverse)
echo ========================================================
echo.

where adb >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Android Platform-Tools ^(adb^) was not found in PATH.
    echo.
    echo Download Android SDK Platform-Tools from:
    echo   https://developer.android.com/tools/releases/platform-tools
    echo.
    echo Extract the zip, add the platform-tools folder to your PATH
    echo ^(or place adb.exe in this folder^), and re-run this script.
    echo.
    pause
    exit /b 1
)

echo Checking connected Android USB devices...
adb devices > "%TEMP%\reamix_adb_devices.txt"
findstr /R /C:"	device$" "%TEMP%\reamix_adb_devices.txt" >nul 2>&1
if errorlevel 1 (
    echo.
    echo [ERROR] No authorized Android device detected over USB.
    echo.
    echo Please verify:
    echo   1. USB cable is connected ^(data-capable cable^).
    echo   2. USB Debugging is enabled in Developer Options on Android.
    echo   3. You tapped "Allow" on the USB Debugging prompt on your device.
    echo.
    type "%TEMP%\reamix_adb_devices.txt"
    del "%TEMP%\reamix_adb_devices.txt" >nul 2>&1
    pause
    exit /b 1
)
del "%TEMP%\reamix_adb_devices.txt" >nul 2>&1

echo Creating USB reverse tunnel for REAPER WebRC port %PORT%...
adb reverse tcp:%PORT% tcp:%PORT%
if errorlevel 1 (
    echo [ERROR] Failed to establish adb reverse tunnel on port %PORT%.
    pause
    exit /b 1
)

echo.
echo Active USB reverse tunnels:
adb reverse --list
echo.
color 0A
echo [SUCCESS] ReaMix USB tunnel is active on tcp:%PORT% ^<--^> 127.0.0.1:%PORT%!
echo.
echo Open ReaMix Remote on your Android device, switch Connection Mode to:
echo   USB ^(ADB Reverse^)  on Port %PORT%
echo.
pause
exit /b 0
