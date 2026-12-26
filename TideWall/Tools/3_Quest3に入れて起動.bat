@echo off
setlocal
if not exist "%~dp0Windows\Common.ps1" (
  echo Please extract the ZIP file first, then run this file again.
  echo ZIP wo subete tenkai shite kara, mou ichido jikkou shite kudasai.
  pause
  exit /b 1
)
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0Windows\Install.ps1"
set RESULT=%ERRORLEVEL%
echo.
pause
exit /b %RESULT%
