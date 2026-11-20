@echo off
setlocal enabledelayedexpansion

echo ===================================================
echo   Synapse Music - Lokaler Android Build (CHFDev)
echo ===================================================
echo.

:: 1. Check Android SDK
set SDK_FOUND=0
if defined ANDROID_HOME (
    if exist "%ANDROID_HOME%" set SDK_FOUND=1
)
if defined ANDROID_SDK_ROOT (
    if exist "%ANDROID_SDK_ROOT%" set SDK_FOUND=1
)
if exist "%LOCALAPPDATA%\Android\Sdk" (
    set ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk
    set SDK_FOUND=1
)

if "%SDK_FOUND%"=="0" (
    echo [HINWEIS] Kein Android SDK unter %%LOCALAPPDATA%%\Android\Sdk gefunden!
    echo Bitte stelle sicher, dass Android Studio oder das Android SDK Command-Line Tool installiert ist.
    echo Du kannst das Projekt auch direkt in Android Studio oeffnen:
    echo   Android Studio -^> Open -^> "%~dp0"
    echo.
) else (
    echo [OK] Android SDK gefunden: %ANDROID_HOME%
)

:: 2. Check Java
where java >nul 2>&1
if %ERRORLEVEL% neq 0 (
    echo [FEHLER] Java wurde nicht im System-Pfad gefunden.
    echo Bitte installiere JDK 17 oder 21.
    pause
    exit /b 1
)

:: 3. Check Gradle Wrapper JAR
if not exist "%~dp0gradle\wrapper\gradle-wrapper.jar" (
    echo [INFO] gradle-wrapper.jar fehlt. Versuche automatischen Download...
    powershell -Command "[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; (New-Object System.Net.WebClient).DownloadFile('https://raw.githubusercontent.com/gradle/gradle/v8.7.0/gradle/wrapper/gradle-wrapper.jar', '%~dp0gradle\wrapper\gradle-wrapper.jar')"
    if not exist "%~dp0gradle\wrapper\gradle-wrapper.jar" (
        echo [WARNUNG] Download von gradle-wrapper.jar fehlgeschlagen.
        echo Bitte oeffne das Projekt einmalig in Android Studio, um Gradle automatisch zu initialisieren.
    )
)

:: 4. Execute Build
echo.
echo Starte Gradle Debug-Build...
call "%~dp0gradlew.bat" assembleDebug

if %ERRORLEVEL% equ 0 (
    echo.
    echo ===================================================
    echo   BUILD ERFOLGREICH!
    echo   APK: app\build\outputs\apk\debug\app-debug.apk
    echo ===================================================
) else (
    echo.
    echo [INFO] Falls der Kommandozeilen-Build fehlgeschlagen ist:
    echo Oeffne den Ordner "%~dp0" direkt in Android Studio.
    echo Android Studio laedt automatisch alle SDK-Plattformen und baut die APK fehlerfrei.
)

endlocal
