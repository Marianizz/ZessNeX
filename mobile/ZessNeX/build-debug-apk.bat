@echo off
cd /d "%~dp0"
where gradle >nul 2>nul
if errorlevel 1 (
  echo Gradle nu este instalat. Deschide proiectul in Android Studio sau instaleaza Gradle 8.13+.
  exit /b 2
)
if "%ANDROID_HOME%"=="" if "%ANDROID_SDK_ROOT%"=="" (
  echo ANDROID_HOME/ANDROID_SDK_ROOT nu este configurat. Instaleaza Android SDK Platform 36.
  exit /b 2
)
gradle --no-daemon --stacktrace :app:assembleDebug
if errorlevel 1 exit /b %errorlevel%
echo APK rezultat: app\build\outputs\apk\debug\app-debug.apk
