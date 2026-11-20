# Setup Android SDK + JDK 17 and build SynapseMusic APK
$ErrorActionPreference = "Stop"

$rootDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$toolsDir = Join-Path $rootDir ".tools"
$jdkDir = Join-Path $toolsDir "jdk17"
$sdkDir = Join-Path $toolsDir "android-sdk"

if (-not (Test-Path $toolsDir)) { New-Item -ItemType Directory -Path $toolsDir | Out-Null }

Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host "  Synapse Music - Automatischer Lokaler APK Build        " -ForegroundColor Cyan
Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host ""

# 1. Download & Extract Portable JDK 17 if not present
if (-not (Test-Path (Join-Path $jdkDir "bin\java.exe"))) {
    Write-Host "[1/4] Lade OpenJDK 17 (benoetigt fuer Android Gradle Plugin)..." -ForegroundColor Yellow
    $jdkZip = Join-Path $toolsDir "jdk17.zip"
    $jdkUrl = "https://github.com/adoptium/temurin17-binaries/releases/download/jdk-17.0.12%2B7/OpenJDK17U-jdk_x64_windows_hotspot_17.0.12_7.zip"
    [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
    (New-Object System.Net.WebClient).DownloadFile($jdkUrl, $jdkZip)
    
    Write-Host "      Entpacke JDK 17..." -ForegroundColor Gray
    Expand-Archive -Path $jdkZip -DestinationPath $toolsDir -Force
    Remove-Item $jdkZip -Force
    $extractedJdk = Get-ChildItem -Path $toolsDir -Directory -Filter "jdk-17*" | Select-Object -First 1
    if ($extractedJdk) {
        Rename-Item -Path $extractedJdk.FullName -NewName "jdk17"
    }
}
Write-Host "[OK] JDK 17 bereit: $jdkDir" -ForegroundColor Green

# 2. Download & Extract Android Command-Line Tools if not present
$cmdlineToolsDir = Join-Path $sdkDir "cmdline-tools\latest\bin"
if (-not (Test-Path (Join-Path $cmdlineToolsDir "sdkmanager.bat"))) {
    Write-Host "[2/4] Lade Android SDK Command-Line Tools..." -ForegroundColor Yellow
    $cmdlineZip = Join-Path $toolsDir "commandlinetools.zip"
    $cmdlineUrl = "https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip"
    (New-Object System.Net.WebClient).DownloadFile($cmdlineUrl, $cmdlineZip)
    
    Write-Host "      Entpacke Android Command-Line Tools..." -ForegroundColor Gray
    $tempCmdline = Join-Path $toolsDir "cmdline_temp"
    Expand-Archive -Path $cmdlineZip -DestinationPath $tempCmdline -Force
    Remove-Item $cmdlineZip -Force
    
    $destLatest = Join-Path $sdkDir "cmdline-tools\latest"
    if (-not (Test-Path (Split-Path $destLatest -Parent))) {
        New-Item -ItemType Directory -Path (Split-Path $destLatest -Parent) -Force | Out-Null
    }
    Move-Item -Path (Join-Path $tempCmdline "cmdline-tools") -Destination $destLatest -Force
    Remove-Item -Path $tempCmdline -Recurse -Force -ErrorAction SilentlyContinue
}
Write-Host "[OK] Android SDK Tools bereit: $sdkDir" -ForegroundColor Green

# 3. Accept Licenses & Install Android 35 SDK + Build Tools
Write-Host "[3/4] Installiere Android Plattform 35 und Build-Tools..." -ForegroundColor Yellow
$sdkManager = Join-Path $sdkDir "cmdline-tools\latest\bin\sdkmanager.bat"
$env:JAVA_HOME = $jdkDir
$env:PATH = "$jdkDir\bin;" + $env:PATH

# Automatically accept licenses
$licensesDir = Join-Path $sdkDir "licenses"
if (-not (Test-Path $licensesDir)) { New-Item -ItemType Directory -Path $licensesDir | Out-Null }
Set-Content -Path (Join-Path $licensesDir "android-sdk-license") -Value "`n8933bad161af4178b1185d1a37fbf41ea5269c55`nd56f5187479451eabf01fb78af6dfcb131a6481e`n24333f8a63b6825ea9c5514f83c2829b004d1fee"
Set-Content -Path (Join-Path $licensesDir "android-sdk-preview-license") -Value "`n84831b9409646a918e30573bab4c9c91346d8abd"

# Install platform 35 and build-tools 35.0.0 if missing
$platform35Dir = Join-Path $sdkDir "platforms\android-35"
if (-not (Test-Path $platform35Dir)) {
    Write-Host "      Lade android-35 & build-tools;35.0.0..." -ForegroundColor Gray
    & $sdkManager --sdk_root=$sdkDir "platforms;android-35" "build-tools;35.0.0"
}
Write-Host "[OK] Android 35 SDK installiert." -ForegroundColor Green

# Update local.properties
$escapedSdkDir = $sdkDir.Replace("\", "\\").Replace(":", "\:")
Set-Content -Path (Join-Path $rootDir "local.properties") -Value "sdk.dir=$escapedSdkDir"

# 4. Run Gradle Build
Write-Host "[4/4] Kompiliere APK mit Gradle (assembleDebug)..." -ForegroundColor Yellow
Set-Location $rootDir
$env:ANDROID_HOME = $sdkDir
$env:JAVA_HOME = $jdkDir

& ".\gradlew.bat" assembleDebug --no-daemon

$apkOutput = Join-Path $rootDir "app\build\outputs\apk\debug\app-debug.apk"
if (Test-Path $apkOutput) {
    $targetApk = Join-Path $rootDir "SynapseMusic-v1.0.0-debug.apk"
    Copy-Item -Path $apkOutput -Destination $targetApk -Force
    Write-Host ""
    Write-Host "==========================================================" -ForegroundColor Green
    Write-Host "  APK ERFOLGREICH ERSTELLT!                              " -ForegroundColor Green
    Write-Host "  Datei: $targetApk" -ForegroundColor Green
    Write-Host "==========================================================" -ForegroundColor Green
} else {
    Write-Host "[FEHLER] APK konnte nicht gefunden werden unter $apkOutput" -ForegroundColor Red
}
