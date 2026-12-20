package dev.webconsole.auth;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.webconsole.util.SecureFiles;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Manages cryptographically secure session tokens.
 * Tokens are 256-bit random values and are persisted so reconnects survive a server restart.
 */
public class SessionManager {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int TOKEN_BYTES = 32; // 256 bits
    private static final long REFRESH_PERSIST_INTERVAL_MS = 60_000L;

    private final Map<String, Session> sessions = new ConcurrentHashMap<>();
    private final int sessionTimeoutMinutes;
    private final int sessionMaxLifetimeMinutes;
    private final ScheduledExecutorService cleaner;
    private final Path storageFile;
    private boolean loadedLegacyTokens;

    public SessionManager(int sessionTimeoutMinutes, Path storageFile) {
        this(sessionTimeoutMinutes, Math.max(sessionTimeoutMinutes, 12 * 60), storageFile);
    }

    public SessionManager(int sessionTimeoutMinutes, int sessionMaxLifetimeMinutes, Path storageFile) {
        this.sessionTimeoutMinutes = sessionTimeoutMinutes;
        this.sessionMaxLifetimeMinutes = Math.max(sessionTimeoutMinutes, sessionMaxLifetimeMinutes);
        this.storageFile = storageFile;
        loadFromDisk();
        if (loadedLegacyTokens) persistQuietly();
        this.cleaner = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Better-WebConsole-SessionCleaner");
            t.setDaemon(true);
            return t;
        });
        cleaner.scheduleAtFixedRate(this::purgeExpired, 5, 5, TimeUnit.MINUTES);
    }

    public String createSession(String username, String remoteIp) {
        byte[] tokenBytes = new byte[TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(tokenBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        long now = System.currentTimeMillis();
        String key = hashToken(token);
        sessions.put(key, new Session(key, username, remoteIp, now, now));
        persistQuietly();
        return token;
    }

    public Session validateSession(String token) {
        if (token == null || token.isBlank()) return null;
        String tokenHash = hashToken(token);
        Session session = sessions.get(tokenHash);
        if (session == null) return null;

        long now = System.currentTimeMillis();
        if (isExpired(session, now)) {
            sessions.remove(tokenHash);
            persistQuietly();
            return null;
        }

        if (session.refreshActivity(now)) {
            persistQuietly();
        }
        return session;
    }

    public void invalidateSession(String token) {
        if (token == null) return;
        if (sessions.remove(hashToken(token)) != null) persistQuietly();
    }

    public void invalidateAllSessions(String username) {
        if (username == null || username.isBlank()) return;
        boolean changed = sessions.entrySet().removeIf(e -> e.getValue().getUsername().equalsIgnoreCase(username));
        if (changed) persistQuietly();
    }

    public int getActiveSessionCount() {
        purgeExpired();
        return sessions.size();
    }

    /** Passive WebSocket traffic must never extend the idle timeout. */
    public boolean isActive(Session session) {
        return session != null && sessions.get(session.key) == session && !isExpired(session, System.currentTimeMillis());
    }

    public int revokeOtherSessions(Session current, String target) {
        if (!isActive(current) || target == null || target.isBlank()) return 0;
        int removed = 0;
        for (Session candidate : sessions.values()) {
            if (candidate == current || !candidate.username.equalsIgnoreCase(current.username)) continue;
            if (!"others".equals(target) && !candidate.id.equals(target)) continue;
            if (sessions.remove(candidate.key, candidate)) removed++;
        }
        if (removed > 0) persistQuietly();
        return removed;
    }

    public JsonArray sessionsJson(Session current) {
        purgeExpired();
        JsonArray arr = new JsonArray();
        long now = System.currentTimeMillis();
        for (Session session : sessions.values()) {
            JsonObject obj = new JsonObject();
            obj.addProperty("current", session == current);
            if (session != current && session.username.equalsIgnoreCase(current.username)) {
                obj.addProperty("revokeId", session.id);
            }
            obj.addProperty("username", session.getUsername());
            obj.addProperty("remoteIp", session.getRemoteIp());
            obj.addProperty("createdAt", session.getCreatedAt());
            obj.addProperty("lastSeenAt", session.getLastActivity());
            long expiresAt = expiresAt(session);
            obj.addProperty("expiresAt", expiresAt);
            obj.addProperty("expiresInSeconds", Math.max(0L, (expiresAt - now) / 1000L));
            arr.add(obj);
        }
        return arr;
    }

    private void purgeExpired() {
        long now = System.currentTimeMillis();
        boolean changed = sessions.entrySet().removeIf(e -> isExpired(e.getValue(), now));
        if (changed) persistQuietly();
    }

    public void shutdown() {
        cleaner.shutdownNow();
        persistQuietly();
        sessions.clear();
    }

    private void loadFromDisk() {
        if (storageFile == null || !Files.exists(storageFile)) return;
        try {
            long now = System.currentTimeMillis();
            for (String line : Files.readAllLines(storageFile, StandardCharsets.UTF_8)) {
                if (line.isBlank()) continue;
                String[] parts = line.split("\\t", 5);
                if (parts.length != 5) continue;
                String tokenHash = normalizeStoredToken(parts[0]);
                if (!parts[0].startsWith("sha256:")) loadedLegacyTokens = true;
                String username = unescape(parts[1]);
                String remoteIp = unescape(parts[2]);
                long createdAt = parseLong(parts[3], 0L);
                long lastActivity = parseLong(parts[4], createdAt);
                if (tokenHash.isBlank() || username.isBlank()) continue;
                Session session = new Session(tokenHash, username, remoteIp, createdAt, lastActivity);
                if (isExpired(session, now)) continue;
                sessions.put(tokenHash, session);
            }
        } catch (Exception ignored) {
        }
    }

    private synchronized void persistQuietly() {
        if (storageFile == null) return;
        try {
            Files.createDirectories(storageFile.getParent());
            Path tempFile = storageFile.resolveSibling(storageFile.getFileName() + ".tmp");
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<String, Session> entry : sessions.entrySet()) {
                Session s = entry.getValue();
                sb.append(entry.getKey()).append('\t')
                  .append(escape(s.getUsername())).append('\t')
                  .append(escape(s.getRemoteIp())).append('\t')
                  .append(s.getCreatedAt()).append('\t')
                  .append(s.getLastActivity()).append('\n');
            }
            Files.writeString(tempFile, sb.toString(), StandardCharsets.UTF_8);
            Files.move(tempFile, storageFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            SecureFiles.ownerOnlyFile(storageFile);
            sessions.values().forEach(Session::markPersisted);
        } catch (IOException e) {
            System.getLogger(SessionManager.class.getName()).log(System.Logger.Level.WARNING, "Cannot persist sessions", e);
        }
    }

    private static String escape(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n");
    }

    private static String unescape(String value) {
        if (value == null || value.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        boolean escaping = false;
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (escaping) {
                if (ch == 't') sb.append('\t');
                else if (ch == 'n') sb.append('\n');
                else sb.append(ch);
                escaping = false;
            } else if (ch == '\\') {
                escaping = true;
            } else {
                sb.append(ch);
            }
        }
        if (escaping) sb.append('\\');
        return sb.toString();
    }

    private static long parseLong(String value, long fallback) {
        try {
            return Long.parseLong(value);
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private boolean isExpired(Session session, long now) {
        return now - session.getLastActivity() > minutesToMillis(sessionTimeoutMinutes)
                || now - session.getCreatedAt() > minutesToMillis(sessionMaxLifetimeMinutes);
    }

    private long expiresAt(Session session) {
        return Math.min(
                session.getLastActivity() + minutesToMillis(sessionTimeoutMinutes),
                session.getCreatedAt() + minutesToMillis(sessionMaxLifetimeMinutes));
    }

    private static long minutesToMillis(int minutes) {
        return (long) Math.max(1, minutes) * 60_000L;
    }

    private static String normalizeStoredToken(String stored) {
        if (stored == null || stored.isBlank()) return "";
        if (stored.startsWith("sha256:")) return stored;
        return hashToken(stored);
    }

    private static String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return "sha256:" + Base64.getUrlEncoder().withoutPadding().encodeToString(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    public static class Session {
        private final String username;
        private final String remoteIp;
        private final long createdAt;
        private volatile long lastActivity;
        private volatile long lastPersistedActivity;

        private final String key;
        private final String id = UUID.randomUUID().toString();

        private Session(String key, String username, String remoteIp, long createdAt, long lastActivity) {
            this.key = key;
            this.username = username;
            this.remoteIp = remoteIp == null ? "" : remoteIp;
            this.createdAt = createdAt;
            this.lastActivity = lastActivity;
            this.lastPersistedActivity = lastActivity;
        }

        public boolean refreshActivity(long now) {
            this.lastActivity = now;
            return now - lastPersistedActivity >= REFRESH_PERSIST_INTERVAL_MS;
        }

        private void markPersisted() {
            this.lastPersistedActivity = lastActivity;
        }

        public String getUsername() { return username; }
        public String getRemoteIp() { return remoteIp; }
        public long getCreatedAt() { return createdAt; }
        public long getLastActivity() { return lastActivity; }
    }
}
