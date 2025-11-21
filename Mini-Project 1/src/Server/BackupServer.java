package server;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;

public class BackupServer extends ServerProcess {
    private ScheduledExecutorService heartbeatExecutor;
    private ScheduledExecutorService promotionChecker;
    private int promotionAttempts = 0;
    
    public BackupServer(int serverId, int port, String monitorHost, int monitorPort) {
        super(serverId, port, monitorHost, monitorPort);
        this.isPrimary = false;
    }
    
    @Override
    protected void registerWithMonitor() {
        try (Socket socket = new Socket(monitorHost, monitorPort);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            
            String registerMsg = "REGISTER:" + serverId + ":127.0.0.1:" + port + ":BACKUP";
            out.println(registerMsg);
            String response = in.readLine();
            System.out.println("✅ Backup registration response: " + response);
        } catch (IOException e) {
            System.out.println("❌ Failed to register with monitor: " + e.getMessage());
        }
    }
    
    @Override
    protected void startHeartbeat() {
        heartbeatExecutor = Executors.newSingleThreadScheduledExecutor();
        heartbeatExecutor.scheduleAtFixedRate(() -> {
            if (running && !isPrimary) {
                sendHeartbeat();
            }
        }, 0, 3000, TimeUnit.MILLISECONDS);
        
        // Check for promotion opportunity
        promotionChecker = Executors.newSingleThreadScheduledExecutor();
        promotionChecker.scheduleAtFixedRate(() -> {
            if (running && !isPrimary) {
                checkForPromotion();
            }
        }, 0, 5000, TimeUnit.MILLISECONDS);
    }
    
    private void sendHeartbeat() {
        try (Socket socket = new Socket(monitorHost, monitorPort);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            
            String state = stateManager.getCurrentState();
            out.println("HEARTBEAT:" + serverId + ":BACKUP:" + state);
            String response = in.readLine();
        } catch (IOException e) {
            System.out.println("❌ Backup heartbeat failed: " + e.getMessage());
        }
    }
    
    private void checkForPromotion() {
        try (Socket socket = new Socket(monitorHost, monitorPort);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            
            out.println("GET_PRIMARY");
            String response = in.readLine();
            
            if ("NO_PRIMARY".equals(response)) {
                promotionAttempts++;
                System.out.println("🔍 Backup " + serverId + " detected no primary (attempt " + promotionAttempts + ")");
                // Monitor will automatically promote based on heartbeat timeout
            }
        } catch (IOException e) {
            System.out.println("❌ Promotion check failed: " + e.getMessage());
        }
    }
    
    @Override
    protected String processRequest(String request) {
        if (!isPrimary) {
            return "ERROR:Backup server - not handling requests. Current state: " + stateManager.getCurrentState();
        }
        
        // If promoted, handle requests like primary
        System.out.println("🔄 New Primary#" + serverId + " processing request: " + request);
        
        if ("PING".equals(request)) {
            return "PONG from New Primary#" + serverId;
        } else if (request.startsWith("PROCESS")) {
            String jobData = request.substring(8);
            return "RESULT:Processed " + jobData + " by New Primary#" + serverId;
        } else if (request.equals("GET_STATE")) {
            return "STATE:" + stateManager.getCurrentState();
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
        if (promotionChecker != null) {
            promotionChecker.shutdown();
        }
    }
}