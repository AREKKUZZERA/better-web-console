package dev.webconsole.stats;

import dev.webconsole.config.PluginConfig;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

class HistoryTest {
    @TempDir Path temp;
    private final Logger logger = Logger.getAnonymousLogger();

    @Test
    void fullWindowEvictsOldEventsWithoutRewritingEveryTime() throws Exception {
        var config = new PluginConfig(new YamlConfiguration());
        var store = new PlayerActivityStore(temp.toFile(), logger, config);
        UUID id = UUID.randomUUID();
        try {
            store.recordJoin(UUID.randomUUID(), "Gone");
            store.recordLeave(id, "OldName");
            for (int i = 0; i < 9999; i++) store.recordCommand(id, "Player", "/say " + i);
            store.recordCommand(id, "Player", "/login secret");
            assertEquals(0, store.summaryJson().get("joins").getAsInt());
            assertEquals(0, store.summaryJson().get("leaves").getAsInt());
            assertEquals(10000, store.summaryJson().get("commands").getAsInt());
            assertEquals(1, store.knownPlayersJson(Set.of(), Set.of()).size());
            assertFalse(store.recentCommandsJson().toString().contains("secret"));
        } finally {
            store.shutdown();
        }
        var lines = Files.readAllLines(temp.resolve("player-command-history.tsv"));
        assertEquals(10002, lines.size());
        assertFalse(lines.getLast().contains("secret"));
        var reloaded = new PlayerActivityStore(temp.toFile(), logger, config);
        try {
            assertEquals(10000, reloaded.summaryJson().get("commands").getAsInt());
            assertEquals(10000, Files.readAllLines(temp.resolve("player-command-history.tsv")).size());
        } finally {
            reloaded.shutdown();
        }
    }

    @Test
    void downsamplingRetainsEndpointsAndHonorsRetentionAndRange() {
        var cfg = new YamlConfiguration();
        cfg.set("system-stats.history.retention-points", 300);
        cfg.set("system-stats.history.api-max-points", 120);
        var store = new ServerStatsHistoryStore(temp.toFile(), logger, new PluginConfig(cfg));
        try {
            for (int i = 0; i < 310; i++) store.record(i, 20, i, 1, 10, 1, 1, 1);
            var history = store.historyJson("all");
            var times = history.getAsJsonArray("timestamps");
            assertEquals(300, history.get("storedPoints").getAsInt());
            assertEquals(120, times.size());
            assertEquals(10, times.get(0).getAsInt());
            assertEquals(309, times.get(119).getAsInt());
            assertEquals(0, store.historyJson("1h").get("returnedPoints").getAsInt());
            store.record(System.currentTimeMillis(), 20, 42, 0, 0, 0, 0, 0);
            assertEquals(42, store.historyJson("1h").getAsJsonArray("ram").get(0).getAsInt());
        } finally {
            store.shutdown();
        }
    }
}
