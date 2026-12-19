@echo off
cd /d "%~dp0"
echo [LexPunch] Stopping Docker stack...
docker compose down
if errorlevel 1 exit /b %ERRORLEVEL%
echo [OK] All LexPunch containers stopped.
exit /b 0
