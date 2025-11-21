package client;

public class Messages {
    
    // Client → Monitor Messages
    public static String createGetPrimary() {
        return "GET_PRIMARY";
    }
    
    public static String createGetServers() {
        return "GET_SERVERS";
    }
    
    public static String createGetStats() {
        return "GET_STATS";
    }
    
    public static String createForcePrimary(int serverId) {
        return "FORCE_PRIMARY:" + serverId;
    }
    
    // Client → Server Messages
    public static String createPing() {
        return "PING";
    }
    
    public static String createProcess(String jobData) {
        return "PROCESS:" + jobData;
    }
    
    public static String createGetState() {
        return "GET_STATE";
    }
    
    public static String createGetStatsServer() {
        return "GET_STATS";
    }
    
    // Response Parsing
    public static boolean isPong(String response) {
        return response != null && response.startsWith("PONG");
    }
    
    public static boolean isResult(String response) {
        return response != null && response.startsWith("RESULT");
    }
    
    public static boolean isError(String response) {
        return response != null && response.startsWith("ERROR");
    }
    
    public static boolean isState(String response) {
        return response != null && response.startsWith("STATE");
    }
    
    public static boolean isStats(String response) {
        return response != null && response.startsWith("STATS");
    }
    
    public static String extractResult(String response) {
        if (response.startsWith("RESULT:")) {
            return response.substring(7);
        }
        return null;
    }
    
    public static String extractError(String response) {
        if (response.startsWith("ERROR:")) {
            return response.substring(6);
        }
        return null;
    }
    
    public static String extractState(String response) {
        if (response.startsWith("STATE:")) {
            return response.substring(6);
        }
        return null;
    }
    
    public static String extractStats(String response) {
        if (response.startsWith("STATS:")) {
            return response.substring(6);
        }
        return null;
    }
    
    // Server info parsing
    public static ServerInfo parseServerInfo(String response) {
        if (response.startsWith("PRIMARY:")) {
            String[] parts = response.split(":");
            if (parts.length >= 4) {
                return new ServerInfo(
                    Integer.parseInt(parts[1]),
                    parts[2],
                    Integer.parseInt(parts[3]),
                    true
                );
            }
        }
        return null;
    }
    
    public static class ServerInfo {
        public final int serverId;
        public final String host;
        public final int port;
        public final boolean isPrimary;
        
        public ServerInfo(int serverId, String host, int port, boolean isPrimary) {
            this.serverId = serverId;
            this.host = host;
            this.port = port;
            this.isPrimary = isPrimary;
        }
        
        @Override
        public String toString() {
            return String.format("Server#%d %s:%s [%s]", 
                serverId, host, port, isPrimary ? "PRIMARY" : "BACKUP");
        }
    }
}