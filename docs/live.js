/* Live matches: the search, the results and the live score page. Used by the app and by the page behind the WhatsApp link. */
self.LiveScores = (() => {
  const DATA = 'https://centreline-dd280-default-rtdb.asia-southeast1.firebasedatabase.app', DAY = 864e5, QUIET = 20 * 6e4, FEW = 3;
  const esc = s => String(s ?? '').replace(/[&<>"']/g, c => '&#' + c.charCodeAt(0) + ';');
  /* whole words only, without accents or capitals: the same words are stored when a match is shared */
  const words = t => [...new Set(String(t).normalize('NFKD').toLowerCase().replace(/[\u0300-\u036f]/g, '').split(/[^\p{L}\p{M}\p{N}]+/u).filter(w => [...w].length > 1).map(w => w.slice(0, 40)))];
  const flag = c => /^[A-Z]{2}$/.test(c || '') ? String.fromCodePoint(...[...c].map(x => 127397 + x.charCodeAt(0))) : '';
  const get = async path => { const c = new AbortController, t = setTimeout(() => c.abort(), 9000); try { const r = await fetch(DATA + path, {signal: c.signal, cache: 'no-store'}); if (r.status === 401 || r.status === 403) return null; if (!r.ok) throw r.status; return await r.json() } finally { clearTimeout(t) } };
  const open = m => { try { const d = JSON.parse(m.d); return d && Array.isArray(d.n) && Array.isArray(d.sets) ? {...d, at: +m.at || 0} : null } catch { return null } };
  const clock = t => new Date(t).toLocaleTimeString(undefined, {hour: 'numeric', minute: '2-digit'});
  const state = d => d.st === 'final' ? 'Match ended' : d.st === 'stopped' ? 'Stopped' : Date.now() - d.at > QUIET ? 'No news since ' + clock(d.at) : d.st === 'warm' ? 'Warm-up' : 'Live';
  const tag = d => { const s = state(d); return `<em class="${s === 'Live' ? 'on' : s === 'Warm-up' ? 'wu' : ''}">${esc(s)}</em>` };
  const names = (d, i, short) => short ? [d.s?.[i] ?? d.n[i]] : d.n.length > 2 ? [d.n[i], d.n[i + 2]] : [d.n[i]];
  const flags = (d, i) => { const c = d.n.length > 2 ? [d.c?.[i], d.c?.[i + 2]] : [d.c?.[i]]; return c.every(x => x === c[0]) ? flag(c[0]) : '' };
  const board = (d, short) => { const on = d.st === 'live'; return `<table class="lvb">${[0, 1].map(i => `<tr><td>${flags(d, i) ? `<i class="fl">${flags(d, i)}</i>` : ''}${names(d, i, short).map(esc).join(' / ')}${on && d.srv === i ? '<b title="Serving"></b>' : ''}</td>${d.sets.map(x => `<td class="${x[2] === i ? 'w' : 'l'}">${esc(x[i])}</td>`).join('')}${on ? `<td class="g">${esc(d.g?.[i])}</td><td class="p">${esc(d.p?.[i])}</td>` : ''}</tr>`).join('')}</table>` };

  const CSS = `.lv{display:flex;flex-direction:column;gap:14px;color:#fff}.light .lv{color:#0e2b33}.lv h1{margin:0}.lv form{display:flex;gap:8px;margin:0}.lv input{flex:1;min-width:0;width:100%;min-height:54px;border:0;border-radius:8px;background:#fff;color:#0e2b33;padding:8px 14px;font:inherit;font-size:18px}.light .lv input{box-shadow:inset 0 0 0 1.5px #7f9896}
.lv form button{flex:none;width:58px;min-height:54px;border:0;border-radius:8px;background:#e6f04a;color:#17230a;display:grid;place-items:center;padding:0}
.lvn{background:#0b2f3a;color:#fff;border-radius:10px;padding:18px;display:flex;align-items:center;gap:16px;font-size:19px;font-weight:600;line-height:1.3}.lvn b{font-size:58px;line-height:1;font-weight:800;color:#e6f04a}.lvn.t{display:block;font-weight:400;font-size:17px;line-height:1.45}.lvn.t b{display:block;font-size:21px;line-height:1.3;color:#fff;margin-bottom:4px}
.lvm{display:block;width:100%;text-align:left;padding:0;border:0;border-radius:8px;overflow:hidden;background:#fff;color:#4c666b;font:inherit;box-shadow:0 3px 10px #0004}.lvm p{margin:0;padding:9px 12px 11px;font-size:15px;font-weight:400}body:not(.light) .lvm{background:#0b2733;color:#a8bfc3;box-shadow:0 0 0 1px #ffffff1f}
.lv em{font-style:normal;font-weight:700;font-size:14px;border-radius:4px;padding:2px 7px;margin-right:8px;background:#5b7479;color:#fff}.lv em.wu,.lv em.im{background:#e6f04a;color:#17230a}.lv em.im{margin:0;font-size:17px;padding:5px 12px}.lv em.mp{background:#d3201c;color:#fff}.light .lv em.im:not(.mp),.light .lv em.wu{box-shadow:inset 0 0 0 1px #0e2b3340}.lv em.on{background:#d3201c;animation:lvon 1.4s ease-in-out infinite}@keyframes lvon{0%,45%,100%{opacity:1}72%{opacity:.25}}@media(prefers-reduced-motion:reduce){.lv em.on{animation:none}}
.lvs button{width:100%;min-height:52px;border:0;border-radius:8px;background:#e6f04a;color:#17230a;font:inherit;font-weight:700;font-size:18px;padding:10px 14px}.lvs .n{text-align:center;margin:0;font-size:15px}
.lvb{width:100%;border-collapse:collapse;background:#0b2f3a;color:#fff;font-size:20px;font-weight:700;font-variant-numeric:tabular-nums}body:not(.light) .lvm .lvb{background:#061c25}.lvb td{padding:.45em .4em;text-align:center;min-width:1.9em}.lvb td:first-child{text-align:left;padding-left:.7em;width:100%;max-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.lvb tr+tr td{border-top:1px solid #ffffff2e}.lvb .l{color:#ffffffa6}.lvb .g{background:#2b4b55}.lvb .p{background:#fff;color:#0b2f3a;min-width:2.3em}.lvb td b{display:inline-block;width:.42em;height:.42em;border-radius:50%;background:#e6f04a;margin-left:.4em;vertical-align:.1em}.lvb .fl{font-style:normal;margin-right:.35em;font-size:.85em}
.lvs .lvb{font-size:clamp(23px,7vw,34px);border-radius:6px;overflow:hidden}.lvs .c{text-align:center;font-weight:600;margin:0}.lvs a{display:block;text-align:center;text-decoration:none;background:#d3201c;color:#fff;border-radius:8px;font-weight:700;padding:15px;font-size:18px}
.lvt{background:#fff;color:#0e2b33;border-radius:10px;padding:16px;display:grid;gap:11px}body:not(.light) .lvt{background:#0b2733;color:#f2f7f6;box-shadow:0 0 0 1px #ffffff1f}.light .lvt{box-shadow:0 0 0 1px #c9d6d4}.lvt h2{display:flex;justify-content:space-between;gap:12px;margin:0;font-size:21px}.lvt h2 span+span{text-align:right}.lvt div{display:grid;grid-template-columns:62px 1fr 62px;text-align:center;align-items:end;gap:3px 8px}.lvt strong{font-size:22px;line-height:1.1}.lvt strong:first-child{text-align:left}.lvt strong:nth-child(3){text-align:right}.lvt u{grid-column:1/-1;display:flex;gap:4px;height:9px}.lvt u i{background:#0f4f4b;border-radius:3px}.lvt u i+i{background:#e0703f}body:not(.light) .lvt u i{background:#e6f04a}body:not(.light) .lvt u i+i{background:#ff9669}`;

  /* demo: made-up matches for the preview, which has no internet */
  const now = Date.now(), DEMO = {demo1demo1de: {at: now, d: JSON.stringify({n: ['Dhruv Shah', 'Shah Subodh'], s: ['Shah', 'Subodh'], c: ['IN', 'IN'], ev: 'Kochi Open, Men’s Singles, Final', sets: [[6, 7, 1]], g: [5, 3], p: ['40', '30'], srv: 1, st: 'live', imp: 'Set point', tm: '53 min', last: 'Last point to Dhruv: winner by Dhruv', yt: 'https://www.youtube.com/', R: [['Aces', 5, 8, 5, 8], ['Winners', 35, 36, 35, 36], ['1st serve in', '74%', '72%', 74, 72], ['Double faults', 4, 4, 4, 4], ['Unforced errors', 34, 36, 34, 36], ['Break points won', '5/12', '4/6', 5, 4], ['Points won', 71, 70, 71, 70]]})},
    demo2demo2de: {at: now, d: JSON.stringify({n: ['Anand', 'Kirit Soni'], s: ['Anand', 'Soni'], c: ['IN', 'IN'], ev: 'Kochi Open, 35+ Men’s Singles, Semi Final', sets: [], g: [4, 2], p: ['40', '30'], srv: 0, st: 'live', last: 'Last point to Anand: ace by Anand', R: [['Aces', 2, 1, 2, 1], ['Points won', 24, 19, 24, 19]]})}};

  /* the score and stats as a picture to keep or send, 1080 wide */
  async function picture(d) {
    const R = d.R || [], c = document.createElement('canvas'), x = c.getContext('2d'), N = d.s || d.n, over = d.st === 'final', on = d.st === 'live', gap = R.length > 6 ? 90 : 104, h = 500 + (R.length ? 130 + R.length * gap : 0) + 100;
    c.width = 1080; c.height = h; x.fillStyle = '#04161a'; x.fillRect(0, 0, 1080, h); x.textBaseline = 'middle';
    const u = getComputedStyle(document.documentElement).getPropertyValue('--fence').match(/data:[^)"']+/)?.[0];
    if (u) try { const g = new Image; g.src = u; await g.decode(); const k = Math.max(1080 / g.naturalWidth, h / g.naturalHeight); x.drawImage(g, (1080 - g.naturalWidth * k) / 2, (h - g.naturalHeight * k) / 2, g.naturalWidth * k, g.naturalHeight * k) } catch {}
    const say = (t, a, b, z, k, al = 'left', w = 960, wt = 800) => { x.fillStyle = k; x.textAlign = al; do x.font = `${wt} ${Math.round(z * .9)}px Roboto,system-ui,sans-serif`; while (x.measureText(t).width > w && (z -= 2) > 16); x.fillText(t, a, b) };
    const box = (a, b, w, v, q, k) => { x.fillStyle = k; x.beginPath(); x.roundRect ? x.roundRect(a, b, w, v, q) : x.rect(a, b, w, v); x.fill() };
    const when = new Date(d.at || Date.now()).toLocaleString(undefined, {day: 'numeric', month: 'short', year: 'numeric', hour: 'numeric', minute: '2-digit'});
    say(over && d.last ? d.last : `${N[0]} v ${N[1]}`, 60, 92, 80, '#fff'); if (d.ev) say(d.ev, 60, 158, 40, '#e6f04a'); say((over ? 'Match ended, ' : on ? 'Live score at ' : 'Stopped early, ') + when + (d.tm ? ', ' + d.tm : ''), 60, d.ev ? 210 : 158, 36, '#ffffffcc', 'left', 960, 500);
    const cols = [...d.sets.map(q => [q, '#0b2f3a', q[2]]), ...(over ? [] : [[d.g || [0, 0], '#2b4b55', -1]]), ...(on ? [[d.p || ['', ''], '#fff', -1]] : [])], cw = cols.map(q => q[1] === '#fff' ? 140 : 110), W = cw.reduce((a, b) => a + b, 0);
    box(60, 250, 960, 220, 16, '#0b2f3a'); x.save(); x.beginPath(); x.rect(60, 250, 960, 220); x.clip();
    for (const i of [0, 1]) { const y = 305 + i * 110, f = flags(d, i); say((f ? f + ' ' : '') + N[i], 94, y, 66, '#fff', 'left', 960 - W - (on && d.srv === i ? 100 : 50)); if (on && d.srv === i) { const w = x.measureText((f ? f + ' ' : '') + N[i]).width; x.fillStyle = '#e6f04a'; x.beginPath(); x.arc(94 + w + 30, y + 2, 12, 0, 7); x.fill() } let q = 1020 - W; cols.forEach((k, j) => { x.fillStyle = k[1]; x.fillRect(q, y - 55, cw[j] + 1, 110); say(String(k[0][i]), q + cw[j] / 2, y + 3, 66, k[1] === '#fff' ? '#0b2f3a' : k[2] === 1 - i ? '#ffffff99' : '#fff', 'center'); q += cw[j] }) }
    x.fillStyle = '#ffffff33'; x.fillRect(60, 359, 960 - W, 2); x.restore();
    if (R.length) { const H = 110 + R.length * gap; box(60, 500, 960, H, 18, '#fff'); say(N[0], 100, 550, 46, '#0f4f4b', 'left', 420); say(N[1], 980, 550, 46, '#b8481b', 'right', 420);
      R.forEach(([l, a, b, p, q], i) => { const y = 618 + i * gap, T = (+p || 0) + (+q || 0), g = 872, v = T ? g * (+p || 0) / T : g / 2; say(String(a), 100, y, 54, '#0e2b33', 'left', 260); say(String(b), 980, y, 54, '#0e2b33', 'right', 260); say(l, 540, y, 38, '#0e2b33', 'center', 460, 500); if (v > 0) box(100, y + 35, v, 17, 6, T ? '#0f4f4b' : '#d3dfde'); if (g - v > 0) box(108 + v, y + 35, g - v, 17, 6, T ? '#e0703f' : '#d3dfde') }) }
    say('Centreline tennis', 540, h - 50, 32, '#ffffffcc', 'center', 960, 500);
    return c;
  }

  return {words, flag, picture, mount(root, {id = '', search = true, demo = false, url = null, image = null, title = () => {}} = {}) {
    if (!document.getElementById('lvcss')) { const s = document.createElement('style'); s.id = 'lvcss'; s.textContent = CSS; document.head.append(s) }
    let q = '', turn = 0, es = null, timer = 0, at = '', last = null;
    const stop = () => { turn++; es?.close(); es = null; clearTimeout(timer) };
    const note = (a, b) => `<div class="lvn t"><b>${a}</b>${b}</div>`;
    root.className = 'lv';

    async function count() {
      const t = turn;
      try {
        const n = demo ? 12 : Object.keys(await get(`/c.json?orderBy=${encodeURIComponent('"$value"')}&startAt=${Date.now() - QUIET}`) || {}).length;
        if (t === turn && root.querySelector('#lvr')) root.querySelector('#lvr').innerHTML = (n >= FEW ? `<div class="lvn"><b>${n}</b><span>live matches are being scored on Centreline</span></div>` : '') + '<p>Search your player or tournament to tune in for live scores.</p>';
      } catch { if (t === turn && root.querySelector('#lvr')) root.querySelector('#lvr').innerHTML = note('No internet', 'Live scores need the internet. Check this phone’s connection, then open this page again.') }
    }

    function find() {
      stop(); at = ''; title('');
      root.innerHTML = `<h1>Live matches</h1><form><input id="lvq" type="search" enterkeyhint="search" autocomplete="off" autocapitalize="words" maxlength="60" placeholder="Player or tournament name" aria-label="Player or tournament name" value="${esc(q)}"><button aria-label="Search"><svg viewBox="0 0 24 24" width="26" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" aria-hidden="true"><circle cx="10.5" cy="10.5" r="6.500"/><path d="m16 16 5 5"/></svg></button></form><div id="lvr" style="display:grid;gap:12px"><p>Search your player or tournament to tune in for live scores.</p></div>`;
      root.querySelector('form').onsubmit = e => { e.preventDefault(); q = root.querySelector('#lvq').value.trim(); document.activeElement?.blur(); results() };
      if (q) results(); else count();
    }

    async function results(quiet) {
      stop(); const t = turn, box = root.querySelector('#lvr'), w = words(q).slice(0, 5);
      if (!q) return count();
      if (!w.length) { box.innerHTML = note('Type a whole name', 'At least one word with two letters or more, such as a player’s first name.'); return }
      if (!quiet) box.innerHTML = '<p>Searching</p>';
      try {
        let L;
        if (demo) L = Object.entries(DEMO).map(([k, m]) => [k, open(m)]).filter(([, d]) => { const all = words([...d.n, d.ev].join(' ')); return w.every(x => all.includes(x)) });
        else {
          const sets = await Promise.all(w.map(x => get(`/s/${encodeURIComponent(x)}.json`))), day = Date.now() - DAY;
          const ids = Object.entries(sets[0] || {}).filter(([k, v]) => v > day && sets.every(s => s?.[k])).sort((a, b) => b[1] - a[1]).slice(0, 40).map(x => x[0]);
          L = (await Promise.all(ids.map(async k => { const m = await get(`/m/${encodeURIComponent(k)}.json`); return [k, m && open(m)] }))).filter(x => x[1]);
        }
        if (t !== turn) return;
        const live = d => state(d) === 'Live' ? 0 : 1;
        L.sort((a, b) => live(a[1]) - live(b[1]) || b[1].at - a[1].at);
        box.innerHTML = L.length ? `<p><b>${L.length === 1 ? '1 match' : L.length + ' matches'} found</b></p>` + L.map(([k, d]) => `<button class="lvm" data-k="${esc(k)}">${board(d)}<p>${tag(d)}${esc(d.ev)}</p></button>`).join('') : note('No live match found', 'Use whole words and check the spelling, or ask the scorer if the match is shared.');
        box.onclick = e => { const b = e.target.closest('[data-k]'); if (b) show(b.dataset.k) };
        if (!demo) timer = setTimeout(() => t === turn && results(true), 20000);
      } catch { if (t === turn && !quiet) box.innerHTML = note('No internet', 'Check this phone’s connection, then search again.'); else if (t === turn) timer = setTimeout(() => t === turn && results(true), 20000) }
    }

    /* an iPhone saves pictures from its share list; other phones and computers download them */
    let told = '', toldOff = 0;
    const note2 = t => { const n = root.querySelector('.lvs .n'); if (n) n.textContent = t };
    async function save(d) {
      const say = t => { told = t; note2(t); clearTimeout(toldOff); toldOff = setTimeout(() => { told = ''; note2('') }, 8000) };
      try {
        const c = await picture(d), name = `${(d.s || d.n).join(' v ').replaceAll('/', ' and ')} ${d.st === 'final' ? 'result' : 'live score'}`.replace(/[^\p{L}\p{M}\p{N} ._-]/gu, '');
        if (image) return image(c, name);
        const f = new File([await new Promise((y, n) => c.toBlob(b => b ? y(b) : n(), 'image/jpeg', .92))], name + '.jpg', {type: 'image/jpeg'});
        if (/iP(hone|ad|od)/.test(navigator.userAgent) || navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1) if (navigator.canShare?.({files: [f]})) { try { await navigator.share({files: [f]}) } catch (e) { if (e.name !== 'AbortError') throw e } return }
        const a = document.createElement('a'); a.href = URL.createObjectURL(f); a.download = f.name; document.body.append(a); a.click(); a.remove(); setTimeout(() => URL.revokeObjectURL(a.href), 60000);
        say('Saved with your downloads.');
      } catch { say('The picture couldn’t be saved. Take a screenshot instead.') }
    }

    function paint(d) {
      last = d;
      const R = d.R || [], s = d.s || d.n;
      root.innerHTML = `<div class="lvs" style="display:grid;gap:14px"><p class="c">${tag(d)}${esc(d.ev)}</p>${d.imp && state(d) === 'Live' ? `<p class="c"><em class="im${/^Match/.test(d.imp) ? ' mp' : ''}">${esc(d.imp)}</em></p>` : ''}${board(d, true)}${d.tm ? `<p class="c">${d.st === 'live' ? 'Time played' : 'Match time'} ${esc(d.tm)}</p>` : ''}${d.n.length > 2 ? `<p class="c">${esc(names(d, 0).join(' / '))} v ${esc(names(d, 1).join(' / '))}</p>` : ''}${d.last ? `<p class="c">${esc(d.last)}</p>` : ''}${/^https:\/\/www\.youtube\.com\//.test(d.yt || '') && (d.st === 'live' || d.st === 'warm') ? `<a href="${esc(d.yt)}" target="_blank" rel="noopener">Watch on YouTube</a>` : ''}${R.length ? `<div class="lvt"><h2><span>${esc(s[0])}</span><span>${esc(s[1])}</span></h2>${R.map(([l, a, b, x, y]) => `<div><strong>${esc(a)}</strong><span>${esc(l)}</span><strong>${esc(b)}</strong><u><i style="flex:${+x || 0}"></i><i style="flex:${+y || 0}"></i></u></div>`).join('')}</div><button type="button" data-dl>Download stats</button><p class="n" role="status"></p>` : ''}</div>`;
      const b = root.querySelector('[data-dl]');
      if (b) { b.onclick = () => save(d); note2(told) }
      const a = root.querySelector('a');
      if (a && url) a.onclick = e => { e.preventDefault(); url(a.href) };
      title(state(d) === 'Live' ? 'Updates by itself' : state(d));
    }

    function show(k) {
      stop(); at = k; last = null; const t = turn;
      if (!/^[a-z0-9]{12}$/.test(k)) { root.innerHTML = note('This link isn’t complete', 'Ask for the link again and open all of it.'); return }
      root.innerHTML = '<p>Opening the match</p>'; root.scrollIntoView?.();
      if (demo) return paint(open(DEMO[k]));
      let m = null;
      const gone = () => { if (t === turn) { title(''); root.innerHTML = note('This match isn’t shared now', 'The scorer stopped sharing it, or it ended more than a day ago.') } };
      const poll = async () => { if (t !== turn) return; try { const x = await get(`/m/${k}.json`); if (t !== turn) return; if (!x) return gone(); const d = open(x); if (d) paint(d) } catch { if (t === turn && !last) root.innerHTML = note('No internet', 'The score shows as soon as this phone is online.') } timer = setTimeout(poll, 10000) };
      const old = () => { if (t !== turn) return; if (last) title(state(last) === 'Live' ? 'Updates by itself' : state(last)); timer = setTimeout(old, 60000) };
      if (!self.EventSource) return poll();
      es = new EventSource(`${DATA}/m/${k}.json`);
      const put = e => { if (t !== turn) return; const {path, data} = JSON.parse(e.data) || {}; if (path === '/') m = data; else { const f = path.slice(1); if (!f.includes('/')) { m = {...m}; if (data === null) delete m[f]; else m[f] = data } } if (m === null || !m) return gone(); const d = open(m); if (d) paint(d) };
      es.addEventListener('put', put);
      es.addEventListener('patch', e => { if (t !== turn) return; const {data} = JSON.parse(e.data) || {}; m = {...m, ...data}; const d = open(m); if (d) paint(d) });
      es.addEventListener('cancel', () => { es?.close(); es = null; gone() });
      es.onerror = () => { if (t === turn && es?.readyState === 2) { es = null; clearTimeout(timer); poll() } else if (t === turn && !last) root.innerHTML = note('Connecting', 'The score shows as soon as this phone is online.') };
      timer = setTimeout(old, 60000);
    }

    if (id) show(id); else if (search) find(); else root.innerHTML = note('Open the link from the scorer', 'Each shared match has a link of its own.');
    return {back() { if (at && search) { find(); return true } return false }, stop, show}
  }};
})();
