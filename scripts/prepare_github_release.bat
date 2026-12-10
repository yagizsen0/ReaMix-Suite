@echo off
setlocal enabledelayedexpansion

echo ========================================================================
echo   ReaMix Suite - GitHub Release Asset Staging Script
echo ========================================================================
echo.

cd /d "%~dp0.."
set "REPO_ROOT=%CD%"
set "OUT_DIR=%REPO_ROOT%\release_assets"

if not exist "%OUT_DIR%" mkdir "%OUT_DIR%"
del /f /q "%OUT_DIR%\*" 2>nul

rem --- 1. Android APK (Prefer signed release APK, fallback to debug APK) ---
set "APK_RELEASE=%REPO_ROOT%\app\build\outputs\apk\release\app-release.apk"
set "APK_DEBUG=%REPO_ROOT%\app\build\outputs\apk\debug\app-debug.apk"

if exist "%APK_RELEASE%" (
    copy /Y "%APK_RELEASE%" "%OUT_DIR%\ReaMix_Remote.apk" >nul
    echo [OK] Staged signed Release APK  -^> release_assets\ReaMix_Remote.apk
) else if exist "%APK_DEBUG%" (
    copy /Y "%APK_DEBUG%" "%OUT_DIR%\ReaMix_Remote.apk" >nul
    echo [WARN] Signed release APK not found; fell back to Debug APK -^> release_assets\ReaMix_Remote.apk
    echo        Run "gradlew.bat assembleRelease" before public distribution!
) else (
    echo [ERROR] No Android APK found. Run "gradlew.bat assembleRelease" first.
    exit /b 1
)

rem --- 2. Windows PC Companion EXE ---
set "PC_EXE=%REPO_ROOT%\pc_companion\dist\ReaMix_Companion.exe"
if exist "%PC_EXE%" (
    copy /Y "%PC_EXE%" "%OUT_DIR%\ReaMix_Companion.exe" >nul
    echo [OK] Staged Windows Companion   -^> release_assets\ReaMix_Companion.exe
) else (
    echo [ERROR] Windows EXE not found at pc_companion\dist\ReaMix_Companion.exe.
    echo         Run "pc_companion\packaging\build_exe.bat" first.
    exit /b 1
)

rem --- 3. REAPER Companion Lua Bridge Script ---
set "BRIDGE_LUA=%REPO_ROOT%\reaper_script\ReaMix_Bridge.lua"
if exist "%BRIDGE_LUA%" (
    copy /Y "%BRIDGE_LUA%" "%OUT_DIR%\ReaMix_Bridge.lua" >nul
    echo [OK] Staged REAPER Bridge Lua   -^> release_assets\ReaMix_Bridge.lua
) else (
    echo [ERROR] Bridge script not found at reaper_script\ReaMix_Bridge.lua.
    exit /b 1
)

rem --- 4. Generate SHA256SUMS.txt using PowerShell Get-FileHash ---
echo.
echo [INFO] Computing SHA-256 checksums...
powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$out = '%OUT_DIR%'; $files = @('ReaMix_Remote.apk','ReaMix_Companion.exe','ReaMix_Bridge.lua'); $lines = foreach ($f in $files) { $h = (Get-FileHash (Join-Path $out $f) -Algorithm SHA256).Hash.ToLower(); '{0}  {1}' -f $h, $f }; Set-Content -Path (Join-Path $out 'SHA256SUMS.txt') -Value $lines -Encoding ASCII; Get-Item (Join-Path $out '*') | Select-Object Name, Length, @{N='MB';E={[math]::Round($_.Length/1MB, 2)}} | Format-Table -AutoSize"

if %errorlevel% neq 0 (
    echo [ERROR] Failed to generate SHA256SUMS.txt.
    exit /b 1
)

echo ========================================================================
echo [SUCCESS] Release assets staged in:
echo   %OUT_DIR%
echo.
echo Upload these 4 files to GitHub Release (tag v1.0.0):
echo   - ReaMix_Remote.apk
echo   - ReaMix_Companion.exe
echo   - ReaMix_Bridge.lua
echo   - SHA256SUMS.txt
echo.
echo Paste release notes from: docs\RELEASE_NOTES_v1.0.0.md
echo ========================================================================
exit /b 0
