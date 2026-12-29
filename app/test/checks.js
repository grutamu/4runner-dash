if (location.search.includes('crash')) setTimeout(() => { Dash.state = () => 'not json'; }, 500);
if (location.search.includes('check')) setTimeout(() => {
  const out = [], ok = (n, v) => out.push((v ? 'ok   ' : 'FAIL ') + n), $ = s => document.querySelector(s), last = () => JSON.stringify(calls[calls.length - 1]);
  const press = s => $(s).click(), txt = s => $(s).textContent.trim();
  ok('no script errors', !document.title.startsWith('ERR') && !$('.broke'));
  ok('no sample values left', !/212|1,596|14\.1|18\.6|84,310|7,840|Sample FM|Long Way Up/.test($('#stage').textContent));
  ok('range 123', txt('#range') === '123'); ok('average 16', txt('[data-v=average]') === '16.0 mpg'); ok('battery 13.7', txt('[data-v=battery]') === '13.7 V');
  ok('parked GPS drift reads 0', txt('.speed b') === '0'); { const b = $('#stage').getBoundingClientRect(), W = document.documentElement.clientWidth, H = document.documentElement.clientHeight, near = (x, y) => Math.abs(x - y) < 1.5;
    ok('fits the window', b.width < W + 1.5 && b.height < H + 1.5 && (near(b.width, W) || near(b.height, H))); }
  ok('station', txt('[data-freq]') === '94.7' && txt('[data-name]') === 'TEST FM');
  press('.cp'); ok('CarPlay opens the real app', last() === '["carplay"]');
  press('.dock [aria-label="CarPlay"]'); ok('dock CarPlay', last() === '["carplay"]' && calls.length === 2);
  press('.fm .play'); ok('play turns FM on', last() === '["radio","on",0,0]');
  press('.fm [data-seek="1"]'); ok('seek also turns FM on', JSON.stringify(calls.slice(-2)) === '[["radio","on",0,0],["radio","seek",1,0]]');
  onFrame({what: 0x301, id: 1, arg2: 0, data: '', n: 1, at: Date.now(), changed: Date.now()}); { const n = calls.length; press('.fm [data-seek="1"]'); ok('no repeat while playing', calls.length === n + 1); }
  press('.tuner .play'); ok('pause turns FM off', last() === '["radio","off",0,0]'); press('[data-vol="-1"]'); ok('volume down', last() === '["volume",-1]');
  press('.fm .pr button:nth-child(2)'); ok('preset 2', last() === '["radio","preset",1,0]');
  onFrame({what: 0x401, id: 0, arg2: 0, data: '10 00 03 F2 00', n: 1, at: Date.now(), changed: Date.now()}); ok('AM station', txt('[data-freq]') === '1010' && $('.freq small').textContent === 'kHz');
  press('.dock [aria-label="All apps"]');
  setTimeout(() => { ok('drawer opens', $('#stage').dataset.screen === 'apps'); press('[data-app="3"]'); ok('app launches', last() === '["open","a/b3"]');
    onHome(''); setTimeout(() => { ok('Home button returns home', $('#stage').dataset.screen === 'home');
      const bad = out.some(l => l.startsWith('FAIL')); const p = document.createElement('pre'); p.id = 'checks'; p.textContent = out.join('\n') + (bad ? '\nSOME FAILED' : '\nALL PASSED'); document.body.append(p); }, 100); }, 200);
}, 1500);
