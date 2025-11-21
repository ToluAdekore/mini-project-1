package server;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;

public class PrimaryServer extends ServerProcess {
    private ScheduledExecutorService heartbeatExecutor;
    private ScheduledExecutorService stateReplicator;
    private int processedJobs = 0;
    
    public PrimaryServer(int serverId, int port, String monitorHost, int monitorPort) {
        super(serverId, port, monitorHost, monitorPort);
        this.isPrimary = true;
    }
    
    @Override
    protected void registerWithMonitor() {
        try (Socket socket = new Socket(monitorHost, monitorPort);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            
            String registerMsg = "REGISTER:" + serverId + ":127.0.0.1:" + port + ":PRIMARY";
            out.println(registerMsg);
            String response = in.readLine();
            System.out.println("✅ Primary registration response: " + response);
        } catch (IOException e) {
            System.out.println("❌ Failed to register with monitor: " + e.getMessage());
        }
    }
    
    @Override
    protected void startHeartbeat() {
        heartbeatExecutor = Executors.newSingleThreadScheduledExecutor();
        heartbeatExecutor.scheduleAtFixedRate(() -> {
            if (running) {
                sendHeartbeat();
            }
        }, 0, 3000, TimeUnit.MILLISECONDS);
        
        // State replication to monitor
        stateReplicator = Executors.newSingleThreadScheduledExecutor();
        stateReplicator.scheduleAtFixedRate(() -> {
            if (running && isPrimary) {
                sendStateUpdate();
            }
        }, 0, 5000, TimeUnit.MILLISECONDS);
    }
    
    private void sendHeartbeat() {
        try (Socket socket = new Socket(monitorHost, monitorPort);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            
            String state = stateManager.getCurrentState();
            out.println("HEARTBEAT:" + serverId + ":PRIMARY:" + state);
            String response = in.readLine();
        } catch (IOException e) {
            System.out.println("❌ Heartbeat failed: " + e.getMessage());
        }
    }
    
    @Override
    protected String processRequest(String request) {
        if (!isPrimary) {
            return "ERROR:Not primary server";
        }
        
        System.out.println("🔄 Primary processing request: " + request);
        
        if ("PING".equals(request)) {
            return "PONG from Primary#" + serverId + " (Jobs: " + processedJobs + ")";
        } else if (request.startsWith("PROCESS")) {
            processedJobs++;
            String jobData = request.substring(8);
            
            // Update state with processed job
            String newState = "processed_jobs=" + processedJobs + ",last_job=" + jobData;
            stateManager.updateState(newState);
            
            // Replicate state immediately
            sendStateUpdate();
            
            return "RESULT:Processed " + jobData + " by Primary#" + serverId + " (Total: " + processedJobs + ")";
        } else if (request.equals("GET_STATE")) {
            return "STATE:" + stateManager.getCurrentState();
        } else if (request.equals("GET_STATS")) {
            return "STATS:server_id=" + serverId + ":is_primary=true:processed_jobs=" + processedJobs;
        } else {
            return "ERROR:Unknown request";
        }
    }
    
    @Override
    public void stop() {
        super.stop();
        if (heartbeatExecutor != null) {
            heartbeatExecutor.shutdown();
        }
        if (stateReplicator != null) {
            stateReplicator.shutdown();
        }
    }
}