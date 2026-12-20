package dev.webconsole.audit;

import dev.webconsole.util.SecureFiles;
import dev.webconsole.util.CommandPrivacy;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Writes audit entries asynchronously to plugins/Better-WebConsole/audit.log.
 * Each line: [YYYY-MM-DD HH:mm:ss] [ACTION] user@ip :: detail
 */
public class AuditLog {

    private static final DateTimeFormatter DT_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Logger log = Logger.getLogger("Better-WebConsole");
    private static final Pattern LINE_PATTERN = Pattern.compile("^\\[(.+?)] \\[(.+?)] (.*?)@(.*?) :: (.*)$");

    private final File logFile;
    private final BlockingQueue<String> queue = new LinkedBlockingQueue<>(10_000);
    private final Thread writerThread;
    private volatile boolean running = true;

    public AuditLog(File dataFolder) {
        this.logFile = new File(dataFolder, "audit.log");
        if (!dataFolder.exists()) dataFolder.mkdirs();
        this.writerThread = new Thread(this::writerLoop, "BWC-AuditLog");
        this.writerThread.setDaemon(true);
        this.writerThread.start();
    }

    public void log(String username, String ip, String action, String detail) {
        String ts   = LocalDateTime.now().format(DT_FMT);
        String line = "[" + ts + "] [" + action + "] " + username + "@" + ip + " :: " + detail;
        queue.offer(line.replace('\r', ' ').replace('\n', ' '));
    }

    public void logLogin(String username, String ip)  { log(username, ip, "LOGIN",   "authenticated"); }
    public void logLogout(String username, String ip) { log(username, ip, "LOGOUT",  "session ended"); }
    public void logFailed(String username, String ip) { log(username, ip, "FAIL",    "bad credentials"); }
    public void logCommand(String username, String ip, String cmd) { log(username, ip, "COMMAND", CommandPrivacy.redactCommand(cmd)); }
    public void logKick(String username, String ip, String target, String reason) {
        log(username, ip, "KICK", "target=" + target + " reason=" + reason);
    }
    public void logBan(String username, String ip, String target, String reason) {
        log(username, ip, "BAN", "target=" + target + " reason=" + reason);
    }

    public JsonArray recentJson(int limit) {
        return searchJson(limit, null, null, null, null);
    }

    public JsonArray searchJson(int limit, String query, String action, String username, String ip) {
        int safeLimit = Math.max(1, Math.min(500, limit));
        JsonArray arr = new JsonArray();
        if (!logFile.isFile()) return arr;

        boolean filtered = !(blank(query) && blank(action) && blank(username) && blank(ip));
        Deque<String> lines = new ArrayDeque<>(safeLimit);
        try (BufferedReader reader = Files.newBufferedReader(logFile.toPath(), StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (filtered && !matches(parseLine(line), query, action, username, ip)) continue;
                if (lines.size() >= safeLimit) lines.removeFirst();
                lines.addLast(line);
            }
        } catch (IOException e) {
            log.warning("[Better-WebConsole] Failed to read audit log: " + e.getMessage());
            return arr;
        }

        for (String line : lines) {
            arr.add(parseLine(line));
        }
        return arr;
    }

    public List<JsonObject> searchEntries(int limit, String query, String action, String username, String ip) {
        JsonArray json = searchJson(limit, query, action, username, ip);
        List<JsonObject> entries = new ArrayList<>(json.size());
        for (int i = 0; i < json.size(); i++) {
            if (json.get(i).isJsonObject()) entries.add(json.get(i).getAsJsonObject());
        }
        return entries;
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }

    private boolean matches(JsonObject entry, String query, String action, String username, String ip) {
        if (!contains(entry, "action", action)) return false;
        if (!contains(entry, "username", username)) return false;
        if (!contains(entry, "ip", ip)) return false;
        if (query == null || query.isBlank()) return true;

        String q = query.toLowerCase(Locale.ROOT);
        for (String key : List.of("timestamp", "action", "username", "ip", "detail", "raw")) {
            if (entry.has(key) && entry.get(key).getAsString().toLowerCase(Locale.ROOT).contains(q)) return true;
        }
        return false;
    }

    private boolean contains(JsonObject entry, String key, String expected) {
        if (expected == null || expected.isBlank()) return true;
        return entry.has(key) && entry.get(key).getAsString().toLowerCase(Locale.ROOT)
                .contains(expected.toLowerCase(Locale.ROOT));
    }

    private JsonObject parseLine(String line) {
        JsonObject obj = new JsonObject();
        obj.addProperty("raw", line);
        Matcher matcher = LINE_PATTERN.matcher(line);
        if (!matcher.matches()) return obj;

        obj.addProperty("timestamp", matcher.group(1));
        obj.addProperty("action", matcher.group(2));
        obj.addProperty("username", matcher.group(3));
        obj.addProperty("ip", matcher.group(4));
        String detail = matcher.group(5);
        if ("COMMAND".equals(matcher.group(2))) {
            detail = CommandPrivacy.redactCommand(detail);
            obj.addProperty("raw", line.substring(0, matcher.start(5)) + detail);
        }
        obj.addProperty("detail", detail);
        return obj;
    }

    private void writerLoop() {
        try (PrintWriter writer = new PrintWriter(new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(logFile, true), StandardCharsets.UTF_8)))) {
            SecureFiles.ownerOnlyFile(logFile.toPath());
            while (running || !queue.isEmpty()) {
                try {
                    String line = queue.poll(500, TimeUnit.MILLISECONDS);
                    if (line != null) { writer.println(line); writer.flush(); }
                } catch (InterruptedException e) {
                    if (!running && queue.isEmpty()) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        } catch (IOException e) {
            log.severe("[Better-WebConsole] Audit log error: " + e.getMessage());
        }
    }

    public void shutdown() {
        running = false;
        try {
            writerThread.join(2_000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
