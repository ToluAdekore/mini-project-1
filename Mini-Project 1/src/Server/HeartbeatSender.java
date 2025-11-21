package server;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;

public class HeartbeatSender {
    private final String monitorHost;
    private final int monitorPort;
    private final int serverId;
    private final String serverType;
    private ScheduledExecutorService executor;
    private volatile boolean running;
    
    public HeartbeatSender(int serverId, String monitorHost, int monitorPort, String serverType) {
        this.serverId = serverId;
        this.monitorHost = monitorHost;
        this.monitorPort = monitorPort;
        this.serverType = serverType;
        this.running = false;
    }
    
    public void start() {
        running = true;
        executor = Executors.newSingleThreadScheduledExecutor();
        executor.scheduleAtFixedRate(this::sendHeartbeat, 0, 3000, TimeUnit.MILLISECONDS);
    }
    
    public void stop() {
        running = false;
        if (executor != null) {
            executor.shutdown();
        }
    }
    
    private void sendHeartbeat() {
        if (!running) return;
        
        try (Socket socket = new Socket(monitorHost, monitorPort);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            
            out.println("HEARTBEAT:" + serverId + ":" + serverType);
            String response = in.readLine();
        } catch (IOException e) {
            System.out.println("❌ Heartbeat failed for server " + serverId + ": " + e.getMessage());
        }
    }
}