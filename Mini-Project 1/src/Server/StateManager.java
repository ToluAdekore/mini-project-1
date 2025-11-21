package server;

import java.util.*;
import java.util.concurrent.*;

public class StateManager {
    private int serverId;
    private Map<String, String> state;
    private int version;
    
    public StateManager(int serverId) {
        this.serverId = serverId;
        this.state = new ConcurrentHashMap<>();
        this.version = 0;
        initializeDefaultState();
    }
    
    private void initializeDefaultState() {
        state.put("server_id", String.valueOf(serverId));
        state.put("startup_time", String.valueOf(System.currentTimeMillis()));
        state.put("processed_jobs", "0");
        state.put("status", "INITIAL");
    }
    
    public void updateState(String newState) {
        version++;
        
        // Parse state string (format: "key1=value1,key2=value2")
        String[] pairs = newState.split(",");
        for (String pair : pairs) {
            String[] keyValue = pair.split("=", 2);
            if (keyValue.length == 2) {
                state.put(keyValue[0].trim(), keyValue[1].trim());
            }
        }
        
        state.put("last_update", String.valueOf(System.currentTimeMillis()));
        state.put("version", String.valueOf(version));
        
        System.out.println("📊 Server " + serverId + " state updated to v" + version + ": " + getCurrentState());
    }
    
    public void applyState(String stateData) {
        if (stateData != null && !stateData.isEmpty()) {
            System.out.println("🔄 Server " + serverId + " applying state: " + stateData);
            updateState(stateData);
        }
    }
    
    public String getCurrentState() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : state.entrySet()) {
            if (sb.length() > 0) {
                sb.append(",");
            }
            sb.append(entry.getKey()).append("=").append(entry.getValue());
        }
        return sb.toString();
    }
    
    public int getVersion() {
        return version;
    }
    
    public String getStateValue(String key) {
        return state.get(key);
    }
    
    public void setState(String key, String value) {
    if (key != null && value != null) {
        state.put(key, value);
        version++;
        state.put("last_update", String.valueOf(System.currentTimeMillis()));
        state.put("version", String.valueOf(version));
        System.out.println("📝 Server " + serverId + " set " + key + " = " + value + " (v" + version + ")");
    }
}
}