package dev.webconsole.util;

import dev.webconsole.audit.AuditLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class CommandPrivacyTest {
    @Test
    void masksPasswordsInCommandsAliasesAndConsoleBacklog() {
        for (String command : new String[]{"/login secret", "/AuthMe:reg secret secret", "bwc passwd user secret",
                "!setup -> list && /Better-WebConsole:bwc ADDUSER admin secret", "webconsole createuser user secret"}) {
            assertFalse(CommandPrivacy.redactCommand(command).contains("secret"));
        }
        assertFalse(CommandPrivacy.redactLog("[INFO] Alice issued server command: /l secret").contains("secret"));
        assertEquals("/list", CommandPrivacy.redactCommand("/list"));
        assertEquals("bwc listusers", CommandPrivacy.redactCommand("bwc listusers"));
    }

    @Test
    void auditMasksBothNewAndLegacyCommandDetails(@TempDir Path temp) throws Exception {
        Path file = temp.resolve("audit.log");
        Files.writeString(file, "[2026-01-01 11:00:00] [COMMAND] admin@local :: /bwc adduser name secret\n");
        var audit = new AuditLog(temp.toFile());
        audit.logCommand("admin", "local", "bwconsole password name newsecret");
        audit.logFailed("name\nextra", "local");
        audit.shutdown();
        var rows = audit.recentJson(10);
        assertEquals(3, rows.size());
        assertFalse(rows.toString().contains("secret"));
        assertFalse(Files.readString(file).contains("newsecret"));
    }
}
