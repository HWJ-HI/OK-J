@echo off
cd /d "%~dp0"

echo ========================================
echo   OKJ Project Tracker
echo   Starting...
echo ========================================
echo.

where mvn >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Maven not found.
    pause
    exit /b 1
)

where java >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Java not found. Need JDK 21.
    pause
    exit /b 1
)

for /f "tokens=5" %%P in ('netstat -ano ^| findstr ":8080" ^| findstr "LISTENING"') do taskkill /F /PID %%P >nul 2>&1

echo URL: http://localhost:8080
echo.

call mvn spring-boot:run -DskipTests

if errorlevel 1 (
    echo.
    echo [ERROR] Startup failed.
    pause
    exit /b 1
)
