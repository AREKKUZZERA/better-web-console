package dev.webconsole.auth;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SessionManagerTest {

    @TempDir
    Path tempDir;

    @Test
    void sessionsReportIdleExpiryWhenIdleExpiresFirst() {
        SessionManager manager = new SessionManager(60, 120, null);
        try {
            String token = manager.createSession("admin", "127.0.0.1");

            JsonObject session = manager.sessionsJson(manager.validateSession(token)).get(0).getAsJsonObject();

            assertEquals(
                    session.get("lastSeenAt").getAsLong() + 60L * 60_000L,
                    session.get("expiresAt").getAsLong());
        } finally {
            manager.shutdown();
        }
    }

    @Test
    void loadFromDiskSkipsSessionsPastAbsoluteLifetime() throws Exception {
        Path sessionsFile = tempDir.resolve("sessions.tsv");
        long now = System.currentTimeMillis();
        long createdAt = now - 121L * 60_000L;
        Files.writeString(sessionsFile,
                "legacy-token\tadmin\t127.0.0.1\t" + createdAt + "\t" + now + "\n",
                StandardCharsets.UTF_8);

        SessionManager manager = new SessionManager(60, 120, sessionsFile);
        try {
            assertNull(manager.validateSession("legacy-token"));
            assertEquals(0, manager.getActiveSessionCount());
        } finally {
            manager.shutdown();
        }
    }

    @Test
    void revocationIsScopedToOtherSessionsAndSurvivesRestart() {
        Path path = tempDir.resolve("sessions.tsv");
        SessionManager manager = new SessionManager(60, path);
        String currentToken = manager.createSession("admin", "local");
        String secondToken = manager.createSession("admin", "mobile");
        String foreignToken = manager.createSession("bob", "local");
        var current = manager.validateSession(currentToken);
        var second = manager.validateSession(secondToken);
        var foreign = manager.validateSession(foreignToken);
        try {
            var rows = manager.sessionsJson(current);
            assertFalse(rows.toString().contains(secondToken));
            assertFalse(rows.toString().contains("sha256:"));
            String id = null;
            for (var row : rows) {
                JsonObject item = row.getAsJsonObject();
                if (item.get("remoteIp").getAsString().equals("mobile")) {
                    id = item.get("revokeId").getAsString();
                } else {
                    assertFalse(item.has("revokeId"));
                    assertEquals(item.get("username").getAsString().equals("admin"), item.get("current").getAsBoolean());
                }
            }
            assertNotNull(id);
            assertNull(manager.validateSession(id));
            assertEquals(0, manager.revokeOtherSessions(foreign, id));
            assertEquals(1, manager.revokeOtherSessions(current, id));
            assertFalse(manager.isActive(second));
            assertEquals(0, manager.revokeOtherSessions(current, id));
            manager.createSession("ADMIN", "another");
            assertEquals(0, manager.revokeOtherSessions(second, "others"));
            assertEquals(1, manager.revokeOtherSessions(current, "others"));
            assertTrue(manager.isActive(current));
            assertTrue(manager.isActive(foreign));
        } finally {
            manager.shutdown();
        }
        SessionManager restored = new SessionManager(60, path);
        try {
            assertNull(restored.validateSession(secondToken));
            assertEquals(2, restored.getActiveSessionCount());
        } finally {
            restored.shutdown();
        }
    }
}
