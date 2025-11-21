@echo off
REM Primary-Backup SRMS System Startup Script for Windows
REM Compatible with the Java code structure

echo 🚀 Starting Primary-Backup SRMS System with 3 Servers...
echo =========================================================

REM Check if Java is available
java -version >nul 2>&1
if %errorlevel% neq 0 (
    echo ❌ Java is not installed or not in PATH
    pause
    exit /b 1
)

REM Compile Java sources
echo.
echo 📦 Compiling Java sources...
if not exist out mkdir out

REM Compile all Java files
for /r src %%i in (*.java) do (
    echo Compiling %%i
)
javac -d out src\monitor\*.java src\server\*.java src\client\*.java

if %errorlevel% neq 0 (
    echo ❌ Compilation failed!
    pause
    exit /b 1
)

echo ✅ Compilation successful!

REM Kill any existing processes that might conflict
echo.
echo 🧹 Cleaning up any existing processes...
taskkill /f /im java.exe /t 2>nul
timeout /t 2 /nobreak >nul

REM Start Monitor
echo.
echo 🎯 Starting Monitor on port 9100...
start "Monitor" java -cp out monitor.Monitor 9100
timeout /t 3 /nobreak >nul

REM Start Primary Server
echo.
echo 🟢 Starting Primary Server #1 on port 9001...
start "Primary Server" java -cp out server.PrimaryServer 1 9001 127.0.0.1 9100
timeout /t 2 /nobreak >nul

REM Start Backup Servers
echo.
echo 🔵 Starting Backup Server #2 on port 9002...
start "Backup Server 2" java -cp out server.BackupServer 2 9002 127.0.0.1 9100
timeout /t 2 /nobreak >nul

echo.
echo 🔵 Starting Backup Server #3 on port 9003...
start "Backup Server 3" java -cp out server.BackupServer 3 9003 127.0.0.1 9100
timeout /t 2 /nobreak >nul

REM Wait for system to stabilize
echo.
echo ⏳ Waiting for system to stabilize...
timeout /t 5 /nobreak >nul

echo.
echo =========================================================
echo ✅ System started successfully!
echo.
echo 🧪 Test Commands:
echo    java -cp out client.Client 127.0.0.1 9100 "PING"
echo    java -cp out client.Client 127.0.0.1 9100 "PROCESS job=42"
echo    java -cp out client.Client 127.0.0.1 9100 "GET_STATE"
echo    java -cp out client.AdminClient 127.0.0.1 9100
echo.
echo 🔧 Failure Simulation:
echo    scripts\kill-primary.bat    - Kill primary server
echo    scripts\delay-heartbeat.bat - Simulate network delay
echo.
echo 🛑 To stop the system: Close the console windows or use Task Manager
echo =========================================================
echo.
echo Press any key to exit this script (servers will continue running)...
pause >nul