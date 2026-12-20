export function Tabs() {
  return (
    <div id="tabs">
        <button type="button" className="tab active" aria-current="page" data-panel="console" data-i18n="tab.console">Console</button>
        <button type="button" className="tab" data-panel="dash" data-i18n="tab.dashboard">Dashboard</button>
        <button type="button" className="tab" data-panel="players"><span data-i18n="tab.players">Players</span> <span id="player-count-tab">(0)</span></button>
        <button type="button" className="tab" data-panel="sessions" data-i18n="tab.sessions">Sessions</button>
        <button type="button" className="tab" data-panel="config" data-i18n="tab.config">Config</button>
      </div>
  );
}
