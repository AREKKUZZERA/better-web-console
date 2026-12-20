# Better-WebConsole

Secure browser console and admin dashboard for Paper-compatible servers.

Supported server lines:

- Paper/Purpur `1.21` - `1.21.11`: use the `1.21.X` jar.
- Paper/Purpur `26.1`, `26.1.1`, and `26.1.2`: use the matching versioned jar.
- Paper/Purpur `26.2` and `26.3`: use the matching versioned jar.
- Experimental targets `26.4` and `26.4.1`: each jar is built against the corresponding alpha Paper API. Test on a staging server first.

## Features

### Web Console

- Embedded Jetty web server with one built-in React/Vite web UI.
- Live console log streaming over WebSocket with buffered history for new sessions.
- Console command execution through the server command map, including commands from plugins such as CMI.
- Command history, severity filters, log export and clear action in the browser.
- Search visible logs with Ctrl+F or Cmd+F. Enter and Shift+Enter move between matches.
- Pause the display while inspecting output. The browser keeps the newest 3,000 pending lines, and the server keeps logging.
- Configurable web aliases through `!alias`, including chained aliases with `&&`.
- Audit log for auth events, command execution, player actions, config saves and log exports.
- Searchable audit table with action/user/IP filters and CSV/JSON export.

### Dashboard

- Desktop-focused two-column dashboard layout for server administration.
- Server health: TPS, JVM heap, online players, worlds, loaded chunks, entities and session errors.
- Machine health: host CPU load, Java process CPU load, physical RAM, server disk usage and JVM thread counts.
- Performance history charts for TPS, JVM RAM, online players and host CPU.
- Live chart samples update from the stats stream every second; longer ranges load from persisted history.
- Machine details: CPU model, cores/threads, memory, disk mount, OS, Java runtime, PID and JVM uptime.
- Analytics blocks for log levels, per-world chunks/entities and recent activity.
- Compatibility diagnostics for BWC, Java and supported Paper/Purpur server lines.
- Error grouping for recent console ERROR/SEVERE/exception lines.
- Centered dashboard panels with responsive mobile layouts.
- Player list with quick kick, ban, message, gamemode and teleport actions using vanilla/Paper commands.
- Offline player list loads through a paged API so large player histories do not bloat every stats update.
- Player profile drawer with UUID, location, gamemode, health and recent activity for online players.
- Player join, leave and command history grouped by day, drawn from the latest 10,000 events.
- Player activity summaries and top active players in the dashboard.
- Active session list with sign-in time, IP, last activity and time remaining. You can sign out one or all other sessions of your own account. Revocations are recorded as REVOKE when auditing is enabled.
- Web config editor for aliases, blocked commands, logging and system stats settings.

### Security

- Web users stored in `plugins/Better-WebConsole/users.dat` with BCrypt hashes.
- HttpOnly + SameSite session cookies, optional Secure cookies for HTTPS reverse proxies.
- CSRF protection for login.
- IP whitelist with CIDR support.
- Login lockout and command rate limit.
- Optional command block list for dangerous console commands.

## Build

Requirements:

- JDK 25 for the full build.
- Maven 3.9+.
- Node.js 22+ and npm when rebuilding frontend assets from source.

All produced plugin jars use Java 21 bytecode. The 26.x modules compile against pinned Paper API builds using JDK 25.
Published plugin jars contain prebuilt static frontend assets. Node.js is only needed for source builds.

```bash
npm --prefix frontend ci
npm --prefix frontend run typecheck
mvn clean package
```

Output:

```text
target/bwc-2.5-paper-1.21.X.jar
target/bwc-2.5-paper-26.1.jar
target/bwc-2.5-paper-26.1.1.jar
target/bwc-2.5-paper-26.1.2.jar
target/bwc-2.5-paper-26.2.jar
target/bwc-2.5-paper-26.3.jar
target/bwc-2.5-paper-26.4.jar
target/bwc-2.5-paper-26.4.1.jar
```

Install only one jar, matching your server version. The 26.1 variants share a build. The 26.3, 26.4 and 26.4.1 modules compile and test independently with their own `api-version` in `plugin.yml`.

## First Setup

1. Put the correct `bwc-...jar` into the server `plugins/` folder.
2. Start the server once to generate `plugins/Better-WebConsole/config.yml`.
3. Create a web user:

```text
/bwc adduser admin YourStrongPassword123
```

4. Open:

```text
http://your-server-ip:4242
```

Production recommendation: bind to `127.0.0.1` and expose the panel through Nginx, Caddy, a VPN or a tunnel with HTTPS.

## Reverse Proxy / HTTPS

Recommended production settings:

```yaml
web:
  bind-address: "127.0.0.1"

security:
  secure-cookies: true
```

Use `secure-cookies: true` only when admins open the panel through HTTPS.

### Nginx

```nginx
map $http_upgrade $connection_upgrade {
    default upgrade;
    '' close;
}

server {
    listen 443 ssl http2;
    server_name bwc.example.com;

    ssl_certificate /etc/letsencrypt/live/bwc.example.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/bwc.example.com/privkey.pem;

    location / {
        proxy_pass http://127.0.0.1:4242;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection $connection_upgrade;
        proxy_read_timeout 1h;
    }
}
```

### Caddy

```caddyfile
bwc.example.com {
    reverse_proxy 127.0.0.1:4242
}
```

### Cloudflare Tunnel

```yaml
tunnel: <tunnel-uuid>
credentials-file: /etc/cloudflared/<tunnel-uuid>.json

ingress:
  - hostname: bwc.example.com
    service: http://127.0.0.1:4242
  - service: http_status:404
```

Reference docs: [Nginx WebSocket proxying](https://nginx.org/en/docs/http/websocket.html), [Caddy reverse_proxy](https://caddyserver.com/docs/caddyfile/directives/reverse_proxy), [Cloudflare Tunnel routing](https://developers.cloudflare.com/tunnel/routing/).

## Commands

Main command aliases: `/betterwebconsole`, `/bwc`, `/webconsole`, `/bwconsole`, `/betterconsole`.

Permission: `betterwebconsole.admin` (default: op).

| Command | Description |
| --- | --- |
| `/bwc status` | Show web server, user, session and config status |
| `/bwc reload` | Reload config values that do not require web server restart |
| `/bwc adduser <user> <password>` | Add a web user |
| `/bwc removeuser <user>` | Remove a web user and invalidate sessions |
| `/bwc listusers` | List web users |
| `/bwc setpassword <user> <new-password>` | Change password and invalidate sessions |
| `/bwc logoutall <user>` | Invalidate active sessions for a user |

Extra command aliases: `useradd`, `createuser`, `deluser`, `deleteuser`, `users`, `passwd`, `password`, `killsessions`.

## Configuration

The default config is intentionally small and only contains implemented behavior.

```yaml
web:
  port: 4242
  bind-address: "0.0.0.0"
  log-buffer-size: 1000

security:
  session-timeout-minutes: 60
  session-max-lifetime-minutes: 720
  max-login-attempts: 5
  lockout-duration-minutes: 15
  command-rate-limit-per-minute: 30
  ip-whitelist: []
  secure-cookies: false

logging:
  log-commands: true
  log-auth: true
  audit-log: true

system-stats:
  # Adds host CPU, machine RAM, disk, OS and JVM details to the dashboard.
  enabled: true

  # OS-level polling interval for dashboard machine details.
  # CPU chart samples still update every second.
  update-interval-seconds: 1

  # Reports disk usage for the Minecraft server folder.
  show-disk: true

  history:
    # Maximum stored stat points. At the default 1 second write interval this is 24 hours.
    retention-points: 86400

    # Maximum points returned by /api/stats/history after server-side downsampling.
    api-max-points: 720

    # How often TPS/RAM/CPU/player stats are appended to disk.
    write-interval-seconds: 1

    # Flushes stat history after this many appended points.
    flush-batch-size: 30

player-activity:
  # Flushes player activity history after this many join/leave/command events.
  flush-batch-size: 30

  # Rebuilds grouped activity and known-player summaries for the dashboard.
  cache-seconds: 5

  # Rebuilds offline player search data less often because it can be large.
  offline-cache-seconds: 60

  # Maximum offline players returned by /api/players/offline in one page.
  offline-max-api-limit: 120

commands:
  blocked: []
  aliases:
    tps: "tps"
    list: "list"
    save: "save-all"
    day: "time set day"
    night: "time set night"
    clear-weather: "weather clear"
```

`system-stats` can be disabled if the host does not allow OS-level metrics or if you only need Minecraft/JVM data.

Player activity history is stored in:

```text
plugins/Better-WebConsole/player-command-history.tsv
```

The in-memory history keeps the last 10,000 join, leave and command events. Disk compaction runs after 500 evictions or at startup when the file exceeds this limit. The web UI loads a bounded recent day window so large history files do not flood the browser.

Use `commands.blocked` to prevent risky commands from web access, for example:

```yaml
commands:
  blocked: ["stop", "restart", "op", "deop"]
```

Use an alias by typing `!name` in the web console. Aliases can chain up to 10 commands with `&&`.

`/bwc reload` updates aliases, logging, system stats settings and command block rules. Restart the Minecraft server after changing `web.port`, `web.bind-address`, `security.ip-whitelist`, session timeout, session max lifetime or rate-limit settings.

## Security Notes

- `session-timeout-minutes` is the idle timeout; `session-max-lifetime-minutes` is the absolute re-authentication limit.
- Do not expose `0.0.0.0:4242` directly to the internet unless firewall/IP whitelist/VPN rules are in place.
- Set `secure-cookies: true` only when users access the panel through HTTPS.
- Block or avoid destructive commands such as `stop`, `restart`, `op`, `deop`, `ban-ip` and `whitelist`.
- BWC masks arguments of its user creation and password changes and common login, registration and password commands in its command history and audit output. These commands are excluded from browser history. The console buffer also masks recognizable slash commands and BWC password commands.
- Redaction is best effort. Other plugins, custom command aliases, existing files and Minecraft logs can still contain secrets. Restrict panel access to trusted administrators and keep secrets out of aliases.
- Keep aliases short and auditable.
- Keep `commands.blocked` empty only when every web user is trusted as a full console administrator.
- Treat machine metrics as operational data: expose the panel only to trusted administrators.
