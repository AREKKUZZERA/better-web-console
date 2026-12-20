package dev.webconsole.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.webconsole.auth.SessionManager;
import org.eclipse.jetty.websocket.api.RemoteEndpoint;
import org.eclipse.jetty.websocket.api.Session;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WebSocketHandlerTest {
    @Test
    void compactUpdatesAreOptInAndStopWhenRevoked() throws Exception {
        var manager = new SessionManager(60, null);
        var handler = new WebSocketHandler();
        try {
            String token = manager.createSession("admin", "local");
            var compact = new ArrayList<String>();
            var legacy = new ArrayList<String>();
            attach(handler, manager, token, true, compact);
            attach(handler, manager, token, false, legacy);
            var stats = new JsonObject();
            stats.add("playerEvents", new JsonArray());
            stats.add("playerCommands", new JsonArray());
            stats.add("playerActivityDays", new JsonArray());
            stats.add("playerActivitySummary", new JsonObject());
            stats.addProperty("tps", 20);
            handler.broadcastStats(stats);
            var next = new JsonObject();
            stats.entrySet().forEach(entry -> next.add(entry.getKey(), entry.getValue()));
            next.addProperty("tps", 19);
            handler.broadcastStats(next);
            assertFalse(next.has("type"));
            assertTrue(compact.getFirst().contains("playerEvents"));
            assertTrue(legacy.getLast().contains("playerEvents"));
            var update = JsonParser.parseString(compact.getLast()).getAsJsonObject();
            assertTrue(update.get("reuseActivity").getAsBoolean());
            assertEquals(19, update.get("tps").getAsInt());
            assertFalse(update.has("playerActivityDays"));
            handler.broadcastStats(next.deepCopy());
            assertTrue(compact.getLast().contains("playerActivityDays"));

            manager.invalidateSession(token);
            handler.broadcast("private");
            assertEquals(0, handler.getConnectionCount());
            assertEquals(3, compact.size());
            assertEquals(3, legacy.size());
        } finally {
            manager.shutdown();
        }
    }

    private void attach(WebSocketHandler handler, SessionManager manager, String token,
                        boolean compact, List<String> sent) throws Exception {
        var socket = new ConsoleWebSocket(null, manager, null, handler, token, manager.validateSession(token), compact);
        var loader = getClass().getClassLoader();
        var remote = Proxy.newProxyInstance(loader, new Class<?>[]{RemoteEndpoint.class}, (proxy, method, args) -> {
            if ("sendString".equals(method.getName())) sent.add((String) args[0]);
            return null;
        });
        var connection = Proxy.newProxyInstance(loader, new Class<?>[]{Session.class}, (proxy, method, args) ->
                switch (method.getName()) {
                    case "isOpen" -> true;
                    case "getRemote" -> remote;
                    default -> null;
                });
        var field = ConsoleWebSocket.class.getDeclaredField("wsSession");
        field.setAccessible(true);
        field.set(socket, connection);
        handler.register(socket);
    }
}
