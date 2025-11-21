package server;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public abstract class ServerProcess {
    protected int serverId;
    protected int port;
    protected String monitorHost;
    protected int monitorPort;
    protected ServerSocket serverSocket;
    protected volatile boolean isPrimary;
    protected volatile boolean running;
    protected StateManager stateManager;
    protected ScheduledExecutorService executor;
    
    public ServerProcess(int serverId, int port, String monitorHost, int monitorPort) {
        this.serverId = serverId;
        this.port = port;
        this.monitorHost = monitorHost;
        this.monitorPort = monitorPort;
        this.isPrimary = false;
        this.running = true;
        this.stateManager = new StateManager(serverId);
        this.executor = Executors.newScheduledThreadPool(3);
    }
    
    public void start() {
        try {
            serverSocket = new ServerSocket(port);
            System.out.println("🚀 Server " + serverId + " started on port " + port + 
                             " (" + (isPrimary ? "PRIMARY" : "BACKUP") + ")");
            
            registerWithMonitor();
            startHeartbeat();
            startRequestHandler();
            
            // Listen for admin/monitor commands
            executor.submit(this::listenForCommands);
            
        } catch (IOException e) {
            System.out.println("❌ Failed to start server " + serverId + ": " + e.getMessage());
        }
    }
    
    protected abstract void registerWithMonitor();
    
    protected abstract void startHeartbeat();
    
    protected void startRequestHandler() {
        executor.submit(() -> {
            try {
                while (running) {
                    Socket clientSocket = serverSocket.accept();
                    executor.submit(new ClientHandler(clientSocket));
                }
            } catch (IOException e) {
                if (running) {
                    System.out.println("❌ Server " + serverId + " accept error: " + e.getMessage());
                }
            }
        });
    }
    
    protected abstract String processRequest(String request);
    
    protected void listenForCommands() {
        try (ServerSocket commandSocket = new ServerSocket(port + 1000)) {
            while (running) {
                Socket socket = commandSocket.accept();
                executor.submit(new CommandHandler(socket));
            }
        } catch (IOException e) {
            System.out.println("❌ Command listener error for server " + serverId + ": " + e.getMessage());
        }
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
                String request = in.readLine();
                if (request != null) {
                    long startTime = System.currentTimeMillis();
                    String response = processRequest(request);
                    long processingTime = System.currentTimeMillis() - startTime;
                    
                    System.out.println("📊 Server " + serverId + " processed request in " + processingTime + "ms: " + 
                                     request + " -> " + response);
                    out.println(response);
                }
            } catch (IOException e) {
                System.out.println("❌ Client handler error: " + e.getMessage());
            }
        }
    }
    
    private class CommandHandler implements Runnable {
        private Socket socket;
        
        public CommandHandler(Socket socket) {
            this.socket = socket;
        }
        
        @Override
        public void run() {
            try (
                BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                PrintWriter out = new PrintWriter(socket.getOutputStream(), true)
            ) {
                String command = in.readLine();
                if (command != null) {
                    handleCommand(command, out);
                }
            } catch (IOException e) {
                System.out.println("❌ Command handler error: " + e.getMessage());
            }
        }
        
        private void handleCommand(String command, PrintWriter out) {
            System.out.println("🔧 Server " + serverId + " received command: " + command);
            
            if (command.startsWith("PROMOTE")) {
                String[] parts = command.split(":");
                if (parts.length >= 3) {
                    int stateVersion = Integer.parseInt(parts[1]);
                    String stateData = parts[2];
                    promoteToPrimary(stateVersion, stateData);
                    out.println("PROMOTED:" + serverId);
                }
            } else if (command.equals("DEMOTE")) {
                demoteToBackup();
                out.println("DEMOTED:" + serverId);
            } else if (command.equals("GET_STATE")) {
                out.println("STATE:" + stateManager.getCurrentState());
            } else if (command.startsWith("UPDATE_STATE")) {
                String[] parts = command.split(":", 2);
                if (parts.length == 2) {
                    stateManager.updateState(parts[1]);
                    out.println("STATE_UPDATED");
                }
            } else {
                out.println("ERROR:Unknown command");
            }
        }
    }
    
    protected void promoteToPrimary(int stateVersion, String stateData) {
        System.out.println("🎉 Server " + serverId + " promoting to primary (state v" + stateVersion + ")");
        this.isPrimary = true;
        stateManager.applyState(stateData);
        
        // Notify monitor of promotion
        notifyMonitorPromoted();
        
        System.out.println("✅ Server " + serverId + " is now PRIMARY with state: " + stateManager.getCurrentState());
    }
    
    protected void demoteToBackup() {
        System.out.println("🔻 Server " + serverId + " demoting to backup");
        this.isPrimary = false;
        System.out.println("✅ Server " + serverId + " is now BACKUP");
    }
    
    protected void notifyMonitorPromoted() {
        try (Socket socket = new Socket(monitorHost, monitorPort);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            
            out.println("PROMOTED:" + serverId);
            String response = in.readLine();
            System.out.println("📨 Promotion notification response: " + response);
        } catch (IOException e) {
            System.out.println("❌ Failed to notify monitor of promotion: " + e.getMessage());
        }
    }
    
    protected void sendStateUpdate() {
        if (isPrimary) {
            try (Socket socket = new Socket(monitorHost, monitorPort);
                 PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
                
                String state = stateManager.getCurrentState();
                out.println("STATE_UPDATE:" + serverId + ":" + state);
                String response = in.readLine();
                // System.out.println("State update response: " + response);
            } catch (IOException e) {
                System.out.println("❌ Failed to send state update: " + e.getMessage());
            }
        }
    }
    
    public void stop() {
        running = false;
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
            if (executor != null) {
                executor.shutdown();
            }
        } catch (IOException e) {
            System.out.println("❌ Error stopping server " + serverId + ": " + e.getMessage());
        }
    }
    
    public int getServerId() { return serverId; }
    public boolean isPrimary() { return isPrimary; }
    public void setPrimary(boolean primary) { isPrimary = primary; }
    public String getState() { return stateManager.getCurrentState(); }
}