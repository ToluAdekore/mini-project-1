package client;

import java.util.*;

public interface IMessageSerializer {
    String serialize(Object message);
    Object deserialize(String data);
}

// JSON-like simple serializer implementation
class JsonMessageSerializer implements IMessageSerializer {
    
    @Override
    public String serialize(Object message) {
        if (message instanceof Map) {
            return serializeMap((Map<?, ?>) message);
        } else if (message instanceof String) {
            return "string:" + message;
        } else if (message instanceof Integer) {
            return "int:" + message;
        } else {
            return "unknown:" + String.valueOf(message);
        }
    }
    
    @Override
    public Object deserialize(String data) {
        if (data.startsWith("map:")) {
            return deserializeMap(data.substring(4));
        } else if (data.startsWith("string:")) {
            return data.substring(7);
        } else if (data.startsWith("int:")) {
            return Integer.parseInt(data.substring(4));
        } else {
            return data;
        }
    }
    
    private String serializeMap(Map<?, ?> map) {
        StringBuilder sb = new StringBuilder("map:");
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (sb.length() > 4) {
                sb.append(";");
            }
            sb.append(entry.getKey()).append("=").append(entry.getValue());
        }
        return sb.toString();
    }
    
    private Map<String, String> deserializeMap(String data) {
        Map<String, String> map = new HashMap<>();
        String[] pairs = data.split(";");
        for (String pair : pairs) {
            String[] keyValue = pair.split("=", 2);
            if (keyValue.length == 2) {
                map.put(keyValue[0], keyValue[1]);
            }
        }
        return map;
    }
}