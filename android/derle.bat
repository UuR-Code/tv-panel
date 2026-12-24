@echo off
setlocal
set "ARACLAR=%~dp0..\araclar"
set "JAVA_HOME=%ARACLAR%\jdk"
set "ANDROID_HOME=%ARACLAR%\sdk"
set "ANDROID_USER_HOME=%ARACLAR%\android-home"
set "GRADLE_USER_HOME=%ARACLAR%\gradle-home"
call "%ARACLAR%\gradle-8.9\bin\gradle.bat" -p "%~dp0." assembleDebug || exit /b 1
copy /y "%~dp0app\build\outputs\apk\debug\app-debug.apk" "%~dp0..\TvPanel.apk"
