// Optional features, each with a switch on the Settings screen. Loaded after live.js, which shares its helpers as window.D.
(() => {
if (!window.D) return;
const {S, $, $$, set, esc, icon, nav, plain} = D;
const P = () => S.prefs || {}, on = k => P()[k] === '1', num = k => parseFloat(P()[k]) || 0;
const list = k => { try { return JSON.parse(P()[k]); } catch (e) { return k === 'doorNames' ? {} : []; } };
const put = (k, v) => { v = typeof v === 'object' ? JSON.stringify(v) : String(v); if (!Dash.set(k, v)) return false; S.prefs[k] = v; return true; };
const n0 = v => Math.round(v).toLocaleString('en-US');
const DIRS = ['north', 'northeast', 'east', 'southeast', 'south', 'southwest', 'west', 'northwest'], dir = b => DIRS[Math.round(b / 45) % 8];
/** Tap and hold, without also firing the tap. */
function press(el, tap, hold) { let t, held; const stop = () => clearTimeout(t);
  el.onpointerdown = () => { held = false; t = setTimeout(() => { held = true; hold(); }, 650); };
  el.onpointerup = el.onpointerleave = el.onpointercancel = stop; el.oncontextmenu = e => e.preventDefault();
  el.onclick = () => { if (!held) tap(); }; }
let toastTimer; function toast(m) { const t = $('#toast'); t.textContent = m; t.classList.add('show'); clearTimeout(toastTimer); toastTimer = setTimeout(() => t.classList.remove('show'), 3500); }

/* ---------- new screens and the side menu ---------- */
const SET = '<svg class="i" viewBox="0 0 24 24"><path d="M4 7h9M17 7h3M4 17h3M11 17h9"/><circle cx="15" cy="7" r="2.200"/><circle cx="9" cy="17" r="2.200"/></svg>';
const MENU = [['truck', 'Tires', icon('tire')], ['data', 'Live data', icon('wave')], ['trips', 'Trips', icon('trip')], ['service', 'Service', icon('wr')], ['settings', 'Settings', SET], ['test', 'Test', icon('find')]];
SCREENS.push('trips', 'service', 'settings', 'phone');
$('.dock').insertAdjacentHTML('beforebegin', `
  <section class="screen s-trips" aria-label="Trips"><nav class="menu"></nav><div class="pane"><div class="cards" id="now"></div><div id="triplist"></div></div></section>
  <section class="screen s-service" aria-label="Service"><nav class="menu"></nav><div class="pane" id="svc"></div></section>
  <section class="screen s-settings" aria-label="Settings"><nav class="menu"></nav><div class="pane" id="sets"></div></section>
  <section class="screen s-phone" aria-label="Phone"><div class="call"><p id="p-bt"></p><h2 id="p-who"></h2><p id="p-num"></p>
    <div class="row2"><button id="p-answer">${icon('phone')}Answer</button><button id="p-hang">${icon('phone')}Hang up</button></div><button id="p-app">Pair a phone or see contacts</button></div>
    <div class="dialer"><div class="kval" id="p-dial"></div><div class="keys">${[1, 2, 3, 4, 5, 6, 7, 8, 9, '*', 0, '#'].map(k => `<button data-dial="${k}">${k}</button>`).join('')}</div>
    <div class="row2"><button id="p-del">Delete</button><button id="p-call" class="go">Call</button></div></div></section>
  <div id="toast" role="status"></div><div id="modal" hidden></div>`);
$$('.menu').forEach(m => { const here = m.closest('.screen').className.match(/s-(\w+)/)[1];
  m.innerHTML = MENU.map(([k, n, i]) => `<button data-nav="${k}" class="${k === here ? 'on' : ''}">${i}${n}</button>`).join(''); });
$$('[data-nav]').forEach(b => b.onclick = () => nav(b.dataset.nav));
const gear = $('.dock [aria-label="Test"]'); gear.setAttribute('aria-label', 'Quick controls'); gear.innerHTML = SET; delete gear.dataset.go; gear.classList.remove('on'); gear.onclick = () => controls();
addEventListener('hashchange', () => { const s = stage.dataset.screen; $('.dock [data-go="truck"]').classList.toggle('on', ['truck', 'data', 'trips', 'service'].includes(s)); draw(); });
function modal(html) { const m = $('#modal'); m.innerHTML = `<div class="sheet">${html}</div>`; m.hidden = false; m.onclick = e => { if (e.target === m) close(); }; return m; }
function close() { $('#modal').hidden = true; $('#modal').innerHTML = ''; }
function keypad(title, start, done) { let v = start ? String(Math.round(start)) : '';
  const m = modal(`<h2>${title}</h2><div class="kval"></div><div class="keys">${[1, 2, 3, 4, 5, 6, 7, 8, 9, 'Clear', 0, 'Save'].map(k => `<button data-k="${k}" class="${k === 'Save' ? 'go' : ''}">${k}</button>`).join('')}</div>`);
  const show = () => { $('.kval', m).textContent = v ? n0(+v) : '0'; }; show();
  $$('[data-k]', m).forEach(b => b.onclick = () => { const k = b.dataset.k; if (k === 'Clear') v = ''; else if (k === 'Save') { close(); done(+v || 0); return; } else if (v.length < 6) v += k; show(); }); }

/* ---------- settings ---------- */
const CORNERS = {br: 'Bottom right', bl: 'Bottom left', tr: 'Top right', tl: 'Top left'};
const step = (k, unit, by, lo, hi, dp = 0) => `<span class="step"><button data-step="${k},${-by},${lo},${hi},${dp}" aria-label="Less">−</button><b>${num(k).toLocaleString('en-US', {minimumFractionDigits: dp, maximumFractionDigits: dp})} ${unit}</b><button data-step="${k},${by},${lo},${hi},${dp}" aria-label="More">+</button></span>`;
const ROWS = [
  ['autoCarplay', 'Start in CarPlay', 'Opens when a phone connects to CarPlay. Never without one, and never in reverse'],
  ['dongleLink', 'Keep the CarPlay dongle awake', 'Stops it from restarting while CarPlay is closed'],
  ['nowPlaying', 'Now playing', 'Home shows the song from other apps, and the radio only while it plays', () => S.state && S.state.playing.allowed ? '' : '<button data-act="allowPlaying">Allow</button>'],
  ['autoDim', 'Day and night brightness', 'Remembers one level for day and one for night', () => S.state && S.state.canDim ? '' : '<button data-act="allowBrightness">Allow</button>'],
  ['readout', 'Readout over CarPlay', 'Speed, battery and elevation. Hides in reverse', () => `<button data-act="corner">${CORNERS[P().readoutCorner]}</button>`],
  ['battery', 'Battery watch', 'Warns if voltage is low while driving', () => step('lowVolts', 'V', 0.1, 12, 13.4, 1)],
  ['trips', 'Trip log', 'Distance, time, mpg and climb for every drive'],
  ['range', 'Low range alert', 'Warns when fuel range gets low', () => step('rangeMiles', 'mi', 10, 10, 120)],
  ['trail', 'Trail screen', 'Elevation graph and road grade from GPS'],
  ['path', 'Save my path', 'Stores your location on this radio only, for the way back', () => '<button data-act="clear">Clear path</button>'],
  ['autoNight', 'Automatic day and night', 'Follows sunrise and sunset where you are'],
  ['service', 'Service reminders', 'Estimates your mileage from GPS'],
  ['favorites', 'Favorite apps', 'Hold an app in the drawer to pin it, up to 3'],
  ['stations', 'Saved stations', 'Hold a preset to save the station you are on'],
  ['doors', 'Door open display', 'Learns your doors one at a time', () => '<button data-act="doors">Set up</button>'],
  ['hotTrans', 'Transmission heat alert', 'Needs the data adapter', () => step('transMax', '°F', 5, 200, 280)],
  ['hotCoolant', 'Engine heat alert', 'Needs the data adapter', () => step('coolantMax', '°F', 5, 215, 250)],
  ['tireWatch', 'Low tire alert', 'Needs the data adapter. Turn it off when you air down', () => step('tirePsi', 'psi', 1, 15, 45)],
  ['codes', 'New engine code alert', 'Needs the data adapter. Says what the check-engine light means'],
  ['fillUps', 'Automatic fill-up log', 'Needs the data adapter. Works out mpg from the fuel gauge'],
  ['obd', 'Truck data adapter', 'Engine, transmission and fuel readings from a Bluetooth OBD-II adapter', () => '<button data-act="adapter">Adapter</button>'],
  ['upload', 'Send drives to Grafana', 'Over Wi-Fi. Never includes your location', () => '<button data-act="address">Address</button>'],
  ['tailscale', 'Keep Tailscale connected', 'Starts it again after the radio has slept'],
  ['updates', 'Automatic updates', 'Gets new versions from GitHub and asks before installing', () => S.state && S.state.update.ready ? '<button data-act="install" class="go">Install</button>' : '<button data-act="check">Check now</button>'],
];
const about = (k, d) => k === 'autoCarplay' && on(k) ? carplayText() : k === 'dongleLink' && on(k) ? dongleText() : k === 'upload' && on(k) ? S.drive.upload : k === 'obd' && on(k) ? adapterText() : k === 'tailscale' && on(k) ? tailscaleText() : k === 'updates' && on(k) && S.state ? S.state.update.text : d;
function settings() {
  const o = S.state && !S.state.overlay ? '<div class="set warn"><div><b>Alerts cannot show over CarPlay yet</b><span>Android needs your permission for that</span></div><button data-act="allow">Allow</button></div>' : '';
  const usb = S.state && S.state.dongle === 'other' ? '<div class="set warn"><div><b>CarPlay can open by itself, even over the backup camera</b><span>Android gives the CarPlay dongle to another app. Tap Fix, tick the “always” box, then OK</span></div><button data-act="dongle">Fix</button></div>' : '';
  $('#sets').innerHTML = o + usb + ROWS.map(([k, n, d, more]) => `<div class="set"><div><b>${n}</b><span data-about="${k}">${esc(about(k, d))}</span></div>${more && on(k) ? more() : ''}<button class="sw ${on(k) ? 'on' : ''}" role="switch" aria-checked="${on(k)}" aria-label="${n}" data-sw="${k}"><i></i></button></div>`).join('');
  $$('[data-sw]').forEach(b => b.onclick = () => { const k = b.dataset.sw; put(k, on(k) ? 0 : 1); apply(); settings(); if (k === 'upload' && on(k) && !P().uploadUrl) address(); if (k === 'obd' && on(k) && !P().obdDevice) adapter(); });
  $$('[data-step]').forEach(b => b.onclick = () => { const [k, by, lo, hi, dp] = b.dataset.step.split(','); put(k, Math.min(+hi, Math.max(+lo, num(k) + +by)).toFixed(+dp)); settings(); });
  $$('[data-act]').forEach(b => b.onclick = () => ACT[b.dataset.act]());
}
const ACT = {
  corner() { const c = Object.keys(CORNERS); put('readoutCorner', c[(c.indexOf(P().readoutCorner) + 1) % 4]); settings(); },
  clear() { const m = modal('<h2>Clear the saved path?</h2><p>This removes every point from the radio. It cannot be undone.</p><div class="row2"><button data-no>Keep it</button><button data-yes class="go">Clear path</button></div>');
    $('[data-no]', m).onclick = close; $('[data-yes]', m).onclick = () => { Dash.clearPath(); close(); toast('Path cleared. A new one starts here.'); }; },
  allowPlaying() { Dash.allowPlaying() || toast('This radio has no page for that permission.'); },
  allowBrightness() { Dash.allowBrightness() || toast('This radio has no page for that permission.'); },
  allow() { Dash.allowOverlays() || toast('This radio has no page for that permission.'); },
  doors, address, adapter,
  dongle() { const m = Dash.keepDongle(); if (m) toast(m); },
  check() { Dash.checkUpdate(); toast('Checking GitHub…'); },
  install() { const m = Dash.installUpdate(); if (m) toast(m); },
};
/* A new version is offered once, parked, on the home screen. After that it waits under Settings. Without GPS the truck may be moving. */
function offer() {
  const u = S.state.update, d = S.drive;
  if (!on('updates') || !u.ready || P().updateSeen === u.version || stage.dataset.screen !== 'home' || !$('#modal').hidden || d.autoIn != null || d.reverse === 1 || d.speed == null || d.speed > 5) return;
  put('updateSeen', u.version);
  const m = modal(`<h2>Version ${esc(u.version)} is ready</h2><p class="news">${esc(u.notes)}</p><p>The dash closes for a moment while it installs. Your settings and trips are kept.</p><div class="row2"><button data-no>Later</button><button data-yes class="go">Install</button></div>`);
  $('[data-no]', m).onclick = () => { close(); toast('It is under Settings when you want it.'); }; $('[data-yes]', m).onclick = () => { close(); ACT.install(); };
}
let wasReady = false, wasDongle = '';
/* What AutoKit, the CarPlay app, says about itself. The dash asks only while this is switched on and the truck is not in reverse. */
function carplayText() { return {phone: 'A phone is connected to CarPlay', dongle: 'Ready. Opens when a phone connects to CarPlay', idle: 'AutoKit is not using the CarPlay dongle. Open CarPlay once and allow it',
  refused: 'AutoKit on this radio does not answer, so CarPlay will not open by itself'}[S.state && S.state.carplay] || 'Checking the CarPlay app…'; }
/* The dongle itself. AutoKit takes it over while CarPlay is open. */
function dongleText() { return {held: 'Connected', phone: 'Connected, and a phone is connected to it', carplay: 'In use by CarPlay', none: 'The dongle is not plugged in',
  other: 'Android gives the dongle to another app. Tap Fix above', lost: 'Lost it. Trying again…'}[S.state && S.state.dongleLink] || 'Checking…'; }
function tailscaleText() { return {up: 'Connected', down: 'Not connected. Starting it…', offline: 'Waiting for the internet', missing: 'Tailscale is not on this radio',
  failed: 'It will not start. Open Tailscale and check that it is signed in'}[S.state && S.state.tailscale] || 'Checking…'; }
/* A Bluetooth OBD-II adapter. Android does the pairing; here it is only chosen. */
function adapterText() {
  const o = S.obd, n = o.name || 'the adapter';
  if (o.state === 'connected') return `Connected to ${n}. ` + (o.sleep > 0 ? `It sleeps after ${o.sleep} quiet minutes` : o.sleep === 0 ? 'It is NOT set to sleep, so unplug it when you park' : 'It does not say whether it sleeps, so check its light after parking');
  return {waiting: 'Waiting for the truck to start', connecting: `Connecting to ${n}…`, unpaired: 'No adapter paired yet. Tap Adapter'}[o.state] || `${o.text}. Trying again`;
}
function adapter() {
  const m = modal('<h2>Truck data adapter</h2><p>With the truck running, press the button on the adapter. Then open Bluetooth settings, pair it, and come back here to choose it.</p><div id="obdlist"></div><p id="obdmsg"></p><div class="row2"><button data-pair>Bluetooth settings</button><button data-no class="go">Done</button></div>');
  $('[data-pair]', m).onclick = () => Dash.bluetooth() || toast('This radio has no Bluetooth settings page.');
  $('[data-no]', m).onclick = () => { close(); settings(); };
  adapters();
}
let shownAdapters = '';
function adapters() {
  const box = $('#obdlist'); if (!box) return;
  const raw = Dash.paired(), all = JSON.parse(raw), chosen = P().obdDevice || (all.find(d => d.name.startsWith('OBDLink')) || {}).id, key = raw + chosen;
  $('#obdmsg').textContent = !all.length ? 'Nothing is paired in Android yet.' : adapterText();
  if (box.childElementCount && key === shownAdapters) return; shownAdapters = key;
  box.innerHTML = all.map((d, i) => `<button data-obd="${i}" class="${d.id === chosen ? 'go' : ''}">${esc(d.name)}</button>`).join('');
  $$('[data-obd]', box).forEach(b => b.onclick = () => { put('obdDevice', all[b.dataset.obd].id); adapters(); });
}
function address() {
  const m = modal(`<h2>Where should drives be sent?</h2><p>The address of VictoriaMetrics on your home network, such as http://192.168.1.10:8428</p><input id="url" inputmode="url" autocapitalize="off" spellcheck="false" value="${esc(P().uploadUrl)}"><p id="urlmsg"></p><div class="row2"><button data-no>Cancel</button><button data-yes class="go">Save</button></div>`);
  $('[data-no]', m).onclick = close;
  $('[data-yes]', m).onclick = () => { const v = $('#url').value.trim(), bad = v ? Dash.uploadProblem(v) : ''; if (bad) { $('#urlmsg').textContent = bad; return; } put('uploadUrl', v); close(); if (v) Dash.uploadNow(); settings(); };
}
const DOORS = ['Driver door', 'Passenger door', 'Rear left door', 'Rear right door', 'Tailgate', 'Hood', 'Ignore'];
let learning = null;
function doors() {
  const m = modal(`<h2>Set up your doors</h2><p>Park first. Close everything, then open one door and tap its name. Repeat for each door.</p><p id="doormsg"></p><div class="doorgrid">${DOORS.map(d => `<button data-door="${d}">${d}</button>`).join('')}</div><div class="row2"><button data-reset>Start over</button><button data-no class="go">Done</button></div>`);
  learning = {base: S.drive.doorBits, bit: null};
  $('[data-no]', m).onclick = () => { learning = null; close(); settings(); };
  $('[data-reset]', m).onclick = () => { put('doorNames', {}); learn(); };
  $$('[data-door]', m).forEach(b => b.onclick = () => { if (learning.bit === null) { toast('Open one door first.'); return; } const n = list('doorNames'); if (b.dataset.door !== 'Ignore') for (const k in n) if (n[k] === b.dataset.door) delete n[k]; n[learning.bit] = b.dataset.door; put('doorNames', n); learn(); });
  learn();
}
function learn() {
  if (!learning || $('#modal').hidden) { learning = null; return; }
  const now = S.drive.doorBits, fresh = [0, 1, 2, 3, 4, 5, 6, 7].filter(b => now >> b & 1 && !(learning.base >> b & 1)), names = list('doorNames');
  learning.base &= now; learning.bit = fresh.length === 1 ? fresh[0] : null;
  $('#doormsg').textContent = fresh.length === 0 ? 'Waiting for a door to open…' : fresh.length > 1 ? 'More than one is open. Close all but one.' : names[fresh[0]] ? `This one is saved as: ${names[fresh[0]]}` : 'I see one open. Which is it?';
  $$('[data-door]').forEach(b => b.classList.toggle('done', Object.values(names).includes(b.dataset.door)));
}

/* ---------- trips ---------- */
const dur = x => { const m = Math.round(x); return m >= 60 ? `${Math.floor(m / 60)} h ${m % 60} min` : `${m} min`; };
const card = (n, v, u) => `<div><span>${n}</span><b class="${v == null ? 'none' : ''}">${v == null ? '–' : esc(v)}${v == null || !u ? '' : ` <small>${u}</small>`}</b></div>`;
let tab = 'drives', shownDrive = null, signal = 'speed';
$('.s-trips .pane').insertAdjacentHTML('afterbegin', '<div class="tabs"><button data-tab="drives">Drives</button><button data-tab="fills">Fill-ups</button></div>');
$('.s-trips .pane').insertAdjacentHTML('beforeend', '<div id="fills"></div><div id="drive"></div>');
$$('[data-tab]').forEach(b => b.onclick = () => { tab = b.dataset.tab; shownDrive = null; trips(); });
$$('[data-nav="trips"]').forEach(b => b.addEventListener('click', () => { shownDrive = null; trips(); }));
function trips() {
  $$('[data-tab]').forEach(b => b.classList.toggle('on', b.dataset.tab === tab));
  $('.tabs').hidden = shownDrive !== null; $('#now').hidden = $('#triplist').hidden = shownDrive !== null || tab !== 'drives'; $('#fills').hidden = shownDrive !== null || tab !== 'fills'; $('#drive').hidden = shownDrive === null;
  if (shownDrive !== null) return drive();
  if (tab === 'fills') return fills();
  const h = JSON.parse(Dash.history()), t = S.drive.trip, v = (h.volts || []).slice(-30), when = x => new Date(x).toLocaleString('en-US', {month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit'});
  $('#now').innerHTML = card(t ? 'This drive' : 'No drive yet', t ? t.miles.toFixed(1) : null, 'mi') + card('Moving', t ? dur(t.moving) : null) + card('Climb', t ? n0(t.climb) : null, 'ft') + card('Voltage at start-up', v.length ? v[v.length - 1].v.toFixed(1) : null, 'V');
  const rows = (h.trips || []).slice().reverse();
  let chart = '';
  if (v.length > 1) { const lo = 11, hi = 15, X = i => i / (v.length - 1) * 1000, Y = q => 70 - (Math.min(hi, Math.max(lo, q)) - lo) / (hi - lo) * 64;
    chart = `<div class="vchart"><span>Voltage at the last ${v.length} start-ups</span><svg viewBox="0 0 1000 76" preserveAspectRatio="none"><path d="M0 ${Y(12.4)}H1000" stroke="var(--line)" stroke-width="2" vector-effect="non-scaling-stroke"/><path d="${v.map((p, i) => (i ? 'L' : 'M') + X(i).toFixed(0) + ' ' + Y(p.v).toFixed(1)).join('')}" fill="none" stroke="var(--blue)" stroke-width="3" vector-effect="non-scaling-stroke"/></svg><span class="cap">The line is 12.4 V. Readings taken after the engine starts are higher.</span></div>`; }
  $('#triplist').innerHTML = chart + (!on('trips') ? '<p class="note pad">The trip log is off. Turn it on under Settings.</p>' : rows.length ? '<p class="note tip">Tap a drive to see its graphs</p>' + rows.map(r => `<div class="trip" role="button" data-drive="${r.start}"><b>${when(r.start)}</b><span>${r.miles.toFixed(1)} mi</span><span>${dur(r.moving)}</span><span>${r.mpg ? r.mpg + ' mpg' : '–'}</span><span>${n0(r.climb)} ft up</span></div>`).join('') : '<p class="note pad">Drives appear here once they are finished.</p>');
  $$('[data-drive]').forEach(b => b.onclick = () => { shownDrive = +b.dataset.drive; trips(); $('.s-trips .pane').scrollTop = 0; });
  const now = $('#now>div'); now.classList.toggle('tap', !!t); now.onclick = () => { if (t) { shownDrive = t.start; trips(); } };
}

/* One drive: pick a reading, see its lowest, average and highest, and a graph. Slide a finger along it to read a moment. */
const SIGNALS = [['speed', 'Speed', 'mph', 0, 20], ['trans', 'Trans temp', '°F', 0, 40], ['converter', 'Converter temp', '°F', 0, 40], ['coolant', 'Coolant', '°F', 0, 40], ['rpm', 'Engine', 'rpm', 0, 1000], ['volts', 'Battery', 'V', 1, 2], ['alt', 'Elevation', 'ft', 0, 100], ['mpg', 'Mpg', 'mpg', 0, 10]];
const LIMIT = {trans: ['hotTrans', 'transMax'], converter: null, coolant: ['hotCoolant', 'coolantMax']};
const clock = x => new Date(x).toLocaleTimeString('en-US', {hour: 'numeric', minute: '2-digit'});
function drive() {
  const g = JSON.parse(Dash.graph(String(shownDrive))), live = S.drive.trip && S.drive.trip.start === shownDrive, day = new Date(shownDrive).toLocaleDateString('en-US', {weekday: 'short', month: 'short', day: 'numeric'});
  const have = g ? SIGNALS.filter(s => g.keys[s[0]]) : [], sel = have.find(s => s[0] === signal) || have[0];
  $('#drive').innerHTML = `<div class="dhead"><button data-back>Back</button><b>${live ? 'This drive' : day + ', ' + clock(shownDrive)}</b></div>` + (!sel ? '<p class="note pad">No graph was saved for this drive.</p>'
    : `<div class="chips">${have.map(s => `<button data-signal="${s[0]}" class="${s === sel ? 'on' : ''}">${s[1]}</button>`).join('')}</div><div class="stats"></div><div class="graph"></div>`);
  $('[data-back]').onclick = () => { shownDrive = null; trips(); };
  if (!sel) return;
  $$('[data-signal]').forEach(b => b.onclick = () => { signal = b.dataset.signal; drive(); });
  const k = g.keys[sel[0]], f = v => v.toLocaleString('en-US', {minimumFractionDigits: sel[3], maximumFractionDigits: sel[3]});
  $('.stats').innerHTML = [['Lowest', k.min], ['Average', k.avg], ['Highest', k.max]].map(([n, v]) => `<div><span>${n}</span><b>${f(v)} <small>${sel[2]}</small></b></div>`).join('') + '<div class="at"><span></span><b></b></div>';
  graph($('.graph'), k.d, g.start, g.every, sel, f);
}
function graph(box, d, start, every, [key, , unit, , span], f) {
  const W = 1000, H = 300, known = d.filter(v => v != null); let lo = Math.min(...known), hi = Math.max(...known);
  const lim = LIMIT[key] && on(LIMIT[key][0]) ? num(LIMIT[key][1]) : null; if (lim && hi > lim - 40) hi = Math.max(hi, lim); // show the alert line once it is close
  if (hi - lo < span) { const m = (hi + lo) / 2; lo = m - span / 2; hi = m + span / 2; } if (['speed', 'rpm', 'mpg'].includes(key)) lo = 0;
  const raw = (hi - lo) / 3, p = 10 ** Math.floor(Math.log10(raw)), by = [1, 2, 5, 10].map(x => x * p).find(x => x >= raw); lo = Math.floor(lo / by) * by; hi = Math.ceil(hi / by) * by;
  const X = i => d.length < 2 ? W : i / (d.length - 1) * W, Y = v => H - (v - lo) / (hi - lo) * H, ticks = []; for (let v = lo; v <= hi + by / 2; v += by) ticks.push(v);
  let path = '', pen = false; d.forEach((v, i) => { if (v == null) { pen = false; return; } path += (pen ? 'L' : 'M') + X(i).toFixed(1) + ' ' + Y(v).toFixed(1) + (pen || d[i + 1] != null ? '' : 'h1'); pen = true; });
  const top = v => (Y(v) / H * 100).toFixed(2) + '%', end = start + d.length * every * 1000;
  box.innerHTML = `<div class="plotarea">${ticks.map(v => `<i class="grid" style="top:${top(v)}"></i><span class="tick" style="top:${top(v)}">${f(v)}</span>`).join('')}${lim && lim <= hi ? `<i class="limit" style="top:${top(lim)}"></i><span class="limtext" style="top:${top(lim)}">Alert at ${lim}</span>` : ''}
    <svg viewBox="0 0 ${W} ${H}" preserveAspectRatio="none" role="img"><path d="${path}" fill="none" stroke="var(--blue)" stroke-width="3" stroke-linejoin="round" stroke-linecap="round" vector-effect="non-scaling-stroke"/></svg><i class="cross" hidden></i></div>
    <div class="times"><span>${clock(start)}</span><span>${clock((start + end) / 2)}</span><span>${clock(end)}</span></div>`;
  const area = $('.plotarea', box), cross = $('.cross', box), at = $('.at');
  area.onpointerdown = area.onpointermove = e => { const r = area.getBoundingClientRect(), i = Math.max(0, Math.min(d.length - 1, Math.round((e.clientX - r.left) / r.width * (d.length - 1))));
    cross.hidden = false; cross.style.left = X(i) / W * 100 + '%'; $('span', at).textContent = 'At ' + clock(start + i * every * 1000); $('b', at).textContent = d[i] == null ? 'No reading' : f(d[i]) + ' ' + unit; };
}

/* Fill-ups, noticed from the gauge. Nothing here is typed in. */
function fills() {
  const all = (JSON.parse(Dash.history()).fills || []).slice().reverse(), told = all.filter(f => f.mpg != null), miles = told.reduce((a, f) => a + f.measured, 0), used = told.reduce((a, f) => a + f.used, 0), one = v => v == null ? null : v.toFixed(1);
  const left = S.obd.live && S.obd.values.fuel != null ? S.obd.values.fuel : null;
  $('#fills').innerHTML = `<div class="cards">${card('Measured average', used ? one(miles / used) : null, 'mpg')}${card('This tank so far', one(S.drive.tankMpg), 'mpg')}${card('Truck says', S.can.average == null ? null : S.can.average, 'mpg')}${card('Fuel left', one(left), 'gal')}</div>`
    + (!on('fillUps') ? '<p class="note pad">The fill-up log is off. Turn it on under Settings.</p>' : !all.length ? `<p class="note pad">${on('obd') ? 'Fill-ups appear here by themselves, a few minutes after you drive away from the pump. The first mpg needs one more fill-up after that.' : 'This needs the data adapter. Turn it on under Settings.'}</p>`
    : all.map(f => `<div class="trip fill"><b>${new Date(f.t).toLocaleDateString('en-US', {month: 'short', day: 'numeric', year: 'numeric'})}</b><span>${f.full ? 'over' : 'about'} ${Math.round(f.added)} gal</span><span>${f.miles == null ? '–' : n0(f.miles) + ' mi'}</span><span>${f.mpg == null ? '–' : one(f.mpg) + ' mpg'}</span></div>`).join('') + '<p class="note pad">Measured with the truck\'s own fuel gauge, so one tank can be off by 10%. The average is better. Over means it was filled past what the gauge can see.</p>');
}

/* ---------- service ---------- */
const JOBS = [['oil', 'Oil change'], ['tires', 'Tire rotation']];
function codes() {
  const c = S.drive.codes, line = (x, tag) => `<div class="set code"><div><b>${esc(x.code)}</b><span>${esc(x.text)}</span></div><em>${tag}${x.first ? ', since ' + new Date(x.first).toLocaleDateString('en-US', {month: 'short', day: 'numeric'}) : ''}</em></div>`;
  if (!c) return `<div class="set big"><div><b>Engine codes</b><span>${on('obd') ? 'Not read yet. They are read once the engine is running' : 'Needs the data adapter. Turn it on under Settings'}</span></div></div>`;
  const kept = c.permanent.filter(p => !c.stored.some(s => s.code === p.code)), n = c.stored.length;
  return `<div class="set big ${n || c.light ? 'warn' : ''}"><div><b>${n ? n + (n === 1 ? ' engine code' : ' engine codes') : c.light ? 'Check-engine light is on' : 'No engine codes'}</b><span>Read ${new Date(c.t).toLocaleString('en-US', {month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit'})}. Check-engine light is ${c.light == null ? 'not known' : c.light ? 'on' : 'off'}</span></div></div>`
    + c.stored.map(x => line(x, 'Stored')).join('') + c.pending.filter(p => !c.stored.some(s => s.code === p.code)).map(x => line(x, 'Seen once')).join('') + kept.map(x => line(x, 'Fixed, not yet confirmed')).join('');
}
function service() { reminders(); $('#svc').insertAdjacentHTML('afterbegin', `<div id="codes">${codes()}</div>`); }
function reminders() {
  if (!on('service')) { $('#svc').innerHTML = '<p class="note pad">Service reminders are off. Turn them on under Settings.</p>'; return; }
  const odo = num('odo');
  $('#svc').innerHTML = `<div class="set big"><div><b>${odo ? n0(odo) + ' mi' : 'Enter your mileage'}</b><span>${S.obd.live && Math.abs(S.obd.values.odometer - odo) < 2 ? 'Read from the truck' : odo ? 'Estimated from GPS. Correct it now and then from the dash' : 'Read it from the odometer once, and GPS adds to it'}</span></div><button data-odo class="${odo ? '' : 'go'}">${odo ? 'Correct' : 'Enter'}</button></div>` + (odo ? JOBS.map(([k, n]) => {
    const at = num(k + 'At'), every = num(k + 'Every'), left = at + every - odo, f = Math.min(1, Math.max(0, left / every));
    return `<div class="job"><div class="set"><div><b>${n}</b><span class="${at && left <= 0 ? 'due' : ''}">${!at ? 'Tell me when it was last done' : left > 0 ? n0(left) + ' mi left' : n0(-left) + ' mi overdue'}</span></div>${step(k + 'Every', 'mi', 1000, 1000, 15000)}<button data-last="${k}">Last done at</button><button data-done="${k}" class="go">Done now</button></div>${at ? `<div class="meter"><i style="left:0;width:${f * 100}%;background:var(${left > 0 ? '--blue' : '--amber'})"></i></div>` : ''}</div>`; }).join('') : '');
  $('[data-odo]').onclick = () => keypad('Mileage on the odometer', odo, v => { put('odo', v); service(); });
  $$('[data-done]').forEach(b => b.onclick = () => { put(b.dataset.done + 'At', Math.round(num('odo'))); service(); });
  $$('[data-last]').forEach(b => b.onclick = () => keypad('Mileage when it was last done', num(b.dataset.last + 'At'), v => { put(b.dataset.last + 'At', v); service(); }));
  $$('#svc [data-step]').forEach(b => b.onclick = () => { const [k, by, lo, hi] = b.dataset.step.split(','); put(k, Math.min(+hi, Math.max(+lo, num(k) + +by))); service(); });
}

/* ---------- trail ---------- */
const [hill, map] = $$('.dial');
const compass = b => { let o = '<circle cx="190" cy="178" r="150" fill="none" stroke="var(--line)" stroke-width="6"/>';
  o += `<g transform="rotate(${-b} 190 178)">` + ['N', 'E', 'S', 'W'].map((l, i) => `<g transform="rotate(${i * 90} 190 178)"><path d="M190 28v22" stroke="${i ? 'var(--ink3)' : 'var(--amber)'}" stroke-width="6"/><text x="190" y="84" text-anchor="middle" font-size="34" font-weight="600" fill="var(--ink${i ? 2 : ''})">${l}</text></g>`).join('') + '</g>';
  return o + '<path d="M190 120l34 96-34-22-34 22z" fill="var(--blue)"/>'; };
function trail() {
  const d = S.drive, g = on('trail') ? d.grade : null, up = g == null ? 0 : -Math.atan(g / 100) * 180 / Math.PI;
  const svg = $('svg', hill); if (svg.dataset.deg !== up.toFixed(1)) { svg.dataset.deg = up.toFixed(1); dial(svg); }
  $('b', hill).textContent = !on('trail') || g == null ? '–' : Math.abs(g).toFixed(0) + '%';
  $('p', hill).textContent = !on('trail') ? 'turned off in Settings' : g == null ? 'road grade, once moving' : Math.abs(g) < 1 ? 'level road, from GPS' : (g > 0 ? 'uphill' : 'downhill') + ', from GPS';
  const m = $('svg', map), p = d.path;
  if (p && p.points.length > 1) {
    const all = [...p.points, [0, 0]], r = Math.max(60, ...all.map(([x, y]) => Math.hypot(x, y))), k = 150 / r, q = ([x, y]) => `${(190 + x * k).toFixed(1)} ${(178 - y * k).toFixed(1)}`;
    m.innerHTML = `<circle cx="190" cy="178" r="155" fill="none" stroke="var(--line)" stroke-width="4"/><text x="190" y="18" text-anchor="middle" font-size="26" fill="var(--ink2)">N</text><path d="M${all.map(q).join('L')}" fill="none" stroke="var(--blue)" stroke-width="5" stroke-linejoin="round"/><circle cx="${q(p.points[0]).replace(' ', '" cy="')}" r="9" fill="var(--green)"/><circle cx="190" cy="178" r="10" fill="var(--ink)"/>`;
    $('b', map).textContent = p.home < 10 ? p.home.toFixed(1) + ' mi' : n0(p.home) + ' mi'; $('p', map).textContent = 'back to the start, ' + dir(p.homeBearing);
  } else { const b = d.bearing; m.innerHTML = compass(b || 0); $('b', map).textContent = b == null ? '–' : Math.round(b) + '°'; $('p', map).textContent = b == null ? 'heading, once moving' : dir(b); }
  const f = $('.tr .prof'), pr = on('trail') ? d.profile : []; f.style.visibility = pr.length > 1 ? '' : 'hidden';
  if (pr.length > 1) { const far = Math.max(0.2, pr[0][0]), a = pr.map(x => x[1]), mid = (Math.min(...a) + Math.max(...a)) / 2, half = Math.max(60, (Math.max(...a) - Math.min(...a)) / 2);
    const line = pr.map(([x, y], i) => (i ? 'L' : 'M') + ((1 - x / far) * 688).toFixed(1) + ' ' + (75 - (y - mid) / half * 62).toFixed(1)).join('');
    f.innerHTML = `<path d="${line}L688 150L0 150Z" fill="var(--blue)" opacity=".18"/><path d="${line}" fill="none" stroke="var(--blue)" stroke-width="4" vector-effect="non-scaling-stroke"/>`; f.setAttribute('aria-label', `Elevation over the last ${far.toFixed(1)} miles`); }
  $('#r-span').textContent = pr.length > 1 ? `last ${pr[0][0].toFixed(1)} mi` : on('trail') ? 'graph starts once you move' : '';
}
$('.tr .row').insertAdjacentHTML('afterend', '<span id="r-span"></span>');

/* ---------- tires ---------- */
let swap = null;
const WHEELS = ['Front left', 'Front right', 'Rear left', 'Rear right'], spots = $$('.psi');
function tires() {
  const p = S.drive.tires, low = num('tirePsi'), bad = p.map((v, i) => v != null && v < low ? i : -1).filter(i => i >= 0);
  spots.forEach((e, i) => { const v = p[i], isLow = bad.includes(i) && on('tireWatch'); set($('b', e), v == null ? null : Math.round(v)); $('small', e).textContent = v == null ? '' : 'psi'; e.classList.toggle('low', isLow); e.classList.toggle('picked', swap === i);
    $('span', e).textContent = isLow ? 'Low, ' + WHEELS[i].toLowerCase() : WHEELS[i]; });
  const any = p.some(v => v != null);
  $('#s-tires').textContent = !S.obd.live ? 'No adapter' : !any ? S.obd.askTires === false ? 'Not supported' : 'No answer yet' : bad.length && on('tireWatch') ? bad.length + ' low' : p.some(v => v == null) ? 'Some missing' : 'OK';
  $('#s-tires').classList.toggle('due', any && bad.length > 0 && on('tireWatch'));
}
spots.forEach((e, i) => press(e, () => { if (swap === null) return; if (swap !== i) { const m = P().tireMap.split(','); [m[i], m[swap]] = [m[swap], m[i]]; put('tireMap', m.join(',')); toast(`Swapped ${WHEELS[swap].toLowerCase()} and ${WHEELS[i].toLowerCase()}`); } swap = null; tires(); },
  () => { swap = i; tires(); toast('Tap the wheel this reading really belongs to'); }));

/* ---------- favorite apps ---------- */
$('.dock .out').outerHTML = '<div id="favs"></div>';
function favs() { const f = on('favorites') ? list('favoriteApps') : [];
  $('#favs').innerHTML = f.map((a, i) => `<button class="db" data-fav="${i}" aria-label="${esc(a.name)}"><img src="${esc(iconOf(a.id))}" alt=""></button>`).join('');
  $$('[data-fav]').forEach(b => b.onclick = () => Dash.open(f[b.dataset.fav].id) || toast('That app is no longer installed.')); }
const iconOf = id => ((D.apps() || []).find(a => a.id === id) || {}).icon || '';
D.onApps = () => { $$('[data-app]').forEach(b => { const a = D.apps()[b.dataset.app], pinned = () => on('favorites') && list('favoriteApps').some(f => f.id === a.id); b.classList.toggle('pinned', pinned());
  press(b, () => Dash.open(a.id), () => { if (!on('favorites')) return; let f = list('favoriteApps'); if (pinned()) f = f.filter(x => x.id !== a.id); else if (f.length >= 3) { toast('Three are pinned already. Hold one of them to unpin it.'); return; } else f.push({id: a.id, name: a.name});
    put('favoriteApps', f); b.classList.toggle('pinned', pinned()); toast(pinned() ? `${a.name} pinned to the bottom bar` : `${a.name} unpinned`); favs(); }); }); favs(); };

/* ---------- saved stations: there is no known command to jump to a station, so step there and watch the tuner ---------- */
const FM = f => f >= 6400 && f <= 10800, label = f => FM(f) ? (f / 100).toFixed(1) : String(f);
let seekId = 0, sign = 1; try { sign = +localStorage.getItem('stepSign') || 1; } catch (e) { /* storage is optional */ }
const moved = (from, ms) => new Promise(r => { const t0 = Date.now(), i = setInterval(() => { if (S.radio.freq !== from || Date.now() - t0 > ms) { clearInterval(i); r(S.radio.freq); } }, 30); });
async function tuneTo(target) {
  const me = ++seekId; D.sound(); let misses = 0, flips = 0;
  if (!S.radio.freq || FM(target) !== FM(S.radio.freq)) { toast('Switch to that band first.'); return false; }
  toast(`Tuning to ${label(target)}…`);
  for (let i = 0; i < 140 && me === seekId; i++) {
    const from = S.radio.freq; if (from === target) { toast(label(target)); return true; }
    const want = target > from ? 1 : -1; Dash.radio('step', want * sign, 0);
    const to = await moved(from, 700);
    if (me !== seekId) return false;
    if (to === from) { if (++misses >= 3) break; continue; }
    misses = 0; const went = to > from ? 1 : -1;
    if (went !== want) { if (++flips > 1) break; sign = -sign; try { localStorage.setItem('stepSign', sign); } catch (e) { /* storage is optional */ } }
    else if ((target - to) * want < 0) break; // stepped past it: not on this tuner's spacing
  }
  if (me === seekId) toast(`Could not reach ${label(target)}`);
  return false;
}
D.tuneTo = tuneTo;
$$('[data-seek],.play,.band button').forEach(b => b.addEventListener('click', () => { seekId++; }, true)); // any other radio button stops it
D.presets = () => { if (!on('stations')) return false; const st = list('stationList');
  $$('.fm .pr,.presets').forEach(box => $$('button', box).forEach((b, i) => { const s = st[i], big = box.className === 'presets';
    b.innerHTML = s ? (big ? `<b>${label(s.f)}</b><span>${esc(s.name)}</span>` : label(s.f)) : '<span class="none">Hold to save</span>'; b.classList.toggle('sel', !!s && s.f === S.radio.freq);
    press(b, () => s ? tuneTo(s.f) : toast('Hold to save the station you are on.'), () => { const f = S.radio.freq; if (!f) { toast('The tuner has not reported a station.'); return; } const x = list('stationList'); while (x.length < 6) x.push(null); x[i] = {f, name: S.radio.name || ''}; put('stationList', x); toast(`Saved ${label(f)}`); D.radio(); }); }));
  return true; };

/* ---------- quick controls ---------- */
let dragging = false;
function controls() {
  const m = modal(`<div class="qc"><section><span>Brightness</span><div class="ql">${icon('sun')}<input type="range" id="q-bright" min="5" max="100" aria-label="Brightness"><b id="q-pct"></b></div><button id="q-allow">Allow brightness control</button></section>
    <section><span>Volume</span><div class="q4"><button data-qv="-1" aria-label="Volume down">${icon('voldn')}</button><b id="q-vol"></b><button data-qv="1" aria-label="Volume up">${icon('volup')}</button><button id="q-mute">Mute</button></div></section>
    <section><span>Colors</span><div class="q3"><button data-look="day">${icon('sun')}Day</button><button data-look="night">${icon('moon')}Night</button><button data-look="auto">Automatic</button></div></section>
    <div class="q4 end"><button id="q-off">${icon('off')}Screen off</button><button id="q-wifi">Wi-Fi</button><button id="q-android">Android</button><button id="q-all">All settings</button></div></div>`);
  m.firstElementChild.classList.add('wide');
  const b = $('#q-bright');
  b.oninput = () => { dragging = true; $('#q-pct').textContent = b.value + '%'; Dash.brightness(+b.value, false); };
  b.onchange = () => { dragging = false; Dash.brightness(+b.value, true) || toast('The radio did not accept that.'); };
  $('#q-allow').onclick = () => ACT.allowBrightness();
  $$('[data-qv]', m).forEach(e => e.onclick = () => Dash.volume(+e.dataset.qv)); $('#q-mute').onclick = () => Dash.mute();
  $$('[data-look]', m).forEach(e => e.onclick = () => { const l = e.dataset.look; put('autoNight', l === 'auto' ? 1 : 0); if (l !== 'auto') plain(stage.dataset.screen, l); else D.onTick(); setTimeout(quick, 0); });
  $('#q-off').onclick = () => { close(); Dash.screenOff() || toast(S.drive.reverse === 0 ? 'The radio did not accept that.' : 'Not while the radio may be in reverse.'); };
  $('#q-wifi').onclick = () => { close(); Dash.wifi(); }; $('#q-android').onclick = () => { close(); Dash.androidSettings(); }; $('#q-all').onclick = () => { close(); nav('settings'); };
  quick();
}
function quick() {
  const b = $('#q-bright'); if (!b) { dragging = false; return; }
  const s = S.state, look = on('autoNight') ? 'auto' : root.dataset.theme === 'day' ? 'day' : 'night';
  b.closest('.ql').hidden = !s.canDim; $('#q-allow').hidden = s.canDim;
  if (!dragging && s.bright >= 0) { b.value = s.bright; $('#q-pct').textContent = s.bright + '%'; }
  $('#q-vol').textContent = s.volume < 0 ? '–' : s.volume; $('#q-mute').classList.toggle('go', s.muted === 1);
  $$('[data-look]').forEach(e => e.classList.toggle('go', e.dataset.look === look));
}

/* ---------- now playing: the tuner only while it is the source, otherwise whatever another app reports ---------- */
$('.fm .nm').insertAdjacentHTML('afterend', '<div class="song"><b></b><span></span><button class="names">Allow song names</button></div><div class="seek song-keys"><button data-media="prev" aria-label="Previous">' + icon('prev') + '</button><button data-media="play" class="play2"></button><button data-media="next" aria-label="Next">' + icon('next') + '</button></div>');
$$('[data-media]').forEach(b => b.onclick = () => Dash.media(b.dataset.media) || toast('That app did not answer.'));
$('.names').onclick = () => ACT.allowPlaying();
function song() {
  const p = S.state.playing, show = on('nowPlaying') && S.source !== 1, box = $('.fm');
  if (box.classList.contains('other') && !show) { box.classList.remove('other'); D.radio(); }
  if (!show) return;
  const known = p.playing || !!p.title; // an app says what it plays. p.audio only means that some app is making sound
  box.classList.add('other'); $('.fm .hd span').textContent = known ? p.app : 'Now playing';
  $('.song b').textContent = p.title || (known ? 'Playing' : p.audio ? 'Audio is playing' : 'Nothing playing');
  $('.song span').textContent = p.artist || (p.title ? '' : !known && !p.audio ? '' : known || p.allowed ? 'Song name not shared' : 'Song names are off');
  $('.names').hidden = p.allowed || known; $('.song-keys').hidden = !known;
  const k = $('.play2'), was = String(p.playing); if (k.dataset.on !== was) { k.dataset.on = was; k.innerHTML = p.playing ? icon('pause') : D.PLAY; k.setAttribute('aria-label', p.playing ? 'Pause' : 'Play'); }
}

/* ---------- phone, for one connected over Bluetooth. CarPlay handles its own calls ---------- */
let digits = '';
const phoneButton = $('.dock [aria-label="Phone"]'); phoneButton.dataset.go = 'phone'; phoneButton.onclick = () => nav('phone');
$$('[data-dial]').forEach(b => b.onclick = () => { if (digits.length < 20) digits += b.dataset.dial; phone(); });
$('#p-del').onclick = () => { digits = digits.slice(0, -1); phone(); };
const asked = (ok, m) => toast(ok ? m : 'The radio did not accept that.');
$('#p-call').onclick = () => { if (!digits) return toast('Enter a number first.'); if (S.state.call.bt !== 1) return toast('Connect a phone over Bluetooth first.'); asked(Dash.dial(digits), 'Calling…'); };
$('#p-answer').onclick = () => asked(Dash.answer(), 'Answering…'); $('#p-hang').onclick = () => asked(Dash.hangUp(), 'Hanging up…');
$('#p-app').onclick = () => Dash.openPackage('com.tw.bt') || toast('The Bluetooth app is not installed.');
function phone() {
  const c = S.state.call, who = c.name || c.number;
  $('#p-bt').textContent = c.bt === 1 ? 'Phone connected over Bluetooth' : c.bt === 0 ? 'No phone on Bluetooth' : 'The radio has not said if a phone is connected';
  $('#p-who').textContent = c.status > 0 && who ? who : 'No call'; $('#p-num').textContent = c.status > 0 && c.name ? c.number : '';
  $('#p-dial').textContent = digits || '–';
}

/* ---------- once a second ---------- */
function apply() { D.radio(); favs(); }
$('#night').onclick = () => { if (on('autoNight')) { put('autoNight', 0); toast('Automatic day and night is now off.'); } plain(stage.dataset.screen, root.dataset.theme === 'day' ? 'night' : 'day'); };
function draw() { const s = stage.dataset.screen; if (s === 'trail') trail(); if (s === 'trips') trips(); if (s === 'service') service(); if (s === 'settings') settings(); if (s === 'phone') phone(); if (s === 'truck') tires(); }
let counting = false;
D.onTick = () => {
  const d = S.drive, s = stage.dataset.screen;
  if (on('autoNight') && d.day !== null && (root.dataset.theme === 'day') !== d.day) plain(s, d.day ? 'day' : 'night');
  if (s === 'trail') trail();
  if (s === 'phone') phone();
  song(); quick(); adapters(); if (s === 'truck') tires(); else swap = null;
  if (s === 'service' && $('#codes') && $('#codes').dataset.v !== JSON.stringify(d.codes)) { $('#codes').dataset.v = JSON.stringify(d.codes); $('#codes').innerHTML = codes(); }
  if (s === 'settings') ['autoCarplay', 'dongleLink', 'obd', 'upload', 'tailscale', 'updates'].forEach(k => { const e = $(`[data-about="${k}"]`); if (e && on(k)) e.textContent = about(k); });
  if (S.state.dongle !== wasDongle) { wasDongle = S.state.dongle; if (s === 'settings') settings(); }
  if (S.state.update.ready !== wasReady) { wasReady = S.state.update.ready; if (s === 'settings') settings(); }
  offer();
  if (d.autoIn != null) { counting = true; toast(`Phone connected. Opening CarPlay in ${d.autoIn}. Touch the screen to stay here.`); } else if (counting) { counting = false; $('#toast').classList.remove('show'); }
  if (learning) learn();
  const named = Object.values(list('doorNames')).some(n => n !== 'Ignore');
  $('#s-doors').textContent = !on('doors') ? 'Off' : !named ? 'Not set up' : !d.doors ? '–' : d.doors.length ? d.doors.map(x => x.replace(' door', '')).join(', ') + ' open' : 'All closed';
  $('#s-doors').classList.toggle('due', on('doors') && !!d.doors && d.doors.length > 0);
};
D.onTick(); apply(); show(); draw();
stage.style.visibility = 'visible';
})();
