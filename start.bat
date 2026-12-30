@echo off
setlocal enabledelayedexpansion
set "SCRIPT_ARG=%~1"
set "ROOT_DIR=%~dp0"
set "DRV=%ROOT_DIR:~0,1%"
for %%L in (A B C D E F G H I J K L M N O P Q R S T U V W X Y Z) do if /I "!DRV!"=="%%L" set "ROOT_DIR=%%L!ROOT_DIR:~1!"
cd /d "!ROOT_DIR!"

echo.
echo ============================================================================
echo   LexPunch SaaS Platform - Docker Launcher (LexionTech Solution)
echo   Smart Attendance. Verified Presence.
echo ============================================================================
echo.

REM 1. Handle subcommands: stop | logs | status | reset | mobile
if /I "%~1"=="mobile" goto cmd_mobile
if /I "%~1"=="stop" goto cmd_stop
if /I "%~1"=="logs" goto cmd_logs
if /I "%~1"=="status" goto cmd_status
if /I "%~1"=="reset" goto cmd_reset
goto check_docker_cli

:cmd_mobile
if exist "%LOCALAPPDATA%\nvm\v22.16.0\node.exe" set "PATH=%LOCALAPPDATA%\nvm\v22.16.0;%PATH%"
cd /d "%~dp0mobile-app"
echo [LexPunch] Starting Expo Go Metro server on port 8082 ^(LAN + clean cache^)...
call npx expo start --go --host lan --port 8082 --clear
exit /b %ERRORLEVEL%

:cmd_stop
echo [LexPunch] Stopping all Docker containers...
docker compose down
exit /b %ERRORLEVEL%

:cmd_logs
docker compose logs -f --tail=100
exit /b %ERRORLEVEL%

:cmd_status
docker compose ps
exit /b %ERRORLEVEL%

:cmd_reset
echo [LexPunch] Stopping containers and removing volumes...
docker compose down -v
exit /b %ERRORLEVEL%

:check_docker_cli
REM 2. Ensure Docker CLI is installed
where docker >nul 2>&1
if not errorlevel 1 goto check_docker_daemon
echo [ERROR] Docker CLI not found in PATH. Please install Docker Desktop.
if "%SCRIPT_ARG%"=="" pause
exit /b 1

:check_docker_daemon
REM 3. Ensure Docker Desktop daemon is running (auto-launch if stopped)
docker info >nul 2>&1
if not errorlevel 1 goto docker_ready

echo [LexPunch] Docker daemon is not running. Launching Docker Desktop...
if not exist "C:\Program Files\Docker\Docker\Docker Desktop.exe" (
    echo [ERROR] Could not find Docker Desktop.exe. Start Docker Desktop manually and re-run start.bat.
    if "%SCRIPT_ARG%"=="" pause
    exit /b 1
)
start "" "C:\Program Files\Docker\Docker\Docker Desktop.exe"
echo [LexPunch] Waiting for Docker engine to become ready...
set /a retries=0

:wait_docker
timeout /t 3 /nobreak >nul
docker info >nul 2>&1
if not errorlevel 1 goto docker_ready
set /a retries+=1
if !retries! geq 40 (
    echo [ERROR] Timed out waiting for Docker Desktop to start.
    if "%SCRIPT_ARG%"=="" pause
    exit /b 1
)
goto wait_docker

:docker_ready
echo [OK] Docker engine is running.

REM 4. Bootstrap .env from .env.example on first run
if not exist ".env" (
    if exist ".env.example" (
        copy /Y ".env.example" ".env" >nul
        echo [OK] Created .env from .env.example. Customize secrets/keys in .env anytime.
    ) else (
        echo [WARN] .env and .env.example not found; using compose defaults.
    )
)

REM 5. Detect external port conflicts if LexPunch containers are not already holding them
call :resolve_ports

REM 6. Rebuild changed services and start full package
set "COMPOSE_FLAGS=--build --remove-orphans"
if /I not "%~1"=="rebuild" goto run_compose_up
echo [LexPunch] Running full clean no-cache build...
docker compose build --no-cache
if errorlevel 1 (
    echo [ERROR] Clean build failed.
    pause
    exit /b 1
)
set "COMPOSE_FLAGS=--remove-orphans"

:run_compose_up
echo.
echo [LexPunch] Building and starting PostgreSQL, Redis, Face Service, Backend, Admin Dashboard, and Nginx...
docker compose up -d %COMPOSE_FLAGS%
if not errorlevel 1 goto show_summary

echo [LexPunch] Retrying after cleaning stale container references...
docker compose down --remove-orphans
call :resolve_ports
docker compose up -d %COMPOSE_FLAGS%
if errorlevel 1 (
    echo.
    echo [ERROR] Failed to start LexPunch stack. Check output above.
    if "%SCRIPT_ARG%"=="" pause
    exit /b 1
)

:show_summary
echo.
echo [LexPunch] Container status:
docker compose ps

set "NGINX_URL=http://localhost/lexpunch"
if not "%NGINX_HTTP_PORT%"=="80" set "NGINX_URL=http://localhost:%NGINX_HTTP_PORT%/lexpunch"

echo.
echo ============================================================================
echo   LexPunch Stack Started.
echo ----------------------------------------------------------------------------
echo   Admin Web Dashboard : http://localhost:%ADMIN_EXTERNAL_PORT%/lexpunch  ^(or via Nginx: %NGINX_URL%^)
echo   Backend REST API    : http://localhost:8081/api/v1
echo   Swagger API Docs    : http://localhost:8081/swagger-ui.html
echo   Face Service Health : http://localhost:8000/health
echo   PostgreSQL ^(Docker^) : localhost:5434
echo   Redis ^(Docker^)      : localhost:6379
echo ----------------------------------------------------------------------------
echo   Useful commands:
echo     start.bat           - Rebuild updated code and restart stack
echo     start.bat rebuild   - Force clean no-cache rebuild of all images
echo     start.bat logs      - Follow live logs across all services
echo     start.bat status    - Show container status
echo     start.bat mobile    - Start Expo Go mobile QR server on port 8082
echo     start.bat stop      - Stop all containers ^(or run stop.bat^)
echo ============================================================================
echo.
exit /b 0

:resolve_ports
set "CURRENT_ADMIN_PORT="
for /f "tokens=2 delims=:" %%p in ('docker compose port admin-dashboard 80 2^>nul') do set "CURRENT_ADMIN_PORT=%%p"
if defined CURRENT_ADMIN_PORT (
    set "ADMIN_EXTERNAL_PORT=%CURRENT_ADMIN_PORT%"
) else (
    if not defined ADMIN_EXTERNAL_PORT set "ADMIN_EXTERNAL_PORT=5173"
    call :pick_free_port ADMIN_EXTERNAL_PORT 5173 5174 5175 5176
)

set "CURRENT_NGINX_PORT="
for /f "tokens=2 delims=:" %%p in ('docker compose port nginx 80 2^>nul') do set "CURRENT_NGINX_PORT=%%p"
if defined CURRENT_NGINX_PORT (
    set "NGINX_HTTP_PORT=%CURRENT_NGINX_PORT%"
) else (
    if not defined NGINX_HTTP_PORT set "NGINX_HTTP_PORT=80"
    call :pick_free_port NGINX_HTTP_PORT 80 8088 8089 8090
)
goto :eof

:pick_free_port
set "VAR_NAME=%~1"
shift
:port_loop
if "%~1"=="" goto :eof
netstat -ano | findstr /R /C:":%~1 .*LISTENING" >nul 2>&1
if errorlevel 1 (
    set "%VAR_NAME%=%~1"
    goto :eof
)
echo [WARN] Port %~1 is already in use by another process; trying next port...
shift
goto port_loop
