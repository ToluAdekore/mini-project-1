@echo off
REM Network Delay Simulation Script for Windows
REM Compatible with the Java code structure

echo 🌐 Network Delay Simulation Script
echo ===================================

echo 🚨 This script simulates network delays by suspending processes.
echo    Heartbeats will be delayed for 15 seconds (longer than 10s timeout).
echo    This should trigger failover detection and backup promotion.
echo.

REM Check if system is running
echo 🔍 Checking if system is running...
wmic process where "commandline like '%%monitor.Monitor%%'" get processid 2>nul | findstr [0-9] >nul
if %errorlevel% neq 0 (
    echo ❌ Monitor is not running. Please start the system first with scripts\run.bat
    pause
    exit /b 1
)

echo ✅ System is running.
echo.
choice /c YN /m "❓ Start network delay simulation"
if %errorlevel% neq 1 (
    echo ❌ Simulation cancelled.
    pause
    exit /b 0
)

echo.
echo ⏰ Starting network delay simulation...

REM Suspend server processes (Windows doesn't have fine-grained thread control)
echo 🛑 Suspending server processes...
for /f "tokens=1" %%i in ('wmic process where "commandline like '%%server.*Server%%'" get processid 2^>nul ^| findstr [0-9]') do (
    echo    Suspending server process PID: %%i
    powershell -Command "Suspend-Process -Id %%i" 2>nul
)

echo.
echo 💤 Simulating network delay for 15 seconds...
echo    Monitor timeout is 10 seconds, so failover should trigger.
echo    Watching countdown:

REM Countdown
for /l %%i in (15,-1,1) do (
    <nul set /p "=%%i... "
    timeout /t 1 /nobreak >nul
)
echo 0
echo.

echo 🔁 Restoring normal network conditions...

REM Resume server processes
echo ▶️  Resuming server processes...
for /f "tokens=1" %%i in ('wmic process where "commandline like '%%server.*Server%%'" get processid 2^>nul ^| findstr [0-9]') do (
    echo    Resuming server process PID: %%i
    powershell -Command "Resume-Process -Id %%i" 2>nul
)

echo.
echo ✅ Network delay simulation complete!
echo.
echo 📊 Expected behavior:
echo    ❌ Monitor detects heartbeat timeouts (10s threshold)
echo    🔄 Monitor promotes backup to primary  
echo    ✅ System continues operating with new primary
echo.
echo 🧪 Verify with: java -cp out client.Client 127.0.0.1 9100 "PING"
echo    Should show responses from the new primary.

echo.
choice /c YN /m "❓ Monitor recovery process for 10 seconds"
if %errorlevel% equ 1 (
    echo.
    echo 👀 Monitoring recovery...
    timeout /t 10 /nobreak >nul
    echo ✅ Recovery monitoring complete.
)

echo.
pause