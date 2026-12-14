@echo off
rem Pasang Google OAuth Client ID di Windows (tanpa Git Bash).
rem
rem Cara pakai:
rem   - Tarik-dan-lepas file google-services.json ke file ini, ATAU
rem   - set-google.cmd "C:\path\google-services.json"
rem   - set-google.cmd 1234567890-abc.apps.googleusercontent.com
setlocal
set "HERE=%~dp0"
set "BACKEND=%HERE%..\..\backend(laravel)\nutridiet-admin"

if "%~1"=="" (
  echo.
  echo   Pasang Google Client ID untuk NutriDiet
  echo   ---------------------------------------
  echo   Tarik file google-services.json ke atas file ini,
  echo   atau jalankan: set-google.cmd "path\google-services.json"
  echo                 set-google.cmd 1234567890-abc.apps.googleusercontent.com
  echo.
  pause
  exit /b 1
)

powershell -NoProfile -ExecutionPolicy Bypass -File "%HERE%set-google.ps1" -Source "%~1" -Backend "%BACKEND%"
echo.
pause
