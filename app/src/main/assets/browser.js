/* Runs before the scoring page when it is opened in a browser, such as on an iPhone. It does what the app does on an Android scoring phone:
   keeps players and matches (on the camera phone), speaks the score, and sends the score until the camera phone has it. */
{
const {data, token} = CL, base = '/' + token, WAIT = 'cl-wait-' + token.slice(0, 8);
let wait = {}, saving = false;
try { wait = JSON.parse(localStorage.getItem(WAIT)) || {} } catch {}
for (const k in wait) if (wait[k] === null) delete data[k]; else data[k] = wait[k];
const park = () => { try { localStorage.setItem(WAIT, JSON.stringify(wait)) } catch {} };
const send = async (path, body) => {
  const stop = new AbortController, t = setTimeout(() => stop.abort(), 8000);
  try { return (await fetch(base + path, {method: 'POST', body, signal: stop.signal})).status } catch { return 0 } finally { clearTimeout(t) }
};
/* out of range, saves wait here and go to the camera phone later */
async function save() {
  if (saving) return;
  saving = true;
  for (const k of Object.keys(wait)) {
    const v = wait[k], s = await send('/keep', JSON.stringify({k, v}));
    if (s !== 204) break;
    if (wait[k] === v) { delete wait[k]; park() }
  }
  saving = false;
}
const tell = m => setTimeout(() => self.phone(m)), rnd = () => Array.from(crypto.getRandomValues(new Uint8Array(12)), b => b.toString(16).padStart(2, '0')).join('');

/* the link, the same conversation as Desk.java */
const session = rnd();
let line = null, id = '', trusted = false, solo = false, taken = false, heard = 0, view = null, version = 0, acked = 0, live = null, pics = [], has = null, tries = 0, tried = 0, busy = false, more = false, retry = 0;
function open() {
  if (line || solo || taken || document.hidden) return;
  id = rnd(); heard = Date.now(); trusted = false;
  const l = line = new EventSource(base + '/hear?' + id);
  l.onopen = () => send('/say?' + id, JSON.stringify({token}));
  l.onmessage = e => { if (l === line) { heard = Date.now(); hear(JSON.parse(e.data)) } };
  l.onerror = () => { if (l === line) lost() };
}
function lost() {
  line?.close(); line = null;
  if (trusted) tell({t: 'link', on: false});
  trusted = false;
  clearTimeout(retry); retry = setTimeout(open, 2000);
}
function hear(m) {
  if (m.taken) { taken = true; lost(); return tell({t: 'trouble', text: 'Another phone is scoring now. Reload this page to score here.'}) }
  if (m.token) { trusted = true; acked = 0; has = null; tries = tried = 0; tell({t: 'trouble', text: ''}); tell({t: 'link', on: true}); save(); return push() }
  if (!trusted) return;
  if (m.s === session) acked = Math.max(acked, m.ack);
  if (live && live.id === m.live) live = null;
  if (Array.isArray(m.has)) has = m.has;
  tell({...m, t: 'camera', sent: acked >= version});
}
async function push() {
  if (!line || !trusted) return;
  if (busy) { more = true; return }
  busy = true;
  const m = {s: session}, n = id;
  if (view && acked < version) { m.v = version; m.view = view }
  if (live) m.live = live;
  const s = await send('/say?' + n, JSON.stringify(m));
  busy = false;
  if (n === id && s !== 204) lost();
  else if (n === id && has && tries < 4 && Date.now() - tried > 8000) {
    /* players' photos the camera phone doesn't have yet, after the score */
    const need = pics.filter(p => !has.includes(p.k));
    if (need.length) { tries++; tried = Date.now(); for (const p of need) await send('/say?' + n, JSON.stringify({s: session, pic: {k: p.k, i: 0, n: 1, d: p.d}})) }
  }
  if (more) { more = false; push() }
}
setInterval(() => { if (line && Date.now() - heard > 13000) lost(); else { open(); push() } if (Object.keys(wait).length) save() }, 3000);
document.addEventListener('visibilitychange', () => { if (!document.hidden) { if (line && Date.now() - heard > 6000) lost(); clearTimeout(retry); open(); push() } });

/* the umpire's recorded calls play like music, so they come out of a connected speaker and ignore silent mode. An iPhone allows that
   after the first tap, and only for the player that was started by it */
const A = new Audio, HUSH = 'data:audio/wav;base64,UklGRiwAAABXQVZFZm10IBAAAAABAAEARKwAAIhYAQACABAAZGF0YQgAAAAAAAAAAAAAAA==';
let calling = '', url = '', free = false;
try { if (navigator.audioSession) navigator.audioSession.type = 'playback' } catch {}
const called = () => { const i = calling; calling = ''; if (i) tell({t: 'said', id: i}) };
A.onended = A.onerror = called;
const allow = () => { if (free || calling) return; A.src = HUSH; A.play().then(() => { free = true }, () => {}) };
for (const e of ['touchend', 'click']) document.addEventListener(e, allow, true);
function call(m) {
  const b = atob(m.data.slice(m.data.indexOf(',') + 1)), u = new Uint8Array(b.length);
  for (let i = 0; i < b.length; i++) u[i] = b.charCodeAt(i);
  A.pause(); called(); URL.revokeObjectURL(url);
  calling = m.id; A.src = url = URL.createObjectURL(new Blob([u], {type: 'audio/wav'}));
  A.play().then(() => { free = true }, e => { if (e.name !== 'AbortError') called() });
}

/* the phone's own voices */
const S = self.speechSynthesis, LAND = {GB: 'British', IN: 'Indian', AU: 'Australian', US: 'American', IE: 'Irish', ZA: 'South African'}, RANK = ['GB', 'IN', 'AU', 'US'];
const JOKES = /^(Albert|Bad News|Bahh|Bells|Boing|Bubbles|Cellos|Good News|Jester|Organ|Superstar|Trinoids|Whisper|Wobble|Zarvox|Fred|Junior|Kathy|Ralph|Eddy|Flo|Grandma|Grandpa|Reed|Rocko|Sandy|Shelley)\b/;
const land = v => v.lang.replace('_', '-').split('-')[1] || '', rank = v => (RANK.indexOf(land(v)) + 5) % 5;
let voices = [];
function list() {
  voices = (S?.getVoices() || []).filter(v => /^en/i.test(v.lang) && v.localService && !JOKES.test(v.name)).sort((a, b) => rank(a) - rank(b) || a.name.localeCompare(b.name));
  if (voices.length) tell({t: 'voices', list: voices.map(v => ({id: v.voiceURI, name: `${v.name.replace(/ \(.*/, '')} (${LAND[land(v)] || 'English'})`}))});
}
if (S) S.onvoiceschanged = list;

self.Phone = {
  load: () => JSON.stringify(data),
  keep(k, v) { wait[k] = v ?? null; park(); save(); return true },
  post(text) {
    const m = JSON.parse(text);
    if (m.t === 'hello') { solo = !!m.solo; tell({t: 'start', paired: true, scoring: true, share: false, save: false}); list(); open() }
    else if (m.t === 'solo') { solo = m.on; taken = false; if (solo) { line?.close(); line = null; trusted = false } else open() }
    else if (m.t === 'say' && S) { if (!m.add) S.cancel(); const u = new SpeechSynthesisUtterance(m.text), v = voices.find(v => v.voiceURI === m.voice); u.lang = 'en-GB'; if (v) { u.voice = v; u.lang = v.lang } u.rate = .95; u.pitch = .88; if (m.id) u.onend = u.onerror = () => tell({t: 'said', id: m.id}); S.speak(u) }
    else if (m.t === 'play') call(m);
    else if (m.t === 'hush') { S?.cancel(); if (calling) { A.pause(); called() } }
    else if (m.t === 'view') { view = m.view; version++; push() }
    else if (m.t === 'pics') { pics = m.list; tries = tried = 0; push() }
    else if (m.t === 'send') location.href = 'whatsapp://send?text=' + encodeURIComponent(m.text);
    else if (m.t === 'live') { live = {id: rnd(), on: m.on}; push() }
  }
};
document.body.classList.add('web');
/* the browser's own back gesture goes one page back inside Centreline instead of leaving the match */
history.pushState(0, '');
addEventListener('popstate', () => { history.pushState(0, ''); tell({t: 'back'}) });
}
