@echo off
setlocal
cd /d "%~dp0"
title FlayStream Minigames - Build

echo ============================================
echo   FlayStream Minigames - JAR erstellen
echo ============================================
echo.

where java >nul 2>nul
if errorlevel 1 (
  echo FEHLER: Java wurde nicht gefunden.
  echo Bitte installiere Java 21 und starte build.bat erneut.
  echo Download: https://adoptium.net/temurin/releases/?version=21
  echo.
  pause
  exit /b 1
)

for /f tokens^=2-5^ delims^=.-_^" %%a in ('java -version 2^>^&1 ^| findstr /i "version"') do set JAVA_MAJOR=%%a
if not defined JAVA_MAJOR (
  echo WARNUNG: Java-Version konnte nicht automatisch erkannt werden.
) else if %JAVA_MAJOR% LSS 21 (
  echo FEHLER: Dieses Projekt benoetigt Java 21 oder neuer.
  java -version
  echo.
  pause
  exit /b 1
)

set "GRADLE_VERSION=9.8.2"
set "GRADLE_HOME=%USERPROFILE%\.gradle\flay-gradle\gradle-%GRADLE_VERSION%"
set "GRADLE_EXE=%GRADLE_HOME%\bin\gradle.bat"

if not exist "%GRADLE_EXE%" (
  echo Gradle %GRADLE_VERSION% wird einmalig heruntergeladen...
  set "ZIP=%TEMP%\gradle-%GRADLE_VERSION%-bin.zip"
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; Invoke-WebRequest -Uri 'https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip' -OutFile $env:TEMP\gradle-%GRADLE_VERSION%-bin.zip"
  if errorlevel 1 (
    echo FEHLER: Gradle konnte nicht heruntergeladen werden. Internetverbindung pruefen.
    echo Du kannst alternativ Gradle %GRADLE_VERSION% installieren und build.bat erneut starten.
    echo.
    pause
    exit /b 1
  )
  if not exist "%USERPROFILE%\.gradle\flay-gradle" mkdir "%USERPROFILE%\.gradle\flay-gradle"
  echo Gradle wird entpackt...
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; Expand-Archive -LiteralPath $env:TEMP\gradle-%GRADLE_VERSION%-bin.zip -DestinationPath $env:USERPROFILE\.gradle\flay-gradle -Force"
  if errorlevel 1 (
    echo FEHLER: Gradle konnte nicht entpackt werden.
    pause
    exit /b 1
  )
)

echo.
echo Projekt wird gebaut. Beim ersten Mal werden Minecraft- und Fabric-Dateien geladen.
echo Das kann einige Minuten dauern.
echo.
call "%GRADLE_EXE%" --no-daemon build
if errorlevel 1 (
  echo.
  echo BUILD FEHLGESCHLAGEN. Die Fehlermeldung steht weiter oben.
  pause
  exit /b 1
)

echo.
echo ============================================
echo   FERTIG! Deine Mod-JAR liegt hier:
echo   %~dp0build\libs\
echo ============================================
echo.
start "" "%~dp0build\libs"
pause
endlocal
