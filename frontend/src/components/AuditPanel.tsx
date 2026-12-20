import { useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import type { AuditEntry } from '../types';
import { auditExportUrl, getAuditEntries } from '../webconsole/api';
import { useActivePanel, useWebConsoleLanguage } from './useWebConsoleRuntime';

const EMPTY_FILTERS = { q: '', username: '', action: '', ip: '' };

const INITIAL_AUDIT_LIMIT = 5;

type AuditSectionProps = {
  activeOverride?: boolean;
  embedded?: boolean;
};

export function AuditSection({ activeOverride, embedded = false }: AuditSectionProps) {
  const panelActive = useActivePanel('audit');
  const active = activeOverride ?? panelActive;
  const { t } = useWebConsoleLanguage();
  const [entries, setEntries] = useState<AuditEntry[]>([]);
  const [filters, setFilters] = useState(EMPTY_FILTERS);
  const request = useRef<AbortController | null>(null);
  const [expanded, setExpanded] = useState(false);
  const [loaded, setLoaded] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(false);
  const tableRevealRef = useRef<HTMLDivElement>(null);
  const previousTableHeightRef = useRef<number | null>(null);

  const loadAudit = useCallback(async () => {
    request.current?.abort();
    const controller = new AbortController();
    request.current = controller;
    setLoading(true);
    try {
      const data = await getAuditEntries({ ...filters, limit: 300 }, controller.signal);
      if (controller.signal.aborted) return;
      setEntries(Array.isArray(data.entries) ? data.entries : []);
      setError(false);
    } catch {
      if (controller.signal.aborted) return;
      setEntries([]);
      setError(true);
    } finally {
      if (!controller.signal.aborted) {
        setLoaded(true);
        setLoading(false);
      }
    }
  }, [filters]);

  useEffect(() => {
    if (!active) return;
    const delay = window.setTimeout(loadAudit, filters === EMPTY_FILTERS ? 0 : 300);
    const timer = window.setInterval(() => {
      if (!document.hidden) void loadAudit();
    }, 15000);
    return () => {
      window.clearTimeout(delay);
      window.clearInterval(timer);
      request.current?.abort();
    };
  }, [active, filters, loadAudit]);

  const orderedEntries = useMemo(() => entries.slice().reverse(), [entries]);
  const visibleEntryCount = expanded ? orderedEntries.length : Math.min(orderedEntries.length, INITIAL_AUDIT_LIMIT);
  const visibleEntries = orderedEntries.slice(0, visibleEntryCount);
  const canToggleEntries = orderedEntries.length > INITIAL_AUDIT_LIMIT;

  const showTable = !error && entries.length > 0;
  const emptyText = error ? t('audit.error') : loading && !loaded ? t('audit.loading') : t('audit.empty');

  useLayoutEffect(() => {
    const el = tableRevealRef.current;
    if (!el || !showTable) {
      previousTableHeightRef.current = null;
      return;
    }
    const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    const from = previousTableHeightRef.current ?? el.getBoundingClientRect().height;
    const to = el.scrollHeight;
    previousTableHeightRef.current = to;
    if (reducedMotion || Math.abs(from - to) < 1) {
      el.style.height = 'auto';
      el.style.opacity = '1';
      return;
    }
    el.style.transition = 'none';
    el.style.height = `${from}px`;
    el.style.overflow = 'hidden';
    el.style.opacity = from > 0 ? '1' : '0';
    el.getBoundingClientRect();
    const frame = window.requestAnimationFrame(() => {
      el.style.transition = 'height 180ms cubic-bezier(.22,1,.36,1), opacity 120ms var(--ease)';
      el.style.height = `${to}px`;
      el.style.opacity = '1';
    });
    const timer = window.setTimeout(() => {
      el.style.transition = '';
      el.style.height = 'auto';
      el.style.overflow = '';
    }, 240);
    return () => {
      window.cancelAnimationFrame(frame);
      window.clearTimeout(timer);
    };
  }, [visibleEntryCount, showTable]);

  return (
    <div className={embedded ? 'audit-embedded' : 'panel'} id={embedded ? undefined : 'panel-audit'}>
      <div className="audit-layout">
        <section className="players-card">
          <div className="players-card-header">
            <div className="players-card-title" data-i18n="audit.title">{t('audit.title')}</div>
            <span className="players-card-badge" id="audit-count">{error ? '!' : entries.length}</span>
          </div>
          <div className="audit-filters">
            {(['q', 'action', 'username', 'ip'] as const).map(field => {
              const label = t(field === 'q' ? 'audit.searchPlaceholder' : field === 'username' ? 'audit.user' : 'audit.' + field);
              return <input key={field} id={field === 'q' ? 'audit-search' : 'audit-' + field} className="player-filter"
                type="search" aria-label={label} placeholder={label} value={filters[field]}
                onChange={event => {
                  setExpanded(false);
                  setFilters({ ...filters, [field]: event.target.value });
                }} />;
            })}
          </div>
          <div className="audit-toolbar">
            <button type="button" className="hbtn" disabled={filters === EMPTY_FILTERS} onClick={() => setFilters(EMPTY_FILTERS)}>{t('audit.reset')}</button>
            <button className="alias-run" id="audit-refresh" type="button" disabled={loading} onClick={() => void loadAudit()}>{t('audit.refresh')}</button>
            <a className="alias-run" href={auditExportUrl('csv', filters)}>CSV</a>
            <a className="alias-run" href={auditExportUrl('json', filters)}>JSON</a>
          </div>
          <div className="player-table-wrap audit-table-reveal" ref={tableRevealRef}>
            <table className="audit-table" id="audit-table" style={{ display: showTable ? '' : 'none' }}>
              <thead><tr><th data-i18n="audit.time">{t('audit.time')}</th><th data-i18n="audit.action">{t('audit.action')}</th><th data-i18n="audit.user">{t('audit.user')}</th><th data-i18n="audit.ip">{t('audit.ip')}</th><th data-i18n="audit.detail">{t('audit.detail')}</th></tr></thead>
              <tbody id="audit-tbody">
                {visibleEntries.map((entry, index) => {
                  const detail = entry.detail || entry.raw || '';
                  return (
                    <tr key={`${entry.timestamp}-${entry.action}-${entry.username}-${index}`}>
                      <td data-label={t('audit.time')}>{entry.timestamp || '--'}</td>
                      <td data-label={t('audit.action')}><span className="audit-action">{entry.action || 'RAW'}</span></td>
                      <td data-label={t('audit.user')}>{entry.username || '--'}</td>
                      <td data-label={t('audit.ip')}><span className="session-ip">{entry.ip || '--'}</span></td>
                      <td className="audit-detail" data-label={t('audit.detail')} title={detail}>{detail}</td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
          {showTable && canToggleEntries && (
            <div className="audit-more">
              <button className="history-more" type="button" data-i18n={expanded ? 'audit.showLess' : 'audit.showMore'} onClick={() => setExpanded(value => !value)}>{expanded ? t('audit.showLess') : t('audit.showMore')}</button>
            </div>
          )}
          <div className={`session-empty${error ? ' session-error' : ''}`} id="audit-empty" data-i18n={error ? undefined : 'audit.empty'} style={{ display: showTable ? 'none' : '' }}>{emptyText}</div>
        </section>
      </div>
    </div>
  );
}

export function AuditPanel() {
  return <AuditSection />;
}
