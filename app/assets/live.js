// Connects the prototype to the truck. Runs only inside the app, where MainActivity provides window.Dash.
// Rule: a value the radio does not supply shows as a dash. Nothing here falls back to the sample numbers.
(() => {
if (!window.Dash) return;
// live.css keeps the page hidden until this and features.js have run, so sample numbers can never appear.
let failed = false;
function fail(e) {
  if (failed) return; failed = true; console.error('dash failed', e);
  document.body.innerHTML = '<div class="broke"><h1>The dash hit a problem</h1><p></p><button>Open CarPlay</button><button>Restart the dash</button></div>';
  document.querySelector('.broke p').textContent = String(e && e.message || e);
  const [c, r] = document.querySelectorAll('.broke button'); c.onclick = () => Dash.carplay(); r.onclick = () => location.replace(location.pathname);
}
addEventListener('error', e => fail(e.error || e.message));
const $ = (s, r = document) => r.querySelector(s), $$ = (s, r = document) => [...r.querySelectorAll(s)];
const icon = n => `<svg class="i"><use href="#i-${n}"/></svg>`;
const esc = s => String(s).replace(/[&<>"]/g, c => ({'&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;'}[c]));
const set = (el, v, unit = '') => { if (!el) return; const none = v === null || v === undefined; el.classList.toggle('none', none);
  el.innerHTML = none ? '–' : `${esc(v)}${unit ? ` <small>${unit}</small>` : ''}`; };
const S = {can: {}, frames: new Map(), car: {}, gps: {}, radio: {band: 0, presets: []}, plots: {}, drive: {}, prefs: {}, obd: {state: 'waiting', live: false, values: {}}};
window.D = {S, $, $$, set, esc, icon};
const FM = f => f >= 6400 && f <= 10800;

/* ---------- screens ---------- */
SCREENS.push('apps', 'test');
SCREENS.splice(SCREENS.indexOf('carplay'), 1);
$('.s-carplay').style.display = 'none'; // the real CarPlay app opens instead
$('.s-carplay').innerHTML = '<div class="alert"></div>'; // the prototype's go() looks for this
ST.length = 0; for (const k in NAMES) delete NAMES[k]; // no made-up stations on the tuner scale
$('.dock').insertAdjacentHTML('beforebegin', `
  <section class="screen s-apps" aria-label="All apps"><div class="grid"><p class="note">Loading your apps…</p></div></section>
  <section class="screen s-test" aria-label="Test">
    <div class="t-can"><h2>From the truck and radio</h2><p class="note" id="tws"></p><div id="frames"></div></div>
    <div class="t-car"><h2>Vehicle service</h2><p class="note" id="cars"></p><div id="vals"></div></div>
    <div class="t-do"><h2>Try it</h2>
      <button class="go" id="t-alert">Test alert over CarPlay</button><button id="t-mark">Mark this moment</button>
      <button id="t-on">Turn on the FM tuner</button>
      <div class="row2"><button data-r="seek,-1">Seek down</button><button data-r="seek,1">Seek up</button><button data-r="step,-1">Step down</button><button data-r="step,1">Step up</button></div>
      <div class="row2"><button data-light="-1">Radio dimmer</button><button data-light="1">Radio brighter</button></div><button id="t-home">Home screen setting</button><p class="note" id="t-msg"></p><p class="note" id="t-log"></p></div>
  </section>`);
const plain = go;
const nav = s => { plain(s, root.dataset.theme); if (s === 'apps') loadApps(); };
Object.assign(D, {plain, nav, apps: () => apps});
$$('[data-go]').forEach(b => b.onclick = () => b.dataset.go === 'carplay' ? (Dash.carplay() || say('The CarPlay app is not installed')) : nav(b.dataset.go));
const dock = l => $(`.dock [aria-label="${l}"]`);
Object.assign(dock('All apps').dataset, {go: 'apps'}); dock('All apps').onclick = () => nav('apps');
dock('Phone').onclick = () => Dash.openPackage('com.tw.bt');
const t = dock('Rear camera'); t.setAttribute('aria-label', 'Test'); t.innerHTML = icon('wr'); t.dataset.go = 'test'; t.onclick = () => nav('test');
$('.dock .out').style.visibility = 'hidden';
window.onHome = () => nav('home');
const say = m => { $('#t-msg').textContent = m; };

/* ---------- app drawer ---------- */
let apps = null;
function loadApps() {
  if (apps) return;
  setTimeout(() => { apps = JSON.parse(Dash.apps());
    $('.s-apps .grid').innerHTML = apps.map((a, i) => `<button data-app="${i}"><img src="${a.icon}" alt=""><span>${esc(a.name)}</span></button>`).join('');
    $$('[data-app]').forEach(b => b.onclick = () => Dash.open(apps[b.dataset.app].id)); if (D.onApps) D.onApps(); }, 30);
}
window.onAppsChanged = () => { apps = null; loadApps(); };

/* ---------- home ---------- */
$('.gear').innerHTML = '<span class="on">\u00a0</span>'; // filled in only while a data adapter reports a gear
$('.fuel').innerHTML = '<div class="row"><div><b id="range"></b> <span>mi range</span></div><span id="ago"></span></div>';
// With a data adapter connected, engine and transmission readings take the place of the trip and GPS ones.
const TILES = {gps: [['instant', 'Right now'], ['average', 'Average'], ['battery', 'Battery'], ['driving', 'This drive'], ['alt', 'Elevation'], ['heading', 'Heading']],
  obd: [['rpm', 'Engine'], ['trans', 'Trans temp'], ['coolant', 'Coolant'], ['battery', 'Battery'], ['instant', 'Right now'], ['average', 'Average']]};
let tiled = '';
function layout() {
  const want = S.obd.live ? 'obd' : 'gps'; if (want === tiled) return; tiled = want;
  $('.met').innerHTML = TILES[want].map(([k, n]) => `<div><span>${n}</span><b data-v="${k}"></b></div>`).join('');
  $('.vit').innerHTML = (want === 'obd' ? [['Trans temp', 'trans'], ['Coolant', 'coolant'], ['Battery', 'battery']] : [['Battery', 'battery'], ['Average', 'average'], ['Range', 'range']]).map(([n, k]) => `<div><span>${n}</span><b data-v="${k}"></b></div>`).join('');
}
const obd = k => S.obd.live && S.obd.values[k] != null ? S.obd.values[k] : null, whole = v => v == null ? null : Math.round(v).toLocaleString('en-US');
const COMPASS = ['N', 'NE', 'E', 'SE', 'S', 'SW', 'W', 'NW'];

/* ---------- CAN messages (Topway 0x501), decoded the way the radio's own Toyota pages do ---------- */
const u16 = (b, i) => b[i] * 256 + b[i + 1], tenth = n => n === 0xffff ? null : (n / 10).toFixed(1);
const CAN = {
  0x21: b => ({range: u16(b, 4)}) /* average speed and minutes driven come first, but this truck always sends 0 for both */,
  0x23: b => ({average: tenth(u16(b, 1)), trips: [1, 2, 3, 4, 5].map(i => tenth(u16(b, 1 + 2 * i)))}),
};
const NAMES_ = {0x21: 'Trip: speed, time, range', 0x22: 'Fuel use right now', 0x23: 'Fuel use by trip', 0x24: 'Doors and body (not decoded)', 0x25: 'Tires (unconfirmed)', 0x26: 'Vehicle settings', 0x27: 'Fuel use by minute'};
const WHAT = {0x401: 'Tuner', 0x402: 'Preset', 0x404: 'Station text', 0x405: 'Radio text', 0x406: 'Tuner region', 0x301: 'Audio source', 0x10a: 'Radio setup', 0x201: 'System', 0x202: 'System 202', 0x203: 'System 203'};
const bytes = d => d.split(' ').map(h => parseInt(h, 16));

window.onFrame = f => {
  if (failed) return;
  S.frames.set(f.what + '/' + f.id, f);
  if (f.what === 0x501 && CAN[f.id]) { const b = bytes(f.data); try { Object.assign(S.can, CAN[f.id](b), {at: f.at}); } catch (e) { /* short message */ } }
  if (f.what === 0x401) {
    // This firmware sends flags, frequency (10 kHz steps on FM, 1 kHz on AM), program type, then 8 characters of name.
    const b = /^([0-9A-F]{2} ){3}/.test(f.data) ? bytes(f.data) : null;
    if (f.id === 0 && b) { const n = u16(b, 2); if (n !== S.radio.freq) { S.radio.freq = n; S.radio.name = ''; } }
    if (f.id === 1) S.radio.band = f.arg2;
  }
  if (f.what === 0x301) { S.source = f.id & 0x8f; playing(); } // 1 is the tuner, 0 is nothing
  if (f.what === 0x404 && f.id === 0) S.radio.name = f.data.trim();
  if (f.what === 0x402 && f.id < 18) S.radio.presets[f.id] = {f: f.arg2, name: f.data.trim()};
  if (f.what === 0x401 || f.what === 0x402 || f.what === 0x404) radio();
};

/* ---------- radio ---------- */
const mhz = f => FM(f) ? (f / 100).toFixed(1) : String(f);
function radio() {
  const r = S.radio, on = r.freq > 0, fm = on && FM(r.freq);
  if (fm) tune(r.freq / 100);
  $('#scale').style.visibility = fm ? '' : 'hidden';
  $$('[data-freq]').forEach(e => { e.textContent = on ? mhz(r.freq) : '–'; e.nextElementSibling.textContent = !on ? '' : fm ? 'MHz' : 'kHz'; });
  $$('[data-name]').forEach(e => e.textContent = r.name || (on ? 'No station name' : 'Tuner has not reported'));
  if (!$('.fm').classList.contains('other')) $('.fm .hd span').textContent = on && !fm ? 'AM radio' : 'FM radio';
  $$('.band button').forEach((b, i) => b.classList.toggle('on', on ? (i === 0) === fm : i === 0));
  if (D.presets && D.presets()) return; // the dash's own saved stations
  [['.fm .pr button', (p) => mhz(p.f)], ['.presets button', (p) => `<b>${mhz(p.f)}</b><span>${esc(p.name || '')}</span>`]].forEach(([q, h]) => $$(q).forEach((b, i) => {
    const p = r.presets[i], ok = p && p.f > 0; b.innerHTML = ok ? h(p) : '<span class="none">–</span>'; b.classList.toggle('sel', !!ok && p.f === r.freq);
    b.onclick = () => { if (ok) { sound(); Dash.radio('preset', i, r.band); } }; }));
}
$('.rds').textContent = ''; // the prototype still toggles it, so keep the element
// Tuning is silent until the tuner is the audio source, so every tuning button also turns the sound on.
const sound = () => { if (S.source !== 1) Dash.radio('on', 0, 0); };
Object.assign(D, {sound, radio});
const PLAY = '<svg class="i" viewBox="0 0 24 24"><path class="f" d="M7 4.500v15l12.500-7.500z"/></svg>';
$$('.fm .seek button').forEach(b => { b.innerHTML = icon(b.dataset.seek > 0 ? 'next' : 'prev'); });
$('.fm .seek button').insertAdjacentHTML('afterend', '<button class="play"></button>');
$('.tuner .band').insertAdjacentHTML('afterend', '<button class="play"></button>');
function playing() { const on = S.source === 1; $$('.play').forEach(b => { b.classList.toggle('on', on); b.setAttribute('aria-label', on ? 'Turn radio off' : 'Play radio');
  b.innerHTML = on ? icon('pause') : PLAY; b.onclick = () => Dash.radio(on ? 'off' : 'on', 0, 0); }); }
playing(); D.PLAY = PLAY;
$$('[data-seek]').forEach(b => b.onclick = () => { sound(); Dash.radio('seek', +b.dataset.seek, 0); });
$$('.band button').forEach((b, i) => b.onclick = () => Dash.radio('band', i ? 2 : 0, 0));
$('#scale').onpointerdown = $('#scale').onpointermove = null; // direct tuning is not confirmed yet

/* ---------- volume, clock, night mode ---------- */
window.onVolume = v => { $('#vol').textContent = v < 0 ? '–' : v; };
$$('[data-vol]').forEach(b => b.onclick = () => Dash.volume(+b.dataset.vol));
const clocks = [$('.fm .hd span:last-child'), $('.tuner .hd .sub')];
$('#night').onclick = () => { plain(stage.dataset.screen, root.dataset.theme === 'day' ? 'night' : 'day'); };

/* ---------- truck, trail and live data: only what is real ---------- */
$$('.psi').forEach((p, i) => { p.classList.remove('low'); set($('b', p), null); $('small', p).textContent = ''; $('span', p).textContent = ['Front left', 'Front right', 'Rear left', 'Rear right'][i]; });
$('.side dl').innerHTML = '<dt>Range</dt><dd id="s-range"></dd><dt>Average</dt><dd id="s-avg"></dd><dt>Battery</dt><dd id="s-bat"></dd><dt>Tires</dt><dd id="s-tires"></dd><dt>Doors</dt><dd id="s-doors"></dd><dt class="s-out" hidden>Outside</dt><dd class="s-out" id="s-outside" hidden></dd>';
$('.bright').remove(); $$('.tog button:not(#night)').forEach(b => b.remove());
{ const T = $('.tr'); $('.prof', T).style.visibility = 'hidden'; const [e, h] = $$('.row>div', T); e.innerHTML = '<b id="r-alt"></b><span>elevation</span>'; h.innerHTML = '<b id="r-head"></b><span>heading</span>';
  $('.rec', T).remove(); }
$('.log dl').innerHTML = '<dt>Truck messages</dt><dd id="l-can"></dd><dt>Changes saved</dt><dd id="l-lines"></dd><dt>Data adapter</dt><dd id="l-obd"></dd>';
{ const [m, s] = $$('.log button'); m.onclick = () => { Dash.mark(); m.textContent = 'Marked'; setTimeout(() => m.textContent = 'Mark this moment', 1200); }; s.remove(); }
const PLOTS = [['Speed', 'mph', () => S.speed, 0, 80], ['Battery', 'V', () => S.battery, 11, 15], ['Right now', 'mpg', () => S.drive.mpgNow, 0, 40], ['Elevation', 'ft', () => S.alt, null, null],
  ['Engine', 'rpm', () => obd('rpm'), 0, 6000], ['Trans temp', '°F', () => obd('transPan'), 60, 260], ['Coolant', '°F', () => obd('coolant'), 60, 260]];
const SHOWN = {gps: ['Speed', 'Battery', 'Right now', 'Elevation'], obd: ['Speed', 'Engine', 'Trans temp', 'Coolant']};
PLOTS.forEach(p => S.plots[p[0]] = []);
function livePlots() {
  $('#plots').onpointermove = $('#plots').onpointerleave = null;
  $('#plots').innerHTML = SHOWN[tiled].map(n => PLOTS.find(p => p[0] === n)).map(([n, u, , lo, hi]) => {
    const d = S.plots[n], known = d.filter(v => v != null), last = d[d.length - 1];
    if (lo === null) { const m = known.length ? known.reduce((a, b) => a + b) / known.length : 0; lo = Math.min(m - 50, ...known); hi = Math.max(m + 50, ...known); }
    let path = '', pen = false; d.forEach((v, i) => { if (v == null) { pen = false; return; } path += `${pen ? 'L' : 'M'}${((60 - d.length + 1 + i) / 60 * 640).toFixed(1)} ${(92 - (Math.min(hi, Math.max(lo, v)) - lo) / (hi - lo) * 80).toFixed(1)}`; pen = true; });
    const f = v => v == null ? '–' : u === 'V' ? v.toFixed(1) : Math.round(v).toLocaleString('en-US');
    return `<div class="plot"><div><span>${n}</span><b>${f(last)}</b> <small>${u}</small></div><svg viewBox="0 0 640 104" preserveAspectRatio="none"><path d="M0 12H640M0 92H640" stroke="var(--line)" stroke-width="1.5"/><path d="${path}" fill="none" stroke="var(--blue)" stroke-width="3" vector-effect="non-scaling-stroke"/></svg><div class="lim"><span>${f(hi)}</span><span>${f(lo)}</span></div></div>`;
  }).join('') + '<div class="axis"><span>60 s ago</span><span>30 s ago</span><span>now</span></div>';
}

/* ---------- test page ---------- */
$('#t-alert').onclick = () => say(Dash.alertOverCarplay() ? 'Opening CarPlay. The alert appears in 10 seconds.' : S.state.overlay ? 'The CarPlay app is not installed' : 'Allow "display over other apps", then come back and try again.');
$('#t-mark').onclick = () => { Dash.mark(); say('Marked at ' + new Date().toLocaleTimeString()); };
$('#t-on').onclick = () => say(Dash.radio('on', 0, 0) ? 'Asked the radio to switch to FM.' : 'The radio link is not open.');
$$('[data-light]').forEach(b => b.onclick = () => say(Dash.radioLight(+b.dataset.light) ? 'Sent. Did the screen change?' : 'The radio did not accept that.'));
$('#t-home').onclick = () => Dash.homeSettings() || say('This radio has no such setting. Press its Home button and pick 4Runner Dash.');
$$('[data-r]').forEach(b => b.onclick = () => { const [c, a] = b.dataset.r.split(','); say(Dash.radio(c, +a, 0) ? 'Sent.' : 'The radio link is not open.'); });
const known = v => v != null && !/^(-1(\.0)?|\[(-1(\.0)?(, )?)+\]|null|error)$/.test(v);
function test(s) {
  const now = Date.now();
  $('#tws').textContent = 'Radio link: ' + s.tw; $('#cars').textContent = `Service: ${s.car}. Data adapter: ${S.prefs.obd !== '1' ? 'off' : S.obd.text || S.obd.state}`;
  $('#frames').innerHTML = [...S.frames.values()].sort((a, b) => (b.what === 0x501) - (a.what === 0x501) || a.what - b.what || a.id - b.id).map(f => {
    const n = f.what === 0x501 ? NAMES_[f.id] || 'Unknown' : (WHAT[f.what] || 'Message ' + f.what.toString(16)) + ' ' + f.id;
    return `<div class="fr${now - f.changed < 4000 ? ' hot' : ''}"><div><span>${n}</span><span>${f.what === 0x501 ? '0x' + f.id.toString(16) : f.arg2}</span></div>${f.data ? `<code>${esc(f.data)}</code>` : ''}</div>`; }).join('');
  $('#vals').innerHTML = Object.entries(S.obd.values).map(([k, v]) => `<div class="kv"><span>adapter: ${k}</span><b>${esc(v)}</b></div>`).join('') + Object.entries(S.car).sort((a, b) => known(b[1]) - known(a[1])).map(([k, v]) => `<div class="kv"><span>${k}</span><b class="${known(v) ? '' : 'none'}">${known(v) ? esc(v) : '–'}</b></div>`).join('');
  $('#t-log').textContent = `Bluetooth ${s.call.bt}, call code ${s.call.status}, brightness ${s.bright}%. ${s.lines} changes saved to ${s.log}`;
}

/* The transmission says first gear in Park too, so without the shifter's position a gear only counts while moving. */
function shifted(reverse, shifter, gear, mph) {
  if (reverse === 1) return 'Reverse';
  if (shifter) return ['Park', 'Reverse', 'Neutral', gear || 'Drive'][shifter - 1];
  return mph > 2 ? gear : '';
}

/* ---------- once a second ---------- */
function tick() {
  if (failed) return;
  const s = JSON.parse(Dash.state()), now = Date.now(); S.car = s.values || {};
  S.state = s; S.drive = s.drive; S.prefs = s.drive.prefs; S.obd = s.obd; layout();
  const g = S.drive, live = now - (S.can.at || 0) < 10000, c = live ? S.can : {};
  S.speed = g.speed; if (S.speed != null && S.speed < 1.5) S.speed = 0; // GPS drifts while parked
  S.alt = g.alt; S.battery = g.volts; S.heading = g.bearing == null ? null : COMPASS[Math.round(g.bearing / 45) % 8];
  set($('.speed b'), S.speed == null ? null : Math.round(S.speed)); $('.speed span').textContent = 'mph, GPS';
  const range = live && c.range !== 0xffff ? c.range : null, avg = c.average, bat = S.battery == null ? null : S.battery.toFixed(1), alt = S.alt == null ? null : Math.round(S.alt).toLocaleString('en-US');
  set($('#range'), range); const fuel = obd('fuel'), gear = obd('gear'); $('#ago').textContent = fuel != null ? fuel.toFixed(1) + ' gal' : live ? '' : 'Truck is quiet';
  $('.gear span').textContent = shifted(g.reverse, obd('shifter'), gear >= 1 && gear <= 5 ? 'Gear ' + gear : '', obd('speed')) || '\u00a0'; // the space keeps the layout still
  // Counted from the first movement to the latest GPS fix. No drive yet is 0:00, unless GPS is silent too.
  const min = g.trip ? Math.max(0, Math.floor((g.trip.end - g.trip.start) / 60000)) : g.speed == null ? null : 0;
  const val = {instant: [g.mpgNow == null ? null : g.mpgNow.toFixed(1), 'mpg'], average: [avg, 'mpg'], battery: [bat, 'V'], driving: [min == null ? null : `${Math.floor(min / 60)}:${String(min % 60).padStart(2, '0')}`, 'h:mm'], alt: [alt, 'ft'], heading: [S.heading, ''], range: [range, 'mi'],
    rpm: [whole(obd('rpm')), 'rpm'], trans: [whole(obd('transPan')), '°F'], coolant: [whole(obd('coolant')), '°F']};
  for (const k in val) $$(`[data-v="${k}"]`).forEach(e => set(e, ...val[k]));
  $$('.met>div,.vit>div').forEach(e => { const k = $('[data-v]', e).dataset.v; e.classList.toggle('warn', !!(g.hot.trans && k === 'trans' || g.hot.coolant && k === 'coolant')); });
  set($('#s-range'), range, 'mi'); set($('#s-avg'), avg, 'mpg'); set($('#s-bat'), bat, 'V');
  set($('#r-alt'), alt, 'ft'); set($('#r-head'), S.heading);
  $('#l-can').textContent = [...S.frames.values()].filter(f => f.what === 0x501).length + ' kinds'; $('#l-lines').textContent = s.lines;
  $('#l-obd').textContent = S.prefs.obd !== '1' ? 'Off' : {connected: S.obd.live ? 'Connected' : 'No readings', connecting: 'Connecting', waiting: 'Truck is off', unpaired: 'Not paired'}[S.obd.state] || 'Not connected';
  $$('.s-out').forEach(e => e.hidden = obd('outside') == null); set($('#s-outside'), whole(obd('outside')), '°F');
  const time = new Date().toLocaleTimeString('en-US', {hour: 'numeric', minute: '2-digit'}).replace(/ [AP]M/, ''); clocks.forEach(e => e.textContent = time);
  onVolume(s.volume);
  PLOTS.forEach(([n, , get]) => { const d = S.plots[n], x = get(); d.push(x == null ? null : x); if (d.length > 61) d.shift(); });
  if (stage.dataset.screen === 'data') livePlots();
  if (stage.dataset.screen === 'test') test(s);
  if (D.onTick) D.onTick();
}
JSON.parse(Dash.state()).frames.sort((a, b) => a.at - b.at).forEach(onFrame); // oldest first, so the latest state wins
layout(); radio(); livePlots(); show(); tick(); setInterval(tick, 1000); loadApps();
})();
