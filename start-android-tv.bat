@echo off
set ANDROID_HOME=D:\AndroidSdk
set ANDROID_SDK_ROOT=D:\AndroidSdk
set ANDROID_USER_HOME=D:\AndroidSdk\.android
set ANDROID_AVD_HOME=D:\AndroidSdk\.android\avd

echo Iniciando Emulador Android TV (DisplayTV_AVD)...
start "" "%ANDROID_HOME%\emulator\emulator.exe" -avd DisplayTV_AVD -gpu auto

echo Aguardando emulador iniciar para liberar http://localhost:8080 ...
"%ANDROID_HOME%\platform-tools\adb.exe" wait-for-device
timeout /t 8 /nobreak >nul
"%ANDROID_HOME%\platform-tools\adb.exe" forward tcp:8080 tcp:8080
"%ANDROID_HOME%\platform-tools\adb.exe" shell am start -n com.display.signage/.MainActivity

echo.
echo DisplayTV iniciado! Acesse o painel web em: http://localhost:8080
pause
