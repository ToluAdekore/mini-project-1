@echo off
REM Script to kill the primary server on Windows
REM Compatible with the Java code structure

echo 🔫 Primary Server Termination Script
echo =====================================

REM Find the primary server process
echo 🔍 Looking for primary server process...

REM Use wmic to find the PrimaryServer process
for /f "tokens=1,2" %%i in ('wmic process where "commandline like '%%PrimaryServer%%'" get processid^,commandline 2^>nul ^| findstr /v "ProcessId"') do (
    set PRIMARY_PID=%%i
    set PRIMARY_CMD=%%j
)

if defined PRIMARY_PID (
    echo ✅ Found primary server:
    echo    PID: %PRIMARY_PID%
    echo    Command: %PRIMARY_CMD%
    echo.
    echo 🚨 This will simulate primary server failure and test automatic failover.
    echo    The backup with the lowest ID should automatically promote to primary.
    echo.
    choice /c YN /m "❓ Are you sure you want to kill the primary server"
    if %errorlevel% equ 1 (
        echo 💀 Killing primary server (PID: %PRIMARY_PID%)...
        taskkill /pid %PRIMARY_PID% /f
        
        echo ✅ Primary server terminated!
        echo.
        echo 📊 Monitor the logs to observe:
        echo    1. ❌ Heartbeat timeout detection (within 10 seconds)
        echo    2. 🔄 Backup promotion process  
        echo    3. ✅ New primary accepting requests
        echo.
        echo 🧪 Test with: java -cp out client.Client 127.0.0.1 9100 "PING"
        echo    Should connect to the new primary automatically.
    ) else (
        echo ❌ Operation cancelled.
    )
) else (
    echo ❌ No primary server process found.
    echo.
    echo 🔍 Troubleshooting:
    echo    - Make sure the system is running with scripts\run.bat
    echo    - Check if PrimaryServer process exists in Task Manager
    echo    - Verify compilation: dir out\monitor out\server out\client
)

echo.
pause