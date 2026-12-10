@echo off
setlocal enabledelayedexpansion

echo ========================================================================
echo   ReaMix Remote - Google Play Upload Keystore Generator (Windows)
echo ========================================================================
echo.

cd /d "%~dp0.."
set "REPO_ROOT=%CD%"
set "KEYSTORE_DIR=%REPO_ROOT%\keystore"
set "KEYSTORE_FILE=%KEYSTORE_DIR%\reamix-upload-key.jks"
set "PROPS_FILE=%REPO_ROOT%\keystore.properties"
set "KEY_ALIAS=reamix_upload"

rem Locate keytool on PATH, JAVA_HOME, or local android-toolchain
set "KEYTOOL_BIN="
where keytool >nul 2>nul
if %errorlevel%==0 set "KEYTOOL_BIN=keytool"
if not defined KEYTOOL_BIN if defined JAVA_HOME if exist "%JAVA_HOME%\bin\keytool.exe" set "KEYTOOL_BIN=%JAVA_HOME%\bin\keytool.exe"
if not defined KEYTOOL_BIN if exist "C:\Users\Public\android-toolchain\jdk-17\bin\keytool.exe" set "KEYTOOL_BIN=C:\Users\Public\android-toolchain\jdk-17\bin\keytool.exe"

if not defined KEYTOOL_BIN (
    echo [ERROR] Could not find keytool.exe. Install JDK 17+ or set JAVA_HOME.
    exit /b 1
)

if exist "%KEYSTORE_FILE%" (
    echo [WARNING] Keystore already exists at:
    echo   %KEYSTORE_FILE%
    echo.
    set /p OVERWRITE="Overwrite existing keystore? Only do this BEFORE your first Play Store upload! (y/N): "
    if /i not "!OVERWRITE!"=="y" (
        echo Aborted. Existing keystore was NOT modified.
        exit /b 0
    )
    del /f /q "%KEYSTORE_FILE%"
)

if not exist "%KEYSTORE_DIR%" mkdir "%KEYSTORE_DIR%"

echo Enter a strong password (minimum 6 characters) for your Google Play upload keystore.
set /p STORE_PASS="Keystore password: "
if "!STORE_PASS!"=="" (
    echo [ERROR] Password cannot be empty.
    exit /b 1
)

set /p KEY_PASS="Key password (press Enter to use same password as keystore): "
if "!KEY_PASS!"=="" set "KEY_PASS=!STORE_PASS!"

echo.
echo [INFO] Generating RSA 2048-bit upload keystore (valid 10000 days, alias %KEY_ALIAS%)...
"%KEYTOOL_BIN%" -genkeypair ^
    -v ^
    -keystore "%KEYSTORE_FILE%" ^
    -storetype JKS ^
    -keyalg RSA ^
    -keysize 2048 ^
    -validity 10000 ^
    -alias "%KEY_ALIAS%" ^
    -storepass "!STORE_PASS!" ^
    -keypass "!KEY_PASS!" ^
    -dname "CN=Biberzahi Records, OU=ReaMix Audio, O=Biberzahi Records, L=Istanbul, ST=Istanbul, C=TR"

if %errorlevel% neq 0 (
    echo [ERROR] keytool failed to generate keystore.
    exit /b 1
)

(
    echo # Local Google Play release signing credentials (GITIGNORED - NEVER COMMIT)
    echo storeFile=keystore/reamix-upload-key.jks
    echo storePassword=!STORE_PASS!
    echo keyAlias=%KEY_ALIAS%
    echo keyPassword=!KEY_PASS!
) > "%PROPS_FILE%"

echo.
echo ========================================================================
echo [SUCCESS] Release upload keystore and keystore.properties created!
echo   Keystore : %KEYSTORE_FILE%
echo   Config   : %PROPS_FILE%
echo   Alias    : %KEY_ALIAS%
echo.
echo CRITICAL BACKUP INSTRUCTIONS:
echo   1. Copy "%KEYSTORE_FILE%" and your passwords into a secure password
echo      manager or encrypted offline backup immediately.
echo   2. NEVER commit keystore.properties or *.jks to Git (already gitignored).
echo   3. Now build your signed Google Play App Bundle:
echo        gradlew.bat bundleRelease
echo ========================================================================
exit /b 0
