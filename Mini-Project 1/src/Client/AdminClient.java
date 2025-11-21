package client;

import java.io.*;
import java.net.*;
import java.util.*;

public class AdminClient {
    private String monitorHost;
    private int monitorPort;
    private Scanner scanner;
    
    public AdminClient(String monitorHost, int monitorPort) {
        this.monitorHost = monitorHost;
        this.monitorPort = monitorPort;
        this.scanner = new Scanner(System.in);
    }
    
    public void start() {
        System.out.println("🛠️  Primary-Backup SRMS Admin Console");
        System.out.println("=====================================");
        
        while (true) {
            printMenu();
            System.out.print("Enter choice: ");
            String choice = scanner.nextLine().trim();
            
            switch (choice) {
                case "1":
                    listServers();
                    break;
                case "2":
                    getSystemStats();
                    break;
                case "3":
                    forcePrimaryPromotion();
                    break;
                case "4":
                    sendCustomCommand();
                    break;
                case "5":
                    testFailoverScenario();
                    break;
                case "6":
                    monitorHeartbeats();
                    break;
                case "0":
                    System.out.println("👋 Exiting admin console.");
                    return;
                default:
                    System.out.println("❌ Invalid choice. Please try again.");
            }
            
            System.out.println();
        }
    }
    
    private void printMenu() {
        System.out.println("\nAdmin Menu:");
        System.out.println("1. List all servers");
        System.out.println("2. Get system statistics");
        System.out.println("3. Force primary promotion");
        System.out.println("4. Send custom command");
        System.out.println("5. Test failover scenario");
        System.out.println("6. Monitor heartbeats (real-time)");
        System.out.println("0. Exit");
    }
    
    private void listServers() {
        try (Socket socket = new Socket(monitorHost, monitorPort);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            
            socket.setSoTimeout(5000);
            out.println("GET_SERVERS");
            String response = in.readLine();
            
            if (response != null && response.startsWith("SERVERS:")) {
                System.out.println("\n🖥️  Server List:");
                System.out.println("================");
                
                String[] servers = response.substring(8).split(";");
                for (String server : servers) {
                    if (!server.isEmpty()) {
                        String[] parts = server.split(":");
                        if (parts.length >= 5) {
                            String status = parts.length >= 6 ? parts[5] : "UNKNOWN";
                            System.out.printf("Server #%s: %s:%s [%s] - %s%n", 
                                parts[0], parts[1], parts[2], parts[3], status);
                        }
                    }
                }
            } else {
                System.out.println("❌ Failed to get server list: " + response);
            }
            
        } catch (IOException e) {
            System.out.println("❌ Error listing servers: " + e.getMessage());
        }
    }
    
    private void getSystemStats() {
        try (Socket socket = new Socket(monitorHost, monitorPort);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            
            socket.setSoTimeout(5000);
            out.println("GET_STATS");
            String response = in.readLine();
            
            if (response != null && response.startsWith("STATS:")) {
                System.out.println("\n📈 System Statistics:");
                System.out.println("====================");
                
                String[] stats = response.substring(6).split(":");
                for (String stat : stats) {
                    String[] keyValue = stat.split("=");
                    if (keyValue.length == 2) {
                        System.out.printf("%-15s: %s%n", keyValue[0], keyValue[1]);
                    }
                }
            } else {
                System.out.println("❌ Failed to get statistics: " + response);
            }
            
        } catch (IOException e) {
            System.out.println("❌ Error getting statistics: " + e.getMessage());
        }
    }
    
    private void forcePrimaryPromotion() {
        try {
            System.out.print("Enter server ID to promote to primary: ");
            String input = scanner.nextLine().trim();
            int serverId = Integer.parseInt(input);
            
            try (Socket socket = new Socket(monitorHost, monitorPort);
                 PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
                
                socket.setSoTimeout(5000);
                out.println("FORCE_PRIMARY:" + serverId);
                String response = in.readLine();
                
                if (response != null && response.startsWith("FORCE_PRIMARY_ACK:")) {
                    System.out.println("✅ Successfully forced server " + serverId + " to become primary");
                } else {
                    System.out.println("❌ Failed to force promotion: " + response);
                }
                
            } catch (IOException e) {
                System.out.println("❌ Error forcing promotion: " + e.getMessage());
            }
            
        } catch (NumberFormatException e) {
            System.out.println("❌ Invalid server ID. Please enter a number.");
        }
    }
    
    private void sendCustomCommand() {
        System.out.println("\nAvailable commands:");
        System.out.println("GET_PRIMARY, GET_SERVERS, GET_STATS, FORCE_PRIMARY:<server_id>");
        System.out.print("Enter command: ");
        String command = scanner.nextLine().trim();
        
        try (Socket socket = new Socket(monitorHost, monitorPort);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            
            socket.setSoTimeout(5000);
            out.println(command);
            String response = in.readLine();
            
            System.out.println("📨 Response: " + (response != null ? response : "NULL"));
            
        } catch (IOException e) {
            System.out.println("❌ Error sending command: " + e.getMessage());
        }
    }
    
    private void testFailoverScenario() {
        System.out.println("\n🧪 Failover Test Scenario");
        System.out.println("=========================");
        
        // Step 1: Get current primary
        try (Socket socket = new Socket(monitorHost, monitorPort);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
            
            socket.setSoTimeout(5000);
            out.println("GET_PRIMARY");
            String primaryResponse = in.readLine();
            
            if (primaryResponse != null && primaryResponse.startsWith("PRIMARY:")) {
                String[] parts = primaryResponse.split(":");
                int currentPrimary = Integer.parseInt(parts[1]);
                
                System.out.println("✅ Current primary: Server #" + currentPrimary);
                System.out.println("💡 Now kill this primary using: ./scripts/kill-primary.sh");
                System.out.println("📊 Monitor the logs to observe automatic failover");
                System.out.println("🔄 The backup with lowest ID should automatically promote");
                
            } else {
                System.out.println("❌ No primary found. System may be in failed state.");
            }
            
        } catch (IOException e) {
            System.out.println("❌ Error testing failover scenario: " + e.getMessage());
        }
    }
    
    private void monitorHeartbeats() {
        System.out.println("\n📡 Starting heartbeat monitoring (10 seconds)...");
        System.out.println("Press Ctrl+C to stop monitoring");
        
        long endTime = System.currentTimeMillis() + 10000;
        int updates = 0;
        
        while (System.currentTimeMillis() < endTime) {
            try (Socket socket = new Socket(monitorHost, monitorPort);
                 PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
                 BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {
                
                socket.setSoTimeout(2000);
                out.println("GET_SERVERS");
                String response = in.readLine();
                
                if (response != null) {
                    updates++;
                    System.out.printf("\r🫀 Heartbeat update #%d: %s", updates, 
                                     response.length() > 50 ? response.substring(0, 50) + "..." : response);
                }
                
                Thread.sleep(1000);
            } catch (Exception e) {
                System.out.printf("\r❌ Monitoring error: %s", e.getMessage());
            }
        }
        
        System.out.println("\n✅ Monitoring completed. " + updates + " updates received.");
    }
    
    public static void main(String[] args) {
        if (args.length != 2) {
            System.out.println("Usage: java client.AdminClient <monitor_host> <monitor_port>");
            System.out.println("Example: java client.AdminClient 127.0.0.1 9100");
            return;
        }
        
        String monitorHost = args[0];
        int monitorPort = Integer.parseInt(args[1]);
        
        AdminClient admin = new AdminClient(monitorHost, monitorPort);
        admin.start();
    }
}