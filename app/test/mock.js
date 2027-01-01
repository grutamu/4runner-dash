// Stands in for the Android side. CAN frames are ones the truck really sent (2026-12-29, parked); the rest is invented.
(() => { const now = () => Date.now(), F = (what, id, data, arg2 = 0) => ({what, id, arg2, data, n: 5, at: now(), changed: now() - 9000});
const can = [[0x21, '00 00 00 00 00 7B 01'], [0x22, '01 00 00'], [0x23, '01 00 A0 00 9B 00 A7 00 A2 00 A3 00 87'], [0x24, '00 03'], [0x25, '07 40 40 40 40 40'], [0x26, '20 00 00 00 00 00'], [0x27, '01' + ' FF'.repeat(30)]];
const quiet = location.search.includes('quiet'), H = 3600000;
window.calls = [];
const rec = n => (...a) => { calls.push([n, ...a]); return true; };
window.prefs = {readout: '0', readoutCorner: 'br', autoCarplay: '0', dongleLink: '1', nowPlaying: '1', autoDim: '1', brightDay: '', brightNight: '', touchWakes: '0', battery: '1', lowVolts: '12.8', trips: '1', range: '1', rangeMiles: '40', trail: '1', path: '0', autoNight: '0', service: '1', odo: quiet ? '0' : '84310', oilEvery: '10000', oilAt: quiet ? '0' : '78000', tiresEvery: '5000', tiresAt: quiet ? '0' : '79000', favorites: '1', favoriteApps: '[]', upload: '0', uploadUrl: '', tailscale: '1', updates: '1', updateSeen: '', hotTrans: '1', transMax: '240', hotCoolant: '1', coolantMax: '230', tireWatch: '1', tirePsi: '28', tireMap: '0,1,2,3', codes: '1', fillUps: '1', obd: '0', obdDevice: '', doors: '1', doorNames: '{}', stations: '1', stationList: '[]'};
window.drive = {speed: 0.6, alt: 984.2, bearing: 225, grade: quiet ? null : 6.2, volts: 13.7, mpgNow: null, ignition: 3, reverse: 0, doorBits: 0, doors: [], day: null,
  trip: {start: now() - H, end: now(), miles: 12.4, moving: 31, climb: 860, top: 58, mpg: '16.0'}, profile: Array.from({length: 60}, (_, i) => [(59 - i) / 12, 900 + Math.round(120 * Math.sin(i / 9) + i * 3)]), path: null, upload: 'Nothing sent yet', prefs, tires: [null, null, null, null], spare: null, hot: {trans: false, coolant: false}, tankMpg: null, codes: null};
window.fillList = [];
const wave = (n, f) => Array.from({length: n}, (_, i) => Math.round(f(i / n) * 10) / 10);
const series = d => { const k = d.filter(v => v != null); return {min: Math.min(...k), max: Math.max(...k), avg: k.reduce((a, b) => a + b) / k.length, n: k.length * 10, d}; };
const graphs = full => ({every: 10, keys: {speed: series(wave(300, x => Math.max(0, 45 + 25 * Math.sin(x * 19) - (x > .9 ? 60 : 0))).map((v, i) => i > 140 && i < 152 ? null : v)), volts: series(wave(300, x => 13.9 + .1 * Math.sin(x * 40))), alt: series(wave(300, x => 900 + 1400 * Math.sin(x * 3))),
  ...(full ? {trans: series(wave(300, x => 120 + 95 * Math.min(1, x * 3) + 32 * Math.max(0, Math.sin(x * 8 - 2)))), coolant: series(wave(300, x => 110 + 80 * Math.min(1, x * 5))), rpm: series(wave(300, x => 1700 + 700 * Math.sin(x * 23)))} : {})}});
if (location.search.includes('path')) { prefs.path = '1'; drive.path = {count: 80, home: 1.3, homeBearing: 225, points: Array.from({length: 80}, (_, i) => [-1400 + i * 17 + Math.round(200 * Math.sin(i / 8)), -1500 + i * 19])}; }
if (quiet) Object.assign(drive, {speed: null, alt: null, bearing: null, volts: null, trip: null, profile: [], ignition: -1, reverse: -1});
window.radioState = {muted: 0, bright: 70, canDim: true, call: {bt: 0, status: 0, number: '', name: ''}, playing: {allowed: true, app: '', title: '', artist: '', playing: false, audio: false}};
radioState.update = {ready: false, version: '', notes: '', text: 'Up to date: version 0.6.14'};
if (location.search.includes('update')) radioState.update = {ready: true, version: '0.6.15', notes: 'Add a sample feature\nFix a sample problem', text: 'Version 0.6.15 is ready to install'};
window.pairedDevices = [];
radioState.carplay = 'off'; radioState.dongle = location.search.includes('dongle') ? 'other' : 'ours'; radioState.dongleLink = location.search.includes('dongle') ? 'other' : 'held'; radioState.tailscale = 'up';
radioState.obd = {state: 'waiting', text: '', name: '', sleep: -1, live: false, values: {}};
if (location.search.includes('obd')) { prefs.obd = '1'; pairedDevices = [{name: 'OBDLink MX+ 12345', id: 'AA:01'}, {name: 'Sample speaker', id: 'AA:02'}];
  radioState.obd = {state: 'connected', text: '', name: 'OBDLink MX+ 12345', sleep: 10, live: true, values: {rpm: 1596, speed: 42.3, throttle: 14.1, load: 31, coolant: 189, transPan: 196.2, transConverter: 203.5, gear: 4, shifter: 4, lockup: 1, fuel: 12.4, outside: 54, odometer: 84310.4}};
  const code = (code, text) => ({code, text, first: now() - 50 * H});
  Object.assign(drive, {tires: [32.6, 33.1, 31.8, 24.2], spare: 30, tankMpg: 16.4, codes: {t: now() - H / 6, light: true, stored: [code('P0456', 'Very small fuel vapor leak, sometimes a loose gas cap')], pending: [{code: 'P0171', text: 'Too much air or too little fuel, bank 1 (running lean)', first: null}], permanent: []}});
  fillList = [[60, 12.1, false, null, null], [40, 17.8, true, 268, 15.9], [18, 16.2, true, 281, 17.2], [3, 14.9, true, 244, 16.6]].map(([d, added, full, miles, mpg]) => ({t: now() - d * 24 * H, added, full, miles, mpg, measured: mpg ? 200 : null, used: mpg ? 200 / mpg : null})); }
if (location.search.includes('song')) radioState.playing = {allowed: true, app: 'CarPlay', title: 'A Sample Song With a Rather Long Name', artist: 'Sample Artist', playing: true};
if (location.search.includes('noaccess')) radioState.playing = {allowed: false, app: '', title: '', artist: '', playing: false, audio: true};
if (location.search.includes('tuner')) setTimeout(() => onFrame(F(0x301, 1, '')), 300);
if (location.search.includes('calling')) radioState.call = {bt: 1, status: 1, number: '555 0100', name: 'Sample Caller'};
if (quiet) Object.assign(radioState, {muted: -1, bright: -1, canDim: false, call: {bt: -1, status: -1, number: '', name: ''}});
if (location.search.includes('controls')) setTimeout(() => document.querySelector('.dock [aria-label="Quick controls"]').click(), 900);
if (location.search.includes('graph')) setTimeout(() => { document.querySelector('[data-drive]').click(); const s = document.querySelector('[data-signal="trans"]'); if (s) s.click(); }, 1200);
if (location.search.includes('fills')) setTimeout(() => document.querySelector('[data-tab="fills"]').click(), 1200);
if (location.search.includes('pairing')) setTimeout(() => { const c = s => document.querySelector(s).click(); c('[data-act="adapter"]'); }, 1200);
window.tuner = {freq: 9470, dir: 1, dead: false};
const tuned = f => { const h = f.toString(16).padStart(4, '0').toUpperCase(); onFrame(F(0x401, 0, `10 F8 ${h.slice(0, 2)} ${h.slice(2)} 09 20 20`)); };
window.Dash = {state: () => JSON.stringify({tw: quiet ? 'unavailable' : 'connected', frames: quiet ? [] : [...can.map(([i, d]) => F(0x501, i, d)), F(0x401, 1, '', 0), F(0x401, 0, '10 F8 24 FE 09 41 70 70 20 20 20 20 20'), F(0x404, 0, 'TEST FM', 9)],
  car: 'connected', values: quiet ? {} : {voltage: '13.7', rpm: '-1', coolant: '[-1.0, -1.0, -1.0]'}, volume: quiet ? -1 : 12, overlay: !quiet, log: 'mock.jsonl', lines: 42, drive, ...radioState}),
  history: () => JSON.stringify(quiet ? {trips: [], volts: []} : {trips: Array.from({length: 9}, (_, i) => ({start: now() - (9 - i) * 20 * H, end: now(), miles: 4.2 + i * 7.3, moving: 12 + i * 11, climb: 140 * i, top: 60, mpg: i ? '16.' + i : ''})), volts: Array.from({length: 14}, (_, i) => ({t: now(), v: 12.7 - i * 0.05})), fills: fillList}),
  graph: s => { calls.push(['graph', s]); return JSON.stringify(quiet || window.noGraph ? null : {start: +s, ...graphs(location.search.includes('obd') || radioState.obd.live)}); },
  apps: () => JSON.stringify(Array.from({length: 24}, (_, i) => ({name: 'Sample app ' + (i + 1), id: 'a/b' + i, icon: 'data:image/svg+xml,' + encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 9 9"><rect width="9" height="9" rx="2" fill="gray"/></svg>')}))),
  set: (k, v) => { calls.push(['set', k, v]); if (!(k in prefs)) return false; prefs[k] = v; return true; },
  radio: (c, a, b) => { calls.push(['radio', c, a, b]); if (c === 'on') setTimeout(() => onFrame(F(0x301, 1, '')), 10); if (c === 'step' && !tuner.dead) { tuner.freq += a * tuner.dir * 20; if (tuner.freq > 10790) tuner.freq = 8750; if (tuner.freq < 8750) tuner.freq = 10790; setTimeout(() => tuned(tuner.freq), 20); } return true; },
  uploadProblem: u => u.startsWith('http://192.168.') ? '' : 'Use https:// for an address outside your home network', uploadNow: rec('uploadNow'), clearPath: rec('clearPath'), checkUpdate: rec('checkUpdate'), installUpdate: () => { calls.push(['installUpdate']); return window.installSays || ''; }, allowOverlays: rec('allow'),
  mute: rec('mute'), brightness: rec('brightness'), allowBrightness: rec('allowBrightness'), screenOff: rec('screenOff'), radioLight: rec('radioLight'), wifi: rec('wifi'), androidSettings: rec('android'),
  dial: rec('dial'), answer: rec('answer'), hangUp: rec('hangUp'), media: rec('media'), paired: () => JSON.stringify(pairedDevices), bluetooth: rec('bluetooth'), allowPlaying: rec('allowPlaying'),
  open: rec('open'), openPackage: rec('openPackage'), carplay: rec('carplay'), keepDongle: () => { calls.push(['keepDongle']); return window.dongleSays || ''; }, volume: rec('volume'), mark: rec('mark'), alertOverCarplay: rec('alert'), homeSettings: rec('home')};
addEventListener('error', e => { document.title = 'ERR ' + e.message; }); })();
