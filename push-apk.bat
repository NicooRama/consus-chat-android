@echo off
REM Convenience launcher so you can double-click or run "push-apk.bat" from any shell.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0push-apk.ps1" %*
exit /b %ERRORLEVEL%
