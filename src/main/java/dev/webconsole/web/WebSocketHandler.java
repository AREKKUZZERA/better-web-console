package dev.webconsole.web;

import com.google.gson.JsonObject;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class WebSocketHandler {

    private final Set<ConsoleWebSocket> sockets = ConcurrentHashMap.newKeySet();

    public void register(ConsoleWebSocket socket)   { sockets.add(socket); }
    public void unregister(ConsoleWebSocket socket) { sockets.remove(socket); }

    /** Broadcast a raw log line to all connected clients. */
    public void broadcast(String line) {
        if (sockets.isEmpty()) return;
        JsonObject msg = new JsonObject();
        msg.addProperty("type", "log");
        msg.addProperty("line", line);
        String payload = msg.toString();

        for (ConsoleWebSocket s : sockets) {
            try { s.sendPayload(payload); } catch (Exception ignored) {}
        }
    }

    /** Push updated stats to all connected clients. */
    public void broadcastStats(JsonObject stats) {
        String full = null;
        String compact = null;
        for (ConsoleWebSocket socket : sockets) {
            try {
                if (socket.canReuseActivity(stats)) {
                    if (compact == null) compact = statsPayload(stats, true);
                    socket.sendPayload(compact);
                } else {
                    if (full == null) full = statsPayload(stats, false);
                    socket.sendFullStats(full, stats);
                }
            } catch (Exception ignored) {
                socket.resetActivity();
            }
        }
    }

    static String statsPayload(JsonObject stats, boolean reuseActivity) {
        JsonObject message = new JsonObject();
        stats.entrySet().forEach(entry -> message.add(entry.getKey(), entry.getValue()));
        message.addProperty("type", "stats");
        if (reuseActivity) {
            message.addProperty("reuseActivity", true);
            message.remove("playerEvents");
            message.remove("playerCommands");
            message.remove("playerActivityDays");
            message.remove("playerActivitySummary");
        }
        return message.toString();
    }

    public int getConnectionCount() { return sockets.size(); }
}
