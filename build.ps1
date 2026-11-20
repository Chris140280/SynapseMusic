# Synapse Music - Lokales PowerShell Build-Skript
param(
    [string]$BuildType = "Debug" # "Debug" oder "Release"
)

$ErrorActionPreference = "Continue"

Write-Host "===================================================" -ForegroundColor Cyan
Write-Host "  Synapse Music - Lokaler Build (CHFDev)          " -ForegroundColor Cyan
Write-Host "===================================================" -ForegroundColor Cyan
Write-Host ""

# 1. Android SDK Check
$sdkPaths = @(
    $env:ANDROID_HOME,
    $env:ANDROID_SDK_ROOT,
    "$env:LOCALAPPDATA\Android\Sdk",
    "C:\Android\Sdk"
) | Where-Object { -not [string]::IsNullOrEmpty($_) -and (Test-Path $_) }

if ($sdkPaths.Count -gt 0) {
    $env:ANDROID_HOME = $sdkPaths[0]
    Write-Host "[OK] Android SDK erkannt: $($env:ANDROID_HOME)" -ForegroundColor Green
} else {
    Write-Host "[WARNUNG] Kein Android SDK im System gefunden!" -ForegroundColor Yellow
    Write-Host "Empfehlung: Öffne das Projekt in Android Studio (Open -> $(Get-Location))," -ForegroundColor Gray
    Write-Host "oder installiere das Android SDK Platform 35." -ForegroundColor Gray
    Write-Host ""
}

# 2. Java Check
$javaCmd = Get-Command java -ErrorAction SilentlyContinue
if ($javaCmd) {
    Write-Host "[OK] Java verfügbar: $($javaCmd.Source)" -ForegroundColor Green
} else {
    Write-Host "[FEHLER] Kein Java gefunden. Bitte JDK 17 oder 21 installieren." -ForegroundColor Red
    exit 1
}

# 3. Gradle Wrapper JAR Check
$wrapperJar = Join-Path (Get-Location) "gradle\wrapper\gradle-wrapper.jar"
if (-not (Test-Path $wrapperJar)) {
    Write-Host "[INFO] gradle-wrapper.jar wird geladen..." -ForegroundColor Cyan
    try {
        [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
        (New-Object System.Net.WebClient).DownloadFile("https://raw.githubusercontent.com/gradle/gradle/v8.7.0/gradle/wrapper/gradle-wrapper.jar", $wrapperJar)
        Write-Host "[OK] gradle-wrapper.jar erfolgreich initialisiert." -ForegroundColor Green
    } catch {
        Write-Host "[HINWEIS] Automatischer Download nicht möglich (Offline/Sandbox)." -ForegroundColor Yellow
        Write-Host "Android Studio richtet den Gradle-Wrapper beim ersten Öffnen automatisch ein." -ForegroundColor Gray
    }
}

# 4. Build ausführen
$gradleTask = if ($BuildType -eq "Release") { "assembleRelease" } else { "assembleDebug" }
Write-Host ""
Write-Host "Führe Gradle-Task aus: $gradleTask..." -ForegroundColor Cyan

if (Test-Path ".\gradlew.bat") {
    & ".\gradlew.bat" $gradleTask
    if ($LASTEXITCODE -eq 0) {
        Write-Host ""
        Write-Host "===================================================" -ForegroundColor Green
        Write-Host "  BUILD ERFOLGREICH ABGESCHLOSSEN!                " -ForegroundColor Green
        Write-Host "  Ausgabe-Ordner: app\build\outputs\apk\          " -ForegroundColor Green
        Write-Host "===================================================" -ForegroundColor Green
    } else {
        Write-Host ""
        Write-Host "[TIPP] Öffne das Projekt in Android Studio, um fehlende SDK-Komponenten automatisch nachzuladen." -ForegroundColor Cyan
    }
} else {
    Write-Host "[FEHLER] gradlew.bat nicht gefunden." -ForegroundColor Red
}
