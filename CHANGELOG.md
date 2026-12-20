# Changelog

## 2.5 - 2026-12-20

### Server support and upgrade notes

- Added separate jars for Paper 26.3, 26.4 and 26.4.1. The dashboard now recognizes
  all three targets and distinguishes 26.4 from 26.4.1.
- Paper 26.3 uses the stable API build 277. The 26.4 and 26.4.1 jars use experimental
  API builds 71 and 79 respectively. Test these two jars on a staging server first.
- Kept the existing 1.21.X, 26.1, 26.1.1, 26.1.2 and 26.2 artifacts. Replace the old
  jar with the single `bwc-2.5-paper-<version>.jar` matching your server and restart.
  Existing configuration, users and history files require no manual migration.

### Console and dashboard

- Pause live output to inspect a log entry while the server keeps logging. On resume,
  the browser displays up to the latest 3,000 pending lines.
- Search visible log text with Ctrl+F or Cmd+F. Enter and Shift+Enter move forward
  and backward through matches. The counter updates as new lines arrive, old lines
  leave the buffer or severity filters change.
- Fixed searches for timestamps, angle brackets and ampersands by matching the
  original log text. Clearing the console also clears the active match.
- Improved text contrast, long-line wrapping, keyboard focus and the layout of the
  header, console controls, session list and audit filters on narrow screens.
- Added labels for the new controls in all seven interface languages. Reduced
  animations during large log bursts and respected reduced-motion preferences.
- Fixed garbled Unicode output captured from standard output and standard error.
- Cancelled outdated chart requests when switching history ranges. Charts redraw
  when their dashboard is visible.

### Sessions and audit

- The Sessions tab marks the current session and shows sign-in time, last activity,
  IP address and time remaining. After confirmation, users can sign out one other
  session or all other sessions belonging to their account.
- Added `POST /api/sessions/revoke`. The `X-BWC-Revoke` header accepts a temporary
  `revokeId` from `GET /api/sessions` or `others`. Session cookies and stored token
  hashes stay private. Successful revocations produce a `REVOKE` event when auditing is enabled.
- Added action, username and IP filters alongside free-text search in the audit
  panel. CSV and JSON exports use the same filters. The table loads up to 300
  matching entries and exports include up to 500.
- Debounced audit searches, cancelled superseded requests and paused periodic
  session and audit refreshes in hidden browser tabs.

### Security

- WebSocket connections now check session validity before sending logs and stats.
  Passive broadcasts do not extend the idle timeout. Queued actions recheck the
  session before running on the Minecraft server thread.
- Masked arguments of recognized BWC user creation and password changes, plus
  common authentication commands, in BWC command logs, audit output and player
  history. The browser removes matching saved commands and skips autocomplete
  and history storage for sensitive arguments.
- Redaction is best effort. Existing files, custom aliases, Minecraft logs and
  output from other plugins may still contain credentials.
- Replaced inline player history handlers with event listeners and restricted
  scripts to the panel's own origin. Blocked embedded objects and external base URLs.
- Kept audit events on a single line and escaped spreadsheet formula prefixes in
  CSV exports. JSON exports retain the original text of those fields.

### Performance and storage

- Kept the latest 10,000 player events in memory. Once the window fills, player
  summaries update incrementally and the history file is compacted after every
  500 evictions instead of being rewritten for each event.
- Switched statistics history to a queue and sampled chart points without copying
  the entire selected range. Fixed integer overflow for large history windows.
- Reused unchanged player activity data. The bundled UI opts into
  `/ws?compactStats=1` and reuses the previous activity fields when the server
  sends `reuseActivity`. Existing `/ws` clients still receive full snapshots.
- Deferred offline roster preparation until requested and copied only the requested
  page. Skipped log serialization when no WebSocket clients are connected.
- Batched console stream writes and reduced repeated work when rendering logs,
  grouping player history and reading unfiltered audit entries.

### Build and tests

- Pinned each 26.x module to its own Paper API build. Shared resource preparation
  and packaging across modules and preserved Java 21 bytecode.
- Removed stale frontend bundles from incremental builds, duplicate servlet
  schemas, obsolete IDE-generated POMs and unused frontend code.
- Expanded automated tests for session revocation and persistence, WebSocket
  updates, history retention and sampling, command privacy, Unicode output,
  CSV exports and server version detection.

## 2.4.11 - 2026-09-17

### Added

- Added JVM garbage-collection metrics to server statistics:
  collection count, cumulative collection time, committed heap and heap usage percentage.
- Added a dashboard card showing total GC collections and cumulative pause time.

### Performance

- Batched incoming WebSocket console log rendering with `requestAnimationFrame` and
  `DocumentFragment` to reduce DOM updates and layout work during log bursts.
- Kept console auto-scroll, filtering, search highlighting, line limits and log ordering
  unchanged while reducing per-line rendering overhead.
- Removed persistent `will-change` allocation from every console log line.
- Cached the ANSI escape pattern used by the Log4j console appender instead of compiling
  the regular expression for every log message.

## 2.4.10 - 2026-09-13

### Added

- Added dedicated Paper `26.1`, `26.1.1`, `26.1.2`, and `26.2` build artifacts.
- Added Paper `26.2` compatibility detection to the diagnostics API.

### Fixed

- Batched server-stats history compaction after retention pruning, preventing a full history-file rewrite for every new point at the retention limit.

### Build

- Added the `paper-26.2` Maven module, compiled against Paper `26.2` and generated with `api-version: 26.2`.
- Renamed the Paper `26.2` artifact from `paper-26.2.X` to `paper-26.2`.

## 2.4.9 - 2026-06-23

### Changed

- Version bump 2.4.9.
- Added grouped Paper build artifacts for Minecraft/Paper `1.21` - `1.21.11` and `26.1` - `26.1.2`.
- Shortened generated jar names to `bwc-<version>-paper-1.21.X.jar` and `bwc-<version>-paper-26.X.jar`.
- Ignored module `target` directories.
- Updated README build output and `system-stats.history` / `player-activity` configuration docs.
- Rendered Minecraft legacy, hex and MiniMessage-style player name colors in the Players tab.

### Added

- Added `/api/players/offline` with pagination, search and configurable page limits for offline player lists.
- Added live one-point stats history samples to stats payloads so charts keep moving between persisted history loads.

### Performance

- Cached heavy player activity, known-player and offline-player payloads instead of rebuilding them every stats tick.
- Reduced repeated LuckPerms/offline-player work during dashboard stats broadcasts.
- Reused the server stats history append writer and flushed it in small batches instead of opening the file for every stat point.
- Kept live TPS/RAM/player/CPU chart samples updating from the stats stream every second while longer chart ranges load from persisted history.
- Buffered player activity history writes with configurable batch flushing.
- Moved offline player lists to a paged `/api/players/offline` endpoint instead of including them in every stats payload.
- Added configurable cache and flush intervals for stats history and player activity payloads.
- Split Chart.js into a lazy-loaded frontend chunk so the initial web UI bundle is smaller.

## 2.4.8 - 2026-06-21

### Added
- Added a fallback `/api/stats` polling path in the web UI so dashboard data can recover when WebSocket stats are delayed or unavailable.
- Added tests for absolute session lifetime expiry behavior.
- Persistent TPS/RAM/CPU/player history storage in `server-stats-history.tsv`.
- New authenticated endpoint: `GET /api/stats/history`.
- Dashboard range selector for `1h`, `6h`, `24h`, and `all`.
- Offline player roster, offline profile lookup, and last-seen display.
- LuckPerms rank/prefix display via soft dependency.
- Config options for stats history retention, API max points, and write interval.

### Changed
- Added an absolute web session lifetime limit in addition to the idle timeout.
- Added `security.session-max-lifetime-minutes` to `config.yml` and README examples.
- Set the session cookie `Max-Age` from the absolute session lifetime so browser cookies and server-side sliding sessions stay consistent.
- Matched unknown-user dummy bcrypt verification cost to real password hashes.
- Updated `/bwc reload` messaging and docs to mention that session max lifetime changes require a server restart.
- Dashboard charts now render persisted/downsampled history.
- Player models support online/offline state, rank metadata, and activity counters.
- Paper `26.1` grouped artifact renamed from `26.1.X` to `26.X`.
- Project version bumped to `2.4.8`.

### Fixed
- Restored normal login form submit behavior for browser autofill, password managers and automation.
- Cleared the password field after a successful web login.
- Warned server owners when the web panel listens on all interfaces without secure cookies or an IP whitelist.
- Ensured loaded persisted sessions are rejected when they exceed the absolute lifetime, even if their idle timeout has not expired.

## 2.4.7 - 2026-05-28

### Added

- Added Spanish (`es`) localization to the web UI language selector.
- Added missing localized labels for sessions, audit, config, diagnostics and player profile fields across supported languages.

### Changed

- Replaced OSHI-based system metrics with Java runtime and OS MXBean metrics to reduce shaded dependencies and runtime native-library issues.
- Added stable `name` attributes to login, console, player, audit, config and modal form controls for better browser autofill and automation compatibility.
- Localized remaining hardcoded player activity and profile labels.

### Fixed

- Collected an initial stats snapshot when the plugin starts so the dashboard has data sooner after startup.
- Loaded existing `logs/latest.log` lines into the web console backlog before live log capture starts.

## 2.4.5 - 2026-05-25

### Added

- Added an authenticated audit log API at `/api/audit`.
- Added an Audit tab with recent audit entries, search filtering and manual refresh.
- Added packaged favicon assets and static SVG favicon serving.

### Changed

- Stored persisted web session identifiers as SHA-256 hashes instead of raw cookie tokens.
- Migrated legacy raw `sessions.tsv` tokens to hashed entries on next plugin startup.
- Served `/api/stats` and WebSocket stat pings from cached `ServerStats` snapshots instead of collecting Bukkit data per request.
- Isolated the legacy web UI shell mount in React so future panel migration can happen incrementally without direct `dangerouslySetInnerHTML`.
- Bundled Chart.js through the Vite dependency graph instead of loading it from a CDN script.

### Fixed

- Reduced main-thread pressure from stats polling during active web dashboard usage.
- Kept audit log viewing bounded to recent entries instead of exposing the full raw audit file.

## 2.4.4 - 2026-05-25

### Added

- Added a React + Vite frontend build pipeline for the web UI.
- Added a read-only web sessions metadata API and React sessions panel scaffold.
- Added a Sessions tab to the current web UI.
- Added vanilla/Paper player actions for message, gamemode and teleport.
- Added all-time player activity storage with day-grouped history in the Players tab.
- Added dashboard player activity summaries and top active players.
- Added same-origin protection for authenticated API POST requests and WebSocket handshakes.
- Added persisted CSRF secret generation on first plugin start.
- Added POSIX owner-only permission hardening for `users.dat`, `sessions.tsv` and `audit.log`.

### Changed

- Improved Players tab filtering and reduced repeated history rendering.
- Switched the main web UI entrypoint from the legacy HTML resource to the Vite-built React bundle.
- Tightened Content Security Policy for scripts and WebSocket connections.
- Enabled HSTS automatically when `security.secure-cookies` is enabled.
- Aligned web login username validation with `/bwc adduser` rules.

### Fixed

- Fixed session activity persistence so active sessions remain stable across restarts.
- Fixed WebSocket reconnects resetting per-session command rate limits.
- Fixed invalid CIDR whitelist prefixes matching unintended IP addresses.
- Fixed audit log shutdown potentially dropping queued entries.
- Added login body size limits and consistent failed-login handling.

### Performance

- Cached player activity summary counters instead of recalculating them for every stats payload.
- Cached dummy bcrypt verification hash for unknown-user login attempts.
- Cached world/entity stats between stats collection ticks.
- Limited and compacted persisted player activity history.

## 2.4.3 - 2026-05-21

### Performance

- Reduced shaded jar size by excluding unused JNA native binaries and Maven/package metadata.
- Reduced WebSocket broadcast overhead by preparing stats and log payloads once per broadcast.
- Reduced small runtime allocations in stats collection, API body parsing, log export filtering and validation helpers.

## 2.4.1 - 2026-05-16

### Added

- Added visible Server Health reason badges for low TPS, session errors and high player capacity.
- Added dashboard Health History for Watch/Critical state transitions with start time, duration and reasons.

### Fixed

- Kept the Server Health tooltip reason text synchronized after changing the web UI language.

### Build

- Moved shared module resources into generated module-local resource directories to avoid IDE warnings about resources outside the module base directory.
- Added Maven m2e lifecycle mapping for the shared-resource generation step to silence Java project import warnings.
- Kept filtered `plugin.yml` generation module-aware so Paper `1.21` and `26.1` jars retain the correct API version.

## 2.4.0 - 2026-05-15

### Added

- Added a persistent 24-hour player activity history store for join, leave and player command events.
- Added player activity history to the stats API and Players tab.
- Added recent player command count and activity feed updates to the dashboard overview.
- Added web UI localization with language selection for English, Russian, Chinese, Polish, German and French.

### Changed

- Improved dashboard overview layout and centering.
- Improved Players tab responsive layout for smaller screens.
- Updated README installation guidance for the new Paper build matrix.

### Build

- Added separate Paper build artifacts for Minecraft/Paper `1.21` - `1.21.11` and `26.1` - `26.1.2`.
- Shortened generated jar names to `bwc-<version>-paper-1.21.X.jar` and `bwc-<version>-paper-26.1.X.jar`.
- Ignored module `target` directories.

### Fixed

- Protected player activity history compaction from recursive pruning.
- Cleared stale activity history UI while stats are unavailable or reset.
- Handled empty activity history timestamps in the web UI.
- Handled unknown player capacity values in dashboard cards.
- Escaped activity feed text before rendering user/server-provided content.
- Limited activity history payload size returned by the stats API.
- Collected API stats on the main server thread.

### Docs

- Added reverse proxy / HTTPS examples for Nginx, Caddy and Cloudflare Tunnel.
- Documented player command history storage and the related security note.

## 2.3.0 - 2026-04-28

### Added

- Added machine/system metrics to the dashboard:
  - host CPU load and Java process CPU load
  - CPU model and core/thread count
  - physical RAM total/used/free
  - JVM heap and non-heap memory
  - JVM uptime
  - server disk total/used/free
  - OS, Java version, process id and JVM thread count
- Added `system-stats` config section to enable/disable system metrics, control polling interval and disk reporting.

### Changed

- Reworked the dashboard desktop layout into a wider two-column admin view with grouped health, charts, machine details and analytics.
- Added hover states to Machine Details cards to match KPI and chart cards.

### Fixed

- Fixed repeated Players tab entrance animation loops by preventing re-animation on active-tab clicks and unchanged player lists.
- Fixed OSHI configuration warning by keeping OSHI package/resource names unrelocated in the shaded jar.

## 2.2.1 - 2026-04-28

### Fixed

- Fixed web console command execution for plugins that require a real console sender, including CMI commands such as `/cmi`.
- Command responses from plugin commands now flow through the server console/log capture into the web console instead of using a synthetic callback sender.

## 2.2.0 - 2026-04-28

### Added

- Added simplified production-ready `config.yml` with clearer names and comments.
- Added `commands.blocked` to block risky commands from the web console and aliases.
- Added `commands.aliases` while keeping legacy `aliases` compatibility.
- Added command aliases: `/bwconsole`, `/betterconsole`.
- Added management subcommands:
  - `/bwc setpassword <user> <new-password>`
  - `/bwc logoutall <user>`
- Added extra subcommand aliases: `useradd`, `createuser`, `deluser`, `deleteuser`, `users`, `passwd`, `password`, `killsessions`.
- Added JUnit tests for config parsing, safe fallback values and blocked commands.
- Added competitor audit and roadmap notes in `docs/competitor-audit.md`.

### Changed

- Removed default destructive `restart` web alias from the generated config.
- Moved aliases under `commands.aliases` for a clearer config structure.
- Invalidating user sessions now happens when removing a user or changing their password.
- `/bwc status` now shows alias and blocked-command counts.
- `/bwc reload` message now clearly states which settings still need a server restart.
- API reads the latest plugin config after reload for aliases, logging and cookie settings.
- Maven compiler annotation processing is disabled to avoid noisy JDK warnings.

### Security

- Web command blocking now applies both to direct commands and alias-expanded commands.
- Alias chains are limited to 10 commands.
- Kick/ban web actions validate player names and sanitize reasons.
- `logging.audit-log: false` now disables all audit writes consistently.
- Optional `security.secure-cookies` adds the `Secure` cookie flag for HTTPS deployments.

### Fixed

- Fixed broken encoding text in source/config/docs touched by this update.
- Fixed stale API config snapshot after `/bwc reload`.
- Fixed sessions remaining active after password change or user removal.
