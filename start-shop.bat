@echo off
setlocal
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0start-shop.ps1"
set "SHOP_LAUNCH_EXIT=%ERRORLEVEL%"
if not "%SHOP_LAUNCH_EXIT%"=="0" pause
exit /b %SHOP_LAUNCH_EXIT%
