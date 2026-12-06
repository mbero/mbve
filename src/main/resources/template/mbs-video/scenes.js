// Draws one storyboard as scenes of 1920 x 1080. Each frame depends only on (scene, t): no CSS animation clock,
// so a renderer can ask for any moment in any order. Storyboard text is set with textContent, never as HTML.
(() => {
  'use strict';

  const CPS = 15;          // narration characters per second while no narration audio sets the length
  const FADE = 0.4;        // fade-out at the end of each scene, in seconds
  const LEAD = 0.4;        // the first caption appears after this many seconds
  const MAX_SCENE = 60;    // a scene never lasts longer than this
  const CAPTION_CHARS = 110;

  const clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x));
  const p = (t, a, b) => clamp((t - a) / (b - a));
  const ease = x => 1 - Math.pow(1 - x, 3);

  function el(tag, cls, text) {
    const e = document.createElement(tag);
    if (cls) e.className = cls;
    if (text != null) e.textContent = text;
    return e;
  }

  function svg(tag, attributes) {
    const e = document.createElementNS('http://www.w3.org/2000/svg', tag);
    for (const [k, v] of Object.entries(attributes)) e.setAttribute(k, v);
    return e;
  }

  // An element enters with opacity, blur and a short upward move.
  function enter(e, t, at, dur = 0.5, dy = 30) {
    const k = ease(p(t, at, at + dur));
    e.style.opacity = k;
    e.style.filter = k < 1 ? `blur(${(1 - k) * 14}px)` : 'none';
    e.style.transform = dy ? `translateY(${(1 - k) * dy}px)` : '';
  }

  // An SVG line draws itself through stroke-dashoffset.
  function draw(path, t, a, b) {
    const length = path.getTotalLength();
    path.style.strokeDasharray = length;
    path.style.strokeDashoffset = length * (1 - ease(p(t, a, b)));
  }

  // Splits the narration into captions: whole sentences, and a long sentence at its last space before the limit.
  function captions(narration) {
    const sentences = (narration || '').match(/[^.!?…]+[.!?…]+["')\]]*|[^.!?…]+$/g) || [];
    const out = [];
    for (let s of sentences.map(x => x.trim()).filter(Boolean)) {
      while (s.length > CAPTION_CHARS) {
        let cut = s.lastIndexOf(' ', CAPTION_CHARS);
        if (cut < CAPTION_CHARS / 2) cut = CAPTION_CHARS;
        out.push(s.slice(0, cut).trim());
        s = s.slice(cut).trim();
      }
      if (s) out.push(s);
    }
    return out;
  }

  // Each caption gets a share of the scene that matches its length.
  function captionTimes(parts, duration) {
    const total = parts.reduce((n, x) => n + x.length, 0) || 1;
    const span = Math.max(0, duration - LEAD - FADE - 0.3);
    let at = LEAD;
    return parts.map(text => {
      const start = at;
      at += span * text.length / total;
      return [start, text];
    });
  }

  function headingSize(text) {
    if (text.length <= 30) return 92;
    if (text.length <= 50) return 76;
    return 60;
  }

  // ---- The five scene types of the closed catalog. Each returns its minimum length, a tick and its busiest moment.

  function terminal(scene, root, top) {
    const lines = scene.lines || [];
    const longest = Math.max(10, ...lines.map(l => l.length));
    const size = Math.max(16, Math.floor(Math.min(36, 1320 / (0.6 * longest), 440 / (1.5 * lines.length))));
    const box = el('div', 'term');
    box.style.top = top + 'px';
    const bar = el('div', 'bar');
    bar.append(el('i'), el('i'), el('i'), el('span', null, ' zsh'));
    const pre = el('pre');
    pre.style.fontSize = size + 'px';
    box.append(bar, pre);
    root.append(box);
    // A line that starts with "$ " is typed; the others appear one after another.
    const plan = [];
    let at = 1.1;
    for (const line of lines) {
      const typed = line.startsWith('$ ');
      const dur = typed ? Math.min(2, line.length / 30) : 0.3;
      plan.push({ line, typed, at, dur });
      at += dur + (typed ? 0.4 : 0.3);
    }
    const rows = plan.map(() => el('div'));
    pre.append(...rows);
    return {
      min: at + 2,
      busy: at + 0.5,
      tick(t) {
        enter(box, t, 0.6, 0.6, 40);
        plan.forEach((step, i) => {
          const row = rows[i];
          if (t < step.at) { row.replaceChildren(); row.style.visibility = 'hidden'; return; }
          row.style.visibility = 'visible';
          if (step.typed) {
            const shown = Math.floor(step.line.length * p(t, step.at, step.at + step.dur));
            const prompt = el('span', 'dim', '$ ');
            const text = document.createTextNode(step.line.slice(2, Math.max(2, shown)));
            row.replaceChildren(prompt, text);
            if (shown < step.line.length || (i === plan.length - 1 && Math.floor(t * 2) % 2)) row.append(el('span', 'cursor'));
            row.style.opacity = 1;
          } else {
            row.textContent = step.line || ' ';
            row.style.opacity = ease(p(t, step.at, step.at + step.dur));
          }
        });
      }
    };
  }

  function flow(scene, root, top) {
    const steps = scene.steps || [];
    const n = steps.length;
    const gap = 80;
    const width = Math.min(380, (1640 - gap * (n - 1)) / n);
    const left = (1920 - (width * n + gap * (n - 1))) / 2;
    const height = 240;
    const y = top + 90;
    const lines = svg('svg', { class: 'lines', width: 1920, height: 1080 });
    root.append(lines);
    const boxes = steps.map((text, i) => {
      const box = el('div', 'step' + (i === n - 1 ? ' inv' : ''));
      box.style.left = left + i * (width + gap) + 'px';
      box.style.top = y + 'px';
      box.style.width = width + 'px';
      box.style.height = height + 'px';
      box.style.fontSize = (n <= 4 ? 30 : 24) + 'px';
      box.append(el('b', null, String(i + 1).padStart(2, '0')), document.createTextNode(text));
      root.append(box);
      return box;
    });
    const arrows = steps.slice(1).map((_, i) => {
      const x1 = left + (i + 1) * width + i * gap + 8;
      const x2 = x1 + gap - 16;
      const mid = y + height / 2;
      const path = svg('path', { d: `M${x1} ${mid} H${x2} M${x2 - 14} ${mid - 12} L${x2} ${mid} L${x2 - 14} ${mid + 12}`,
        stroke: '#fff', 'stroke-width': 4, fill: 'none' });
      lines.append(path);
      return path;
    });
    const end = 1.0 + n * 0.7;
    return {
      min: end + 2.5,
      busy: end + 0.3,
      tick(t) {
        boxes.forEach((box, i) => enter(box, t, 1.0 + i * 0.7, 0.5, 20));
        arrows.forEach((path, i) => draw(path, t, 1.3 + i * 0.7, 1.7 + i * 0.7));
      }
    };
  }

  function toolCall(scene, root, top) {
    const request = scene.request || '';
    const response = scene.response || '';
    const size = text => (text.length > 250 ? 22 : 26) + 'px';
    const call = el('div', 'panel');
    call.style.left = '170px';
    call.style.top = top + 'px';
    const callHead = el('h3', null, 'CALL');
    callHead.append(el('span', 'tool', (scene.tool || '') + '()'));
    const callText = el('pre');
    callText.style.fontSize = size(request);
    call.append(callHead, callText);
    const answer = el('div', 'panel answer');
    answer.style.left = '1030px';
    answer.style.top = top + 'px';
    const answerText = el('pre', null, response);
    answerText.style.fontSize = size(response);
    answer.append(el('h3', null, 'RESULT'), answerText);
    const lines = svg('svg', { class: 'lines', width: 1920, height: 1080 });
    const mid = top + 230;
    const there = svg('path', { d: `M900 ${mid - 40} H1010 M996 ${mid - 52} L1010 ${mid - 40} L996 ${mid - 28}`,
      stroke: '#fff', 'stroke-width': 4, fill: 'none' });
    const back = svg('path', { d: `M1010 ${mid + 40} H900`, stroke: '#fff', 'stroke-width': 4, fill: 'none',
      'stroke-dasharray': '10 10' });
    lines.append(there, back);
    root.append(lines, call, answer);
    const typing = Math.min(2.5, Math.max(0.6, request.length / 40));
    const sent = 1.6 + typing;
    return {
      min: sent + 4,
      busy: sent + 2.4,
      tick(t) {
        enter(call, t, 0.8, 0.6, 30);
        callText.textContent = request.slice(0, Math.floor(request.length * p(t, 1.6, sent)));
        draw(there, t, sent, sent + 0.6);
        back.style.opacity = t >= sent + 1.2 ? ease(p(t, sent + 1.2, sent + 1.6)) : 0;
        enter(answer, t, sent + 1.0, 0.6, 20);
      }
    };
  }

  function compareTable(scene, root, top) {
    const columns = scene.columns || [];
    const rows = scene.rows || [];
    const size = rows.length <= 4 ? 30 : rows.length <= 6 ? 26 : 22;
    const pad = rows.length <= 4 ? '18px 26px' : rows.length <= 6 ? '14px 22px' : '10px 18px';
    const table = el('table', 'cmp');
    table.style.top = top + 'px';
    table.style.fontSize = size + 'px';
    const head = el('tr');
    columns.forEach((name, i) => {
      const th = el('th', i === columns.length - 1 ? 'out' : null, name);
      th.style.padding = pad;
      head.append(th);
    });
    table.append(head);
    const body = rows.map(cells => {
      const tr = el('tr');
      cells.forEach(cell => {
        const td = el('td', null, cell);
        td.style.padding = pad;
        tr.append(td);
      });
      table.append(tr);
      return tr;
    });
    root.append(table);
    const shown = 1.2 + rows.length * 0.3;
    const hit = 0.9;
    return {
      min: shown + rows.length * hit + 1.5,
      busy: shown + hit / 2,
      tick(t) {
        enter(table, t, 0.6, 0.6, 40);
        body.forEach((tr, i) => {
          enter(tr, t, 1.2 + i * 0.3, 0.4, 0);
          const at = shown + i * hit;
          tr.classList.toggle('hit', t >= at && t < at + hit);
        });
      }
    };
  }

  function quote(scene, root, top) {
    const text = scene.text || '';
    const box = el('div', 'quote');
    box.style.top = (top + 40) + 'px';
    const mark = el('div', 'mark', '“');
    const para = el('p');
    para.style.fontSize = (text.length <= 120 ? 64 : text.length <= 200 ? 52 : 44) + 'px';
    const words = text.split(/\s+/).filter(Boolean).map(word => {
      const span = el('span', null, word + ' ');
      para.append(span);
      return span;
    });
    box.append(mark, para);
    if (scene.source) box.append(el('cite', null, '— ' + scene.source));
    root.append(box);
    const reveal = Math.min(3, words.length * 0.08);
    return {
      min: 1.0 + reveal + 3,
      busy: 1.0 + reveal + 0.5,
      tick(t) {
        enter(box, t, 0.6, 0.6, 40);
        words.forEach((word, i) => { word.style.opacity = ease(p(t, 1.0 + i * reveal / words.length, 1.3 + i * reveal / words.length)); });
      }
    };
  }

  const TYPES = { 'terminal': terminal, 'flow': flow, 'tool-call': toolCall, 'compare-table': compareTable, 'quote': quote };

  const built = [];

  // The heading as text, with its highlighted part in a white box when the heading contains it.
  function headingText(h, heading, highlight) {
    const at = highlight ? heading.indexOf(highlight) : -1;
    if (at < 0) { h.textContent = heading; return; }
    h.append(heading.slice(0, at), el('span', 'hl', highlight), heading.slice(at + highlight.length));
  }

  function chrome(root, crumb, heading, highlight) {
    root.append(el('div', 'grid'), el('div', 'crumb', crumb));
    const logo = el('div', 'logo');
    logo.append(el('b', null, 'MBS.'), el('span', null, 'KNOWLEDGE HUB'));
    root.append(logo);
    if (!heading) return null;
    const h = el('div', 'heading');
    headingText(h, heading, highlight);
    h.style.fontSize = headingSize(heading) + 'px';
    root.append(h);
    return h;
  }

  // Builds every scene. options.crumb is the line in the top-left corner; options.durations, when given,
  // sets the length of each scene (the narration audio does that later).
  function load(storyboard, options = {}) {
    const container = document.getElementById('video');
    container.replaceChildren();
    built.length = 0;
    storyboard.scenes.forEach((scene, index) => {
      const type = TYPES[scene.type];
      if (!type) throw new Error('unknown scene type: ' + scene.type);
      const root = el('div', 'scene');
      container.append(root);
      const heading = chrome(root, options.crumb || '', scene.heading, scene.highlight);
      const top = heading ? 330 : 240;
      const body = type(scene, root, top);
      const spoken = LEAD + (scene.narration || '').length / CPS + 1.0;
      const given = options.durations && options.durations[index];
      const duration = Math.min(MAX_SCENE, given || Math.max(body.min, spoken));
      const cap = el('div', 'cap');
      const capText = el('span');
      cap.append(capText);
      const prog = el('div', 'prog');
      root.append(cap, prog);
      built.push({ root, heading, body, duration, captions: captionTimes(captions(scene.narration), duration), capText, cap, prog });
    });
    window.DUR = built.map(b => b.duration);
    return { durations: window.DUR, busy: built.map(b => Math.min(b.body.busy, b.duration - FADE - 0.1)) };
  }

  function seek(index, t) {
    built.forEach((b, i) => b.root.classList.toggle('on', i === index));
    const b = built[index];
    if (b.heading) enter(b.heading, t, 0.2, 0.6);
    b.body.tick(t);
    let text = '';
    for (const [at, line] of b.captions) if (t >= at) text = line;
    b.capText.textContent = text;
    b.cap.style.display = text ? 'flex' : 'none';
    b.prog.style.width = (100 * t / b.duration) + '%';
    b.root.style.opacity = 1 - p(t, b.duration - FADE, b.duration);
  }

  // Loads both brand fonts and reports whether each one came from the template files.
  async function fontsReady() {
    // A missing font file rejects the load; the status check below then reports that font as not loaded.
    await Promise.allSettled([document.fonts.load('900 16px "Inter"'), document.fonts.load('500 16px "Fira Code"')]);
    await document.fonts.ready;
    const loaded = family => [...document.fonts].some(f => f.family.replace(/"/g, '') === family && f.status === 'loaded');
    return { inter: loaded('Inter'), fira: loaded('Fira Code') };
  }

  window.mbve = { load, fontsReady, captions };
  window.seek = seek;
})();
