# Primary-Backup SRMS - Run Instructions

## 🚀 Quick Start

### Prerequisites
- **Java 17 or higher**
- **Unix/Linux/macOS or Windows**
- **Ports 9100, 9001–9003 available**

---

## Step 1: Compile the Project
```bash
# Compile all Java source files
javac -d out $(find src -name "*.java")

# On Windows, use:
# javac -d out src\monitor\*.java src\server\*.java src\client\*.java
```

## Step 2: Run the Complete System
```bash
# Unix/Linux/macOS - Automated startup
./scripts/run.sh

# Windows - Automated startup  
scripts\run.bat
```

## Step 3: Test the System
```bash
# Test basic connectivity
java -cp out client.Client 127.0.0.1 9100 "PING"

# Process a job
java -cp out client.Client 127.0.0.1 9100 "PROCESS job=42"

# Use admin interface
java -cp out client.AdminClient 127.0.0.1 9100
```

---

## 📍 Port Configuration
| Component | Port | Description |
|------------|------|-------------|
| Monitor | 9100 | Central coordinator & heartbeat monitor |
| Primary Server | 9001 | Main server handling client requests |
| Backup Server 1 | 9002 | First backup server (Server ID: 2) |
| Backup Server 2 | 9003 | Second backup server (Server ID: 3) |
| Command Ports | 10001–10003 | Internal command channels (Port + 1000) |

---

## 🧪 Test Scenarios

### Scenario 1: Normal Operation
```bash
./scripts/run.sh
java -cp out client.Client 127.0.0.1 9100 "PING"
java -cp out client.Client 127.0.0.1 9100 "PROCESS job=test123"
java -cp out client.Client 127.0.0.1 9100 "GET_STATE"
```
**Expected Output:**
- Responses from *Primary#1*
- Successful job processing
- Current server state information

---

### Scenario 2: Primary Failure & Failover
```bash
./scripts/kill-primary.sh
sleep 10
java -cp out client.Client 127.0.0.1 9100 "PING"
```
**Expected Output:**
- Monitor detects primary failure  
- Backup Server #2 promotes to primary  
- Client receives responses from *New Primary#2*

---

### Scenario 3: Network Delay Simulation
```bash
./scripts/delay-heartbeat.sh
java -cp out client.Client 127.0.0.1 9100 "PING"
```
**Expected Output:**
- Heartbeats delayed for 15 seconds  
- Monitor may trigger failover (10s timeout)  
- System recovers automatically

---

### Scenario 4: Admin Monitoring
```bash
java -cp out client.AdminClient 127.0.0.1 9100
```
**Admin Menu Options:**
- List all servers - View status of all servers  
- Get system statistics - Monitor performance metrics  
- Force primary promotion - Manual control for testing  
- Send custom command - Direct monitor communication  
- Test failover scenario - Guided failure testing  
- Monitor heartbeats - Real-time heartbeat tracking  

---

## 🔧 Manual Component Startup

**Terminal 1 - Monitor**
```bash
java -cp out monitor.Monitor 9100
```

**Terminal 2 - Primary Server**
```bash
java -cp out server.PrimaryServer 1 9001 127.0.0.1 9100
```

**Terminal 3 - Backup Server 1**
```bash
java -cp out server.BackupServer 2 9002 127.0.0.1 9100
```

**Terminal 4 - Backup Server 2**
```bash
java -cp out server.BackupServer 3 9003 127.0.0.1 9100
```

**Terminal 5 - Client**
```bash
java -cp out client.Client 127.0.0.1 9100 "PING"
```

---

## 🐛 Troubleshooting

### Port Conflicts
```bash
netstat -an | grep -E "(9100|9001|9002|9003)"
# On Windows:
# netstat -an | findstr "9100 9001 9002 9003"
```

### Java Issues
```bash
java -version  # Should show "Java 17" or higher
ls -la out/monitor/ out/server/ out/client/  # Check for .class files
```

### Process Management
```bash
jps -l
pkill -f "monitor.Monitor"
pkill -f "server.PrimaryServer" 
pkill -f "server.BackupServer"
# On Windows, use Task Manager to kill Java processes
```

### Clean Rebuild
```bash
rm -rf out/
mkdir out
javac -d out $(find src -name "*.java")
```

---

## 📊 System Behavior

### Normal Operation
- Primary Server #1 handles all client requests  
- Backup Servers #2 and #3 send heartbeats every 3 seconds  
- Monitor tracks server health with 10-second timeout  
- Client automatically discovers current primary  

### During Failover
- Failure Detection → Monitor detects missing heartbeats (10s)  
- Backup Election → Lowest ID backup promoted (Server #2)  
- State Transfer → New primary receives current state  
- Client Recovery → Clients automatically retry with new primary  

**Expected Timings**
| Event | Duration |
|--------|-----------|
| Heartbeat Interval | 3 seconds |
| Failure Detection | 10 seconds |
| Failover Completion | 12–15 seconds total |
| Client Retry Delay | 1s, 2s, 4s (exponential backoff) |
