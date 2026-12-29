// Stands in for the Android side. CAN frames are ones the truck really sent (2026-12-29, parked); the rest is invented.
(() => { const now = () => Date.now(), F = (what, id, data, arg2 = 0) => ({what, id, arg2, data, n: 5, at: now(), changed: now() - 9000});
const can = [[0x21, '00 00 00 00 00 7B 01'], [0x22, '01 00 00'], [0x23, '01 00 A0 00 9B 00 A7 00 A2 00 A3 00 87'], [0x24, '00 03'], [0x25, '07 40 40 40 40 40'], [0x26, '20 00 00 00 00 00'], [0x27, '01' + ' FF'.repeat(30)]];
const quiet = location.search.includes('quiet');
window.calls = [];
const rec = n => (...a) => { calls.push([n, ...a]); return true; };
window.Dash = {state: () => JSON.stringify({tw: quiet ? 'unavailable' : 'connected', frames: quiet ? [] : [...can.map(([i, d]) => F(0x501, i, d)), F(0x401, 1, '', 0), F(0x401, 0, '10 F8 24 FE 09 41 70 70 20 20 20 20 20'), F(0x404, 0, 'TEST FM', 9), F(0x402, 0, 'TEST FM', 9470), F(0x402, 1, '', 9150)],
  car: 'connected', values: quiet ? {} : {voltage: '13.7', rpm: '-1', coolant: '[-1.0, -1.0, -1.0]', avgFuel: '16.0', range: '[123, 0, 1]'}, volume: quiet ? -1 : 12, overlay: true, log: 'mock.jsonl', lines: 42}),
  apps: () => JSON.stringify(Array.from({length: 24}, (_, i) => ({name: 'Sample app ' + (i + 1), id: 'a/b' + i, icon: 'data:image/svg+xml,' + encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 9 9"><rect width="9" height="9" rx="2" fill="gray"/></svg>')}))),
  open: rec('open'), openPackage: rec('openPackage'), carplay: rec('carplay'), volume: rec('volume'), radio: rec('radio'), mark: rec('mark'), alertOverCarplay: rec('alert'), homeSettings: rec('home')};
addEventListener('error', e => { document.title = 'ERR ' + e.message; });
addEventListener('load', () => { onGps({speed: 0.3, bearing: 225, alt: 300}); }); })();
