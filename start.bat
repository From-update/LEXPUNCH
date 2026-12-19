@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"

echo.
echo ============================================================================
echo   LexPunch SaaS Platform - Docker Launcher (LexionTech Solution)
echo   Smart Attendance. Verified Presence.
echo ============================================================================
echo.

REM 1. Handle subcommands: stop | logs | status | reset | mobile
if /I "%~1"=="mobile" (
    if exist "%LOCALAPPDATA%\nvm\v22.16.0\node.exe" set "PATH=%LOCALAPPDATA%\nvm\v22.16.0;%PATH%"
    cd /d "%~dp0mobile-app"
    echo [LexPunch] Starting Expo Go Metro server on port 8082 (LAN + clean cache)...
    call npx expo start --go --host lan --port 8082 --clear
    exit /b %ERRORLEVEL%
)
if /I "%~1"=="stop" (
    echo [LexPunch] Stopping all Docker containers...
    docker compose down
    exit /b %ERRORLEVEL%
)
if /I "%~1"=="logs" (
    docker compose logs -f --tail=100
    exit /b %ERRORLEVEL%
)
if /I "%~1"=="status" (
    docker compose ps
    exit /b %ERRORLEVEL%
)
if /I "%~1"=="reset" (
    echo [LexPunch] Stopping containers and removing volumes...
    docker compose down -v
    exit /b %ERRORLEVEL%
)

REM 2. Ensure Docker CLI is installed
where docker >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Docker CLI not found in PATH. Please install Docker Desktop.
    pause
    exit /b 1
)

REM 3. Ensure Docker Desktop daemon is running (auto-launch if stopped)
docker info >nul 2>&1
if errorlevel 1 (
    echo [LexPunch] Docker daemon is not running. Launching Docker Desktop...
    if exist "C:\Program Files\Docker\Docker\Docker Desktop.exe" (
        start "" "C:\Program Files\Docker\Docker\Docker Desktop.exe"
    ) else (
        echo [ERROR] Could not find Docker Desktop.exe. Start Docker Desktop manually and re-run start.bat.
        pause
        exit /b 1
    )
    echo [LexPunch] Waiting for Docker engine to become ready...
    set /a retries=0
    :wait_docker
    timeout /t 3 /nobreak >nul
    docker info >nul 2>&1
    if not errorlevel 1 goto docker_ready
    set /a retries+=1
    if !retries! geq 40 (
        echo [ERROR] Timed out waiting for Docker Desktop to start.
        pause
        exit /b 1
    )
    goto wait_docker
)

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

REM 5. Rebuild changed services and start full package
set "COMPOSE_FLAGS=--build --remove-orphans"
if /I "%~1"=="rebuild" (
    echo [LexPunch] Running full clean no-cache build...
    docker compose build --no-cache
    if errorlevel 1 (
        echo [ERROR] Clean build failed.
        pause
        exit /b 1
    )
    set "COMPOSE_FLAGS=--remove-orphans"
)

echo.
echo [LexPunch] Building and starting PostgreSQL, Redis, Face Service, Backend, Admin Dashboard, and Nginx...
docker compose up -d %COMPOSE_FLAGS%
if errorlevel 1 (
    echo [LexPunch] Retrying after cleaning stale container references...
    docker compose down --remove-orphans
    docker compose up -d %COMPOSE_FLAGS%
    if errorlevel 1 (
        echo.
        echo [ERROR] Failed to start LexPunch stack. Check output above.
        exit /b 1
    )
)

echo.
echo [LexPunch] Container status:
docker compose ps

echo.
echo ============================================================================
echo   LexPunch Stack Started!
echo ----------------------------------------------------------------------------
echo   Admin Web Dashboard : http://localhost:5173/lexpunch  (or via Nginx: http://localhost/lexpunch)
echo   Backend REST API    : http://localhost:8081/api/v1  (via Nginx: http://localhost/api/v1)
echo   Swagger API Docs    : http://localhost:8081/swagger-ui.html
echo   Face Service Health : http://localhost:8000/health
echo   PostgreSQL (Docker) : localhost:5434
echo   Redis (Docker)      : localhost:6379
echo ----------------------------------------------------------------------------
echo   Useful commands:
echo     start.bat           - Rebuild updated code and restart stack
echo     start.bat rebuild   - Force clean no-cache rebuild of all images
echo     start.bat logs      - Follow live logs across all services
echo     start.bat status    - Show container status
echo     start.bat mobile    - Start Expo Go mobile QR server on port 8082
echo     start.bat stop      - Stop all containers (or run stop.bat)
echo ============================================================================
echo.
exit /b 0
