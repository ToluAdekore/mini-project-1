package client;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public class Client {
    private String monitorHost;
    private int monitorPort;
    private Random random;
    private AtomicInteger requestCounter;
    private long sessionStartTime;
    
    public Client(String monitorHost, int monitorPort) {
        this.monitorHost = monitorHost;
        this.monitorPort = monitorPort;
        this.random = new Random();
        this.requestCounter = new AtomicInteger(0);
        this.sessionStartTime = System.currentTimeMillis();
    }
    
    public void sendRequest(String request) {
        int retries = 3;
        int backoffMs = 1000;
        int requestId = requestCounter.incrementAndGet();
        
        System.out.println("🚀 Client starting request #" + requestId + ": " + request);
        System.out.println("⏰ Session uptime: " + (System.currentTimeMillis() - sessionStartTime) + "ms");
        
        for (int attempt = 0; attempt < retries; attempt++) {
            try {
                // Get current primary from monitor
                PrimaryInfo primary = getPrimary();
                if (primary == null) {
                    System.out.println("❌ No primary server available");
                    if (attempt < retries - 1) {
                        sleepWithBackoff(backoffMs, attempt);
                        backoffMs *= 2;
                        continue;
                    }
                    return;
                }
                
                System.out.println("📍 Attempt " + (attempt + 1) + ": Sending to Primary#" + primary.serverId + 
                                 " at " + primary.host + ":" + primary.port);
                
                // Send request to primary with timeout
                String response = sendToServerWithTimeout(primary, request, 5000);
                System.out.println("✅ Request #" + requestId + " successful: " + response);
                return;
                
            } catch (PrimaryNotFoundException e) {
                System.out.println("❌ Attempt " + (attempt + 1) + " failed: " + e.getMessage());
                if (attempt < retries - 1) {
                    sleepWithBackoff(backoffMs, attempt);
                    backoffMs *= 2;
                }
            } catch (IOException e) {
                System.out.println("❌ Attempt " + (attempt + 1) + " failed: " + e.getMessage());
                if (attempt < retries - 1) {
                    sleepWithBackoff(backoffMs, attempt);
                    backoffMs *= 2;
                }
            } catch (TimeoutException e) {
                System.out.println("⏰ Attempt " + (attempt + 1) + " timed out: " + e.getMessage());
                if (attempt < retries - 1) {
                    sleepWithBackoff(backoffMs, attempt);
                    backoffMs *= 2;
                }
            }
        }
        
        System.out.println("💥 All " + retries + " retry attempts failed for request #" + requestId);
    }
    
    private PrimaryInfo getPrimary() throws IOException, PrimaryNotFoundException {
        try (Socket socket = new Socket(monitorHost, monitorPort);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            
            // Set timeout for monitor response
            socket.setSoTimeout(3000);
            
            out.println("GET_PRIMARY");
            String response = in.readLine();
            
            if (response == null) {
                throw new PrimaryNotFoundException("Monitor returned null response");
            }
            
            if (response.startsWith("PRIMARY:")) {
                String[] parts = response.split(":");
                int serverId = Integer.parseInt(parts[1]);
                String host = parts[2];
                int port = Integer.parseInt(parts[3]);
                return new PrimaryInfo(serverId, host, port);
            } else if ("NO_PRIMARY".equals(response)) {
                throw new PrimaryNotFoundException("No primary server available");
            } else {
                throw new PrimaryNotFoundException("Unexpected response: " + response);
            }
        } catch (SocketTimeoutException e) {
            throw new PrimaryNotFoundException("Monitor request timed out");
        }
    }
    
    private String sendToServerWithTimeout(PrimaryInfo primary, String request, int timeoutMs) 
            throws IOException, TimeoutException {
        try (Socket socket = new Socket(primary.host, primary.port)) {
            socket.setSoTimeout(timeoutMs);
            
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            
            out.println(request);
            String response = in.readLine();
            
            if (response == null) {
                throw new IOException("Server returned null response");
            }
            
            return response;
        } catch (SocketTimeoutException e) {
            throw new TimeoutException("Server request timed out after " + timeoutMs + "ms");
        }
    }
    
    private void sleepWithBackoff(int baseMs, int attempt) {
        int jitter = random.nextInt(1000);
        int sleepTime = baseMs + jitter;
        
        System.out.println("💤 Backoff: waiting " + sleepTime + "ms before retry " + (attempt + 2));
        
        try {
            Thread.sleep(sleepTime);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            System.out.println("❌ Client interrupted during backoff");
        }
    }
    
    public void getSystemStatus() {
        try (Socket socket = new Socket(monitorHost, monitorPort);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            
            socket.setSoTimeout(3000);
            
            // Get server list
            out.println("GET_SERVERS");
            String serversResponse = in.readLine();
            System.out.println("📊 System Status:");
            System.out.println("🖥️  Servers: " + (serversResponse != null ? serversResponse : "Unknown"));
            
            // Get statistics
            out.println("GET_STATS");
            String statsResponse = in.readLine();
            System.out.println("📈 Stats: " + (statsResponse != null ? statsResponse : "Unknown"));
            
        } catch (IOException e) {
            System.out.println("❌ Failed to get system status: " + e.getMessage());
        }
    }
    
    public static void main(String[] args) {
        if (args.length != 3) {
            System.out.println("Usage: java client.Client <monitor_host> <monitor_port> <request>");
            System.out.println("Examples:");
            System.out.println("  java client.Client 127.0.0.1 9100 \"PING\"");
            System.out.println("  java client.Client 127.0.0.1 9100 \"PROCESS job=42\"");
            System.out.println("  java client.Client 127.0.0.1 9100 \"GET_STATE\"");
            System.out.println("  java client.Client 127.0.0.1 9100 \"STATUS\"");
            return;
        }
        
        String monitorHost = args[0];
        int monitorPort = Integer.parseInt(args[1]);
        String request = args[2];
        
        Client client = new Client(monitorHost, monitorPort);
        
        if ("STATUS".equalsIgnoreCase(request)) {
            client.getSystemStatus();
        } else {
            client.sendRequest(request);
        }
    }
    
    private static class PrimaryInfo {
        int serverId;
        String host;
        int port;
        
        PrimaryInfo(int serverId, String host, int port) {
            this.serverId = serverId;
            this.host = host;
            this.port = port;
        }
    }
    
    private static class PrimaryNotFoundException extends Exception {
        public PrimaryNotFoundException(String message) {
            super(message);
        }
    }
    
    private static class TimeoutException extends Exception {
        public TimeoutException(String message) {
            super(message);
        }
    }
}