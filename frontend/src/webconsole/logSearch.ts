import { escRe } from './formatters';

function renderLine(line: HTMLElement, pattern: RegExp | null, initial = false) {
  const raw = line.dataset.raw ?? '';
  const matches = pattern && !line.hidden ? Array.from(raw.matchAll(pattern)) : [];
  if (!initial && !matches.length && !line.querySelector('.hl')) return [];

  // Match plain text, never the timestamp markup or escaped HTML entities.
  const markers: HTMLElement[] = [];
  const stamp = /^\[\d{2}:\d{2}:\d{2}/.exec(raw)?.[0];
  line.replaceChildren();
  let start = 0;
  if (stamp && (!matches.length || matches[0].index >= stamp.length)) {
    const time = document.createElement('span');
    time.className = 'log-ts';
    time.textContent = stamp;
    line.append(time);
    start = stamp.length;
  }
  for (const match of matches) {
    const mark = document.createElement('mark');
    mark.className = 'hl';
    mark.textContent = match[0];
    line.append(raw.slice(start, match.index), mark);
    markers.push(mark);
    start = match.index + match[0].length;
  }
  line.append(raw.slice(start));
  return markers;
}

export function createLogSearch(output: HTMLElement, input: HTMLInputElement) {
  const count = document.getElementById('search-count')!;
  const prev = document.querySelector<HTMLButtonElement>('#search-prev')!;
  const next = document.querySelector<HTMLButtonElement>('#search-next')!;
  let pattern: RegExp | null = null;
  let matches: HTMLElement[] = [];
  let index = -1;
  let delay: number | undefined;

  function update() {
    count.textContent = pattern ? (matches.length ? (index + 1) + '/' + matches.length : '0') : '';
    prev.disabled = next.disabled = matches.length === 0;
  }

  function select(step: number, scroll = true) {
    matches[index]?.classList.remove('current');
    index = matches.length ? (Math.max(0, index) + step + matches.length) % matches.length : -1;
    const mark = matches[index];
    mark?.classList.add('current');
    if (scroll) mark?.scrollIntoView({ block: 'center' });
    update();
  }

  function search() {
    window.clearTimeout(delay);
    delay = undefined;
    const query = input.value.trim();
    pattern = query ? new RegExp(escRe(query), 'gi') : null;
    matches = [];
    index = -1;
    for (const row of output.querySelectorAll<HTMLElement>('.log-line')) {
      for (const mark of renderLine(row, pattern)) matches.push(mark);
    }
    select(0);
  }

  input.addEventListener('input', () => {
    window.clearTimeout(delay);
    delay = window.setTimeout(search, 120);
  });
  input.addEventListener('keydown', event => {
    if (event.key === 'Enter') {
      event.preventDefault();
      if (delay !== undefined) search();
      else select(event.shiftKey ? -1 : 1);
    }
  });
  prev.addEventListener('click', () => select(-1));
  next.addEventListener('click', () => select(1));

  return {
    search,
    append(row: HTMLElement) {
      for (const mark of renderLine(row, pattern, true)) matches.push(mark);
    },
    flush() {
      if (!pattern) return;
      let removed = 0;
      while (removed < matches.length && !matches[removed].isConnected) removed++;
      if (removed) {
        matches.splice(0, removed);
        index -= removed;
      }
      if (index < 0 && matches.length) select(0, false);
      else update();
    }
  };
}
