// @ts-nocheck
import { esc, fmtTime } from './formatters';

export function buildActivityPlayerGroups(items, t) {
  const groups = new Map();
  items.forEach(item => {
    const player = item.player || t('players.unknown');
    const uuid = item.uuid || '';
    const key = player + '\u0000' + uuid;
    let group = groups.get(key);
    if (!group) {
      group = { key, player, uuid, items: [], latest: 0 };
      groups.set(key, group);
    }
    group.items.push(item);
    group.latest = Math.max(group.latest, Number(item.timestamp) || 0);
  });
  return [...groups.values()].sort((a, b) => b.latest - a.latest);
}

export function renderActivityPlayerGroup(group, groupKind, dayKey, context) {
  const { activityScopedKey, expandedActivityPlayers, t } = context;
  const uuid = group.uuid || '';
  const uuidButton = uuid ? `<button class="uuid-copy-btn history-uuid-copy" type="button" aria-label="${t('players.copyUuid')}" data-copy-uuid="${esc(uuid)}">UUID</button>` : '';
  const playerKey = activityScopedKey(groupKind, dayKey + ':' + group.key);
  const encodedDay = encodeURIComponent(dayKey);
  const encodedPlayer = encodeURIComponent(group.key);
  const expanded = expandedActivityPlayers.has(playerKey);
  const joins = group.items.filter(item => item.type === 'join').length;
  const leaves = group.items.filter(item => item.type === 'leave').length;
  const meta = groupKind === 'commands'
    ? `<span class="history-player-meta">CMD ${group.items.length}</span>`
    : `<span class="history-player-meta"><span class="history-join-count">${joins}</span>/<span class="history-leave-count">${leaves}</span></span>`;
  return `<div class="history-player-group${expanded ? ' expanded' : ' collapsed'}"><div class="history-player-name"><button class="history-player-toggle" type="button" data-player="${encodedPlayer}" aria-expanded="${expanded}"><span class="history-player-caret">${expanded ? '▾' : '▸'}</span><span class="history-player-label notranslate" translate="no">${esc(group.player)}</span></button>${uuidButton}${meta}<span class="history-player-count">${group.items.length}</span><span class="history-player-last">${fmtTime(group.latest)}</span></div><div class="history-player-items">${group.items.map(item => renderActivityItem(item, t)).join('')}</div></div>`;
}

export function renderActivityItem(item, t) {
  if (item.type === 'command') return `<div class="history-item command"><span class="history-kind">CMD</span><span class="history-main"><span class="history-command">${esc(item.command || '')}</span></span><span class="history-time">${fmtTime(item.timestamp)}</span></div>`;
  const type = item.type === 'leave' ? 'leave' : 'join';
  const label = type === 'leave' ? t('players.left') : t('players.joined');
  return `<div class="history-item ${type}"><span class="history-kind">${label}</span><span class="history-main"></span><span class="history-time">${fmtTime(item.timestamp)}</span></div>`;
}
