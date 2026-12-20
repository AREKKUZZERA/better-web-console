import { useCallback, useEffect, useRef, useState } from 'react';
import type { SessionInfo } from '../types';
import { getSessions, revokeSessions } from '../webconsole/api';
import { fmtDateTime, fmtDuration } from '../webconsole/formatters';
import { useActivePanel, useWebConsoleLanguage } from './useWebConsoleRuntime';
import { AuditSection } from './AuditPanel';

export function SessionsPanel() {
  const active = useActivePanel('sessions');
  const { t } = useWebConsoleLanguage();
  const [view, setView] = useState<'sessions' | 'audit'>('sessions');
  const [sessions, setSessions] = useState<SessionInfo[]>([]);
  const [loaded, setLoaded] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(false);

  const [revoking, setRevoking] = useState(false);
  const [notice, setNotice] = useState('');
  const request = useRef<AbortController | null>(null);

  const loadSessions = useCallback(async () => {
    request.current?.abort();
    const controller = new AbortController();
    request.current = controller;
    setLoading(true);
    try {
      const data = await getSessions(controller.signal);
      if (controller.signal.aborted) return;
      setSessions(data.sessions.slice().sort((a, b) => Number(b.current) - Number(a.current) || b.createdAt - a.createdAt));
      setError(false);
    } catch {
      if (controller.signal.aborted) return;
      setSessions([]);
      setError(true);
    } finally {
      if (!controller.signal.aborted) {
        setLoading(false);
        setLoaded(true);
      }
    }
  }, []);

  useEffect(() => {
    if (!active || view !== 'sessions') return;
    void loadSessions();
    const timer = window.setInterval(() => {
      if (!document.hidden) void loadSessions();
    }, 10000);
    return () => {
      window.clearInterval(timer);
      request.current?.abort();
      setNotice('');
    };
  }, [active, view, loadSessions]);

  async function revoke(target: string, label?: string) {
    const message = label ? t('sessions.confirm', { target: label }) : t('sessions.others') + '?';
    if (revoking || !window.confirm(message)) return;
    setRevoking(true);
    try {
      const { revoked } = await revokeSessions(target);
      setNotice(t('sessions.done', { count: revoked }));
    } catch {
      setNotice(t('sessions.failed'));
    } finally {
      setRevoking(false);
      await loadSessions();
    }
  }

  const showTable = !error && sessions.length > 0;
  const emptyText = error ? t('sessions.error') : loading && !loaded ? t('sessions.loading') : t('sessions.empty');

  return (
    <div className="panel" id="panel-sessions">
      <div className="sessions-layout">
        <div className="subtabs" role="tablist" aria-label={t('tab.sessions')}>
          <button className={view === 'sessions' ? 'active' : ''} type="button" role="tab" aria-selected={view === 'sessions'} onClick={() => setView('sessions')}>{t('sessions.active')}</button>
          <button className={view === 'audit' ? 'active' : ''} type="button" role="tab" aria-selected={view === 'audit'} onClick={() => setView('audit')}>{t('audit.title')}</button>
        </div>
        {view === 'sessions' ? (
        <section className="players-card">
          <div className="players-card-header">
            <div className="players-card-title" data-i18n="sessions.active">{t('sessions.active')}</div>
            <span className="players-card-badge" id="sessions-count">{error ? '!' : sessions.length}</span>
          </div>
          <div className="session-toolbar">
            <button type="button" className="hbtn" disabled={loading} onClick={() => void loadSessions()}>{t('audit.refresh')}</button>
            {sessions.some(session => session.revokeId) && (
              <button type="button" className="hbtn danger" disabled={revoking} onClick={() => void revoke('others')}>{t('sessions.others')}</button>
            )}
            <span role="status">{notice}</span>
          </div>
          <div className="player-table-wrap">
            <table className="sessions-table" id="sessions-table" style={{ display: showTable ? '' : 'none' }}>
              <thead><tr>
                {['sessions.user', 'sessions.ip', 'sessions.started', 'sessions.lastSeen', 'sessions.expires', 'players.actions'].map(key =>
                  <th scope="col" key={key}>{t(key)}</th>
                )}
              </tr></thead>
              <tbody id="sessions-tbody">
                {sessions.map(({ username, remoteIp, createdAt, lastSeenAt, expiresInSeconds, current, revokeId }, index) => (
                  <tr key={revokeId || (current ? 'current' : [username, createdAt, index].join('-'))}>
                    <td data-label={t('sessions.user')}>{username}</td>
                    <td data-label={t('sessions.ip')}><span className="session-ip">{remoteIp || '--'}</span></td>
                    <td data-label={t('sessions.started')}>{fmtDateTime(createdAt)}</td>
                    <td data-label={t('sessions.lastSeen')}>{fmtDateTime(lastSeenAt)}</td>
                    <td data-label={t('sessions.expires')}>{fmtDuration(expiresInSeconds)}</td>
                    <td data-label={t('players.actions')}>
                      {current ? <span className="session-current">{t('sessions.current')}</span> : revokeId ? (
                        <button className="hbtn danger" type="button" disabled={revoking}
                          onClick={() => void revoke(revokeId, username + ' @ ' + remoteIp + ' · ' + fmtDateTime(createdAt))}>
                          {t('sessions.revoke')}
                        </button>
                      ) : '—'}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className={`session-empty${error ? ' session-error' : ''}`} id="sessions-empty" data-i18n={error ? undefined : 'sessions.empty'} style={{ display: showTable ? 'none' : '' }}>{emptyText}</div>
        </section>
        ) : (
          <AuditSection activeOverride={active && view === 'audit'} embedded />
        )}
      </div>
    </div>
  );
}
