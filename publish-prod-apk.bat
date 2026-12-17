@echo off
setlocal
cd /d "%~dp0"

echo [1/2] Membangun APK Production (assembleProdRelease)...
call .\gradlew.bat :app:assembleProdRelease
if errorlevel 1 (
    echo.
    echo [GAGAL] Build APK production gagal.
    pause
    exit /b 1
)

set "SRC_APK=%~dp0app\build\outputs\apk\prod\release\app-prod-release.apk"
set "DST_APK=D:\dev\py\5.2\Antigravity\notes-landing\static\downloads\alvnote-android.apk"

if not exist "%SRC_APK%" (
    echo.
    echo [GAGAL] File APK tidak ditemukan: "%SRC_APK%"
    pause
    exit /b 1
)

echo.
echo [2/2] Menyalin APK ke notes-landing\static\downloads\alvnote-android.apk...
copy /Y "%SRC_APK%" "%DST_APK%"
if errorlevel 1 (
    echo.
    echo [GAGAL] Gagal menyalin file APK.
    pause
    exit /b 1
)

echo.
echo [SELESAI] APK production siap di: "%DST_APK%"
echo Langkah selanjutnya: commit dan push di folder notes-landing.
pause

