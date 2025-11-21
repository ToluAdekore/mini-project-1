package monitor;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class Monitor {
    private ServerSocket serverSocket;
    private int port;
    private Map<Integer, ServerInfo> servers;
    private Map<Integer, Long> heartbeats;
    private Map<Integer, String> serverStates;
    private volatile Integer primaryServerId;
    private final long HEARTBEAT_TIMEOUT = 10000;
    private final long HEARTBEAT_CHECK_INTERVAL = 2000;
    private int stateVersion = 0;
    
    public Monitor(int port) {
        this.port = port;
        this.servers = new ConcurrentHashMap<>();
        this.heartbeats = new ConcurrentHashMap<>();
        this.serverStates = new ConcurrentHashMap<>();
        this.primaryServerId = null;
    }
    
    public void start() {
        try {
            serverSocket = new ServerSocket(port);
            System.out.println("🎯 Monitor started on port " + port);
            System.out.println("⏰ Heartbeat timeout: " + HEARTBEAT_TIMEOUT + "ms");
            
            // Start heartbeat checker
            new Thread(this::checkHeartbeats, "Heartbeat-Checker").start();
            new Thread(this::ensureSinglePrimary, "SplitBrain-Prevention").start();
            
            while (true) {
                Socket clientSocket = serverSocket.accept();
                new Thread(new ClientHandler(clientSocket)).start();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
    
    private void checkHeartbeats() {
        while (true) {
            long currentTime = System.currentTimeMillis();
            List<Integer> deadServers = new ArrayList<>();
            
            for (Map.Entry<Integer, Long> entry : heartbeats.entrySet()) {
                if (currentTime - entry.getValue() > HEARTBEAT_TIMEOUT) {
                    deadServers.add(entry.getKey());
                }
            }
            
            for (Integer serverId : deadServers) {
                System.out.println("❌ Server " + serverId + " timed out");
                ServerInfo deadServer = servers.remove(serverId);
                heartbeats.remove(serverId);
                serverStates.remove(serverId);
                
                if (primaryServerId != null && primaryServerId.equals(serverId)) {
                    System.out.println("🚨 Primary server " + serverId + " failed!");
                    promoteBackup();
                }
            }
            
            try {
                Thread.sleep(HEARTBEAT_CHECK_INTERVAL);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }
    
    private void ensureSinglePrimary() {
        while (true) {
            try {
                int primaryCount = 0;
                Integer detectedPrimary = null;
                
                for (Map.Entry<Integer, ServerInfo> entry : servers.entrySet()) {
                    if (entry.getValue().isPrimary()) {
                        primaryCount++;
                        detectedPrimary = entry.getKey();
                    }
                }
                
                // Split-brain prevention: ensure only one primary
                if (primaryCount > 1) {
                    System.out.println("🚨 Split-brain detected! " + primaryCount + " primaries found.");
                    resolveMultiplePrimaries();
                } else if (primaryCount == 1 && !detectedPrimary.equals(primaryServerId)) {
                    System.out.println("⚠️  Primary mismatch detected. Syncing...");
                    primaryServerId = detectedPrimary;
                }
                
                Thread.sleep(5000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }
    
    private void resolveMultiplePrimaries() {
        // Deterministic resolution: lowest ID wins
        Integer lowestIdPrimary = null;
        for (Map.Entry<Integer, ServerInfo> entry : servers.entrySet()) {
            if (entry.getValue().isPrimary()) {
                if (lowestIdPrimary == null || entry.getKey() < lowestIdPrimary) {
                    lowestIdPrimary = entry.getKey();
                }
            }
        }
        
        // Demote all other primaries
        for (Map.Entry<Integer, ServerInfo> entry : servers.entrySet()) {
            if (entry.getValue().isPrimary() && !entry.getKey().equals(lowestIdPrimary)) {
                System.out.println("🔀 Demoting server " + entry.getKey() + " from primary to backup");
                entry.getValue().setPrimary(false);
                notifyServerDemotion(entry.getKey());
            }
        }
        
        primaryServerId = lowestIdPrimary;
    }
    
    private void promoteBackup() {
        System.out.println("🔄 Primary failed, promoting backup...");
        primaryServerId = null;
        
        // Deterministic election: choose backup with lowest ID
        List<Integer> backupIds = new ArrayList<>();
        for (Map.Entry<Integer, ServerInfo> entry : servers.entrySet()) {
            if (!entry.getValue().isPrimary()) {
                backupIds.add(entry.getKey());
            }
        }
        
        if (!backupIds.isEmpty()) {
            Collections.sort(backupIds);
            primaryServerId = backupIds.get(0);
            servers.get(primaryServerId).setPrimary(true);
            
            System.out.println("✅ Promoted server " + primaryServerId + " to primary");
            System.out.println("📊 Available backups: " + backupIds);
            
            // Notify the new primary
            notifyPromotion(primaryServerId);
        } else {
            System.out.println("❌ No backups available for promotion!");
        }
    }
    
    private void notifyPromotion(int serverId) {
        try (Socket socket = new Socket("127.0.0.1", servers.get(serverId).getPort());
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {
            
            out.println("PROMOTE:" + stateVersion + ":" + getCurrentState());
            System.out.println("📨 Sent promotion command to server " + serverId);
        } catch (IOException e) {
            System.out.println("❌ Failed to notify server " + serverId + " of promotion: " + e.getMessage());
        }
    }
    
    private void notifyServerDemotion(int serverId) {
        try (Socket socket = new Socket("127.0.0.1", servers.get(serverId).getPort());
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {
            
            out.println("DEMOTE");
            System.out.println("📨 Sent demotion command to server " + serverId);
        } catch (IOException e) {
            System.out.println("❌ Failed to notify server " + serverId + " of demotion: " + e.getMessage());
        }
    }
    
    private String getCurrentState() {
        // Return serialized current system state
        StringBuilder state = new StringBuilder();
        for (Map.Entry<Integer, String> entry : serverStates.entrySet()) {
            state.append(entry.getKey()).append("=").append(entry.getValue()).append(";");
        }
        return state.toString();
    }
    
    private class ClientHandler implements Runnable {
        private Socket socket;
        
        public ClientHandler(Socket socket) {
            this.socket = socket;
        }
        
        @Override
        public void run() {
            try (
                BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                PrintWriter out = new PrintWriter(socket.getOutputStream(), true)
            ) {
                String message = in.readLine();
                if (message != null) {
                    processMessage(message, out, socket.getInetAddress().getHostAddress());
                }
            } catch (IOException e) {
                System.out.println("❌ Client handler error: " + e.getMessage());
            }
        }
        
        private void processMessage(String message, PrintWriter out, String clientAddress) {
            System.out.println("📨 Monitor received from " + clientAddress + ": " + message);
            
            if (message.startsWith("REGISTER")) {
                handleRegistration(message, out);
            } else if (message.startsWith("HEARTBEAT")) {
                handleHeartbeat(message, out);
            } else if (message.equals("GET_PRIMARY")) {
                handleGetPrimary(out);
            } else if (message.startsWith("PROMOTED")) {
                handlePromoted(message, out);
            } else if (message.startsWith("STATE_UPDATE")) {
                handleStateUpdate(message, out);
            } else if (message.equals("GET_SERVERS")) {
                handleGetServers(out);
            } else if (message.equals("GET_STATS")) {
                handleGetStats(out);
            } else if (message.startsWith("FORCE_PRIMARY")) {
                handleForcePrimary(message, out);
            } else {
                out.println("ERROR:Unknown command");
            }
        }
        
        private void handleRegistration(String message, PrintWriter out) {
            String[] parts = message.split(":");
            if (parts.length == 5) {
                int serverId = Integer.parseInt(parts[1]);
                String host = parts[2];
                int port = Integer.parseInt(parts[3]);
                boolean isPrimary = "PRIMARY".equals(parts[4]);
                
                ServerInfo serverInfo = new ServerInfo(serverId, host, port, isPrimary);
                servers.put(serverId, serverInfo);
                heartbeats.put(serverId, System.currentTimeMillis());
                serverStates.put(serverId, "INITIAL");
                
                if (isPrimary) {
                    if (primaryServerId != null && primaryServerId != serverId) {
                        System.out.println("⚠️  Multiple primary registration attempt from server " + serverId);
                    }
                    primaryServerId = serverId;
                }
                
                System.out.println("✅ Registered server " + serverId + " as " + 
                                 (isPrimary ? "PRIMARY" : "BACKUP") + " at " + host + ":" + port);
                out.println("REGISTERED:" + primaryServerId);
            }
        }
        
        private void handleHeartbeat(String message, PrintWriter out) {
            String[] parts = message.split(":");
            if (parts.length >= 2) {
                int serverId = Integer.parseInt(parts[1]);
                heartbeats.put(serverId, System.currentTimeMillis());
                
                if (parts.length >= 4) {
                    // Heartbeat includes state information
                    serverStates.put(serverId, parts[3]);
                }
                
                out.println("HEARTBEAT_ACK");
            }
        }
        
        private void handleGetPrimary(PrintWriter out) {
            if (primaryServerId != null && servers.containsKey(primaryServerId)) {
                ServerInfo primary = servers.get(primaryServerId);
                out.println("PRIMARY:" + primary.getServerId() + ":" + 
                           primary.getHost() + ":" + primary.getPort());
            } else {
                out.println("NO_PRIMARY");
            }
        }
        
        private void handlePromoted(String message, PrintWriter out) {
            String[] parts = message.split(":");
            if (parts.length == 2) {
                int serverId = Integer.parseInt(parts[1]);
                primaryServerId = serverId;
                if (servers.containsKey(serverId)) {
                    servers.get(serverId).setPrimary(true);
                }
                stateVersion++;
                System.out.println("✅ Server " + serverId + " confirmed promotion to primary (v" + stateVersion + ")");
                out.println("PROMOTION_ACK:" + stateVersion);
            }
        }
        
        private void handleStateUpdate(String message, PrintWriter out) {
            String[] parts = message.split(":", 3);
            if (parts.length == 3) {
                int serverId = Integer.parseInt(parts[1]);
                String newState = parts[2];
                serverStates.put(serverId, newState);
                stateVersion++;
                System.out.println("📊 State updated for server " + serverId + " (v" + stateVersion + ")");
                out.println("STATE_ACK:" + stateVersion);
            }
        }
        
        private void handleGetServers(PrintWriter out) {
            StringBuilder response = new StringBuilder("SERVERS:");
            for (ServerInfo server : servers.values()) {
                response.append(server.getServerId())
                       .append(":").append(server.getHost())
                       .append(":").append(server.getPort())
                       .append(":").append(server.isPrimary() ? "PRIMARY" : "BACKUP")
                       .append(":").append(heartbeats.containsKey(server.getServerId()) ? "ALIVE" : "DEAD")
                       .append(";");
            }
            out.println(response.toString());
        }
        
        private void handleGetStats(PrintWriter out) {
            out.println("STATS:servers=" + servers.size() + 
                       ":primary=" + (primaryServerId != null ? primaryServerId : "NONE") +
                       ":state_version=" + stateVersion +
                       ":alive_servers=" + heartbeats.size());
        }
        
        private void handleForcePrimary(String message, PrintWriter out) {
            String[] parts = message.split(":");
            if (parts.length == 2) {
                int serverId = Integer.parseInt(parts[1]);
                if (servers.containsKey(serverId)) {
                    // Demote current primary if exists
                    if (primaryServerId != null && primaryServerId != serverId) {
                        servers.get(primaryServerId).setPrimary(false);
                        notifyServerDemotion(primaryServerId);
                    }
                    
                    // Promote specified server
                    primaryServerId = serverId;
                    servers.get(serverId).setPrimary(true);
                    notifyPromotion(serverId);
                    
                    out.println("FORCE_PRIMARY_ACK:" + serverId);
                    System.out.println("🔧 Admin forced server " + serverId + " to become primary");
                } else {
                    out.println("ERROR:Server not found");
                }
            }
        }
    }
    
    public static void main(String[] args) {
        if (args.length != 1) {
            System.out.println("Usage: java monitor.Monitor <port>");
            return;
        }
        
        int port = Integer.parseInt(args[0]);
        Monitor monitor = new Monitor(port);
        monitor.start();
    }
}

class ServerInfo {
    private int serverId;
    private String host;
    private int port;
    private boolean isPrimary;
    
    public ServerInfo(int serverId, String host, int port, boolean isPrimary) {
        this.serverId = serverId;
        this.host = host;
        this.port = port;
        this.isPrimary = isPrimary;
    }
    
    public int getServerId() { return serverId; }
    public String getHost() { return host; }
    public int getPort() { return port; }
    public boolean isPrimary() { return isPrimary; }
    public void setPrimary(boolean primary) { isPrimary = primary; }
}