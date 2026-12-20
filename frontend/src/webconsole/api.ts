import type {
  AliasInfo, AuditEntry, CompatibilityInfo, EditableConfig, ErrorGroup, PlayerInfo, PlayerProfile,
  SessionInfo, StatsHistoryPayload, StatsPayload, StatusResponse
} from '../types';

async function json<T>(url: string, init?: RequestInit): Promise<T> {
  const response = await fetch(url, init);
  if (!response.ok) throw new Error(String(response.status));
  return response.json();
}

export async function getStatus(init?: RequestInit) {
  return json<StatusResponse>('/api/status', init);
}

export function getStats(init?: RequestInit) {
  return json<StatsPayload>('/api/stats', init);
}

export async function getAliases(): Promise<{ aliases: AliasInfo[] } | null> {
  const response = await fetch('/api/aliases');
  if (!response.ok) return null;
  return response.json();
}

export function getSessions(signal?: AbortSignal) {
  return json<{ sessions: SessionInfo[] }>('/api/sessions', { signal });
}

export function revokeSessions(target: string) {
  return json<{ revoked: number }>('/api/sessions/revoke', {
    method: 'POST',
    headers: { 'X-BWC-Revoke': target }
  });
}

type AuditFilters = Partial<Record<'q' | 'action' | 'username' | 'ip', string>> & { limit?: number };

function auditQuery({ limit, ...filters }: AuditFilters, fallback: number) {
  const query = new URLSearchParams({ limit: String(limit ?? fallback) });
  for (const [key, value] of Object.entries(filters)) {
    if (value?.trim()) query.set(key, value.trim());
  }
  return query;
}

export function getAuditEntries(params: AuditFilters = {}, signal?: AbortSignal) {
  return json<{ entries: AuditEntry[] }>('/api/audit?' + auditQuery(params, 200), { signal });
}

export function auditExportUrl(format: 'csv' | 'json', params: AuditFilters = {}) {
  const query = auditQuery(params, 500);
  query.set('format', format);
  return '/api/audit/export?' + query;
}

export function getCompatibility() {
  return json<CompatibilityInfo>('/api/compat');
}

export function getErrorGroups() {
  return json<{ groups: ErrorGroup[] }>('/api/errors');
}

export function getStatsHistory(range = '1h', signal?: AbortSignal) {
  const query = new URLSearchParams({
    range,
    _: String(Date.now())
  });
  return json<StatsHistoryPayload>('/api/stats/history?' + query.toString(), { cache: 'no-store', signal });
}

export function getPlayerProfile(id: string) {
  return json<PlayerProfile>('/api/player?id=' + encodeURIComponent(id));
}

export function getOfflinePlayers(params: {limit?: number; offset?: number; q?: string} = {}) {
  const query = new URLSearchParams();
  query.set('limit', String(params.limit || 120));
  query.set('offset', String(params.offset || 0));
  if (params.q) query.set('q', params.q);
  query.set('_', String(Date.now()));
  return json<{players: PlayerInfo[]; total: number; hasMore: boolean}>('/api/players/offline?' + query.toString(), { cache: 'no-store' });
}

export function getEditableConfig() {
  return json<EditableConfig>('/api/config');
}

export function saveEditableConfig(config: EditableConfig) {
  return json<{success: boolean}>('/api/config', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(config)
  });
}

export async function logout() {
  await fetch('/api/logout', { method: 'POST' });
}

export function getCsrf() {
  return json<{token: string}>('/api/csrf');
}

export async function login(username: string, password: string, csrf: string) {
  const response = await fetch('/api/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password, csrf })
  });
  const data = await response.json();
  return { ok: response.ok, data };
}
