// Presses the real buttons and checks what happens. Runs only with ?check in the address.
if (location.search.includes('crash')) setTimeout(() => { Dash.state = () => 'not json'; }, 500);
if (location.search.includes('check')) (async () => {
  const out = [], ok = (n, v) => out.push((v ? 'ok   ' : 'FAIL ') + n), $ = s => document.querySelector(s), last = () => JSON.stringify(calls[calls.length - 1]), wait = ms => new Promise(r => setTimeout(r, ms));
  const click = s => $(s).click(), txt = s => $(s).textContent.trim(), screen = () => $('#stage').dataset.screen, menu = k => click(`.s-${screen()} [data-nav="${k}"]`);
  const hold = async s => { $(s).onpointerdown(); await wait(750); $(s).onpointerup(); $(s).click(); };
  try {
  await wait(1300);
  ok('no script errors', !document.title.startsWith('ERR') && !$('.broke'));
  ok('no sample values left', !/212 mi|1,596|14\.1|18\.6|7,840|Sample FM|Long Way Up/.test($('#stage').textContent));
  ok('range 123', txt('#range') === '123'); ok('average 16', txt('[data-v=average]') === '16.0 mpg'); ok('battery 13.7', txt('[data-v=battery]') === '13.7 V');
  ok('parked GPS drift reads 0', txt('.speed b') === '0'); ok('station', txt('[data-freq]') === '94.7' && txt('[data-name]') === 'TEST FM');
  { const b = $('#stage').getBoundingClientRect(), W = document.documentElement.clientWidth, H = document.documentElement.clientHeight, near = (x, y) => Math.abs(x - y) < 1.5; ok('fits the window', b.width < W + 1.5 && b.height < H + 1.5 && (near(b.width, W) || near(b.height, H))); }
  click('.cp'); ok('CarPlay opens the real app', last() === '["carplay"]');
  click('.fm .play'); ok('play turns FM on', last() === '["radio","on",0,0]'); await wait(60);
  click('.fm [data-seek="1"]'); ok('seek', last() === '["radio","seek",1,0]'); click('.tuner .play'); ok('pause turns FM off', last() === '["radio","off",0,0]');
  click('[data-vol="-1"]'); ok('volume down', last() === '["volume",-1]');

  await hold('.fm .pr button:nth-child(1)'); ok('hold saves the station', JSON.parse(prefs.stationList)[0].f === 9470 && txt('.fm .pr button:nth-child(1)') === '94.7');
  ok('station tunes up', await D.tuneTo(9610) && tuner.freq === 9610); ok('station tunes down', await D.tuneTo(9510) && tuner.freq === 9510);
  tuner.dir = -1; ok('learns if the steps run backwards', await D.tuneTo(9590) && tuner.freq === 9590);
  tuner.dead = true; ok('gives up if the tuner does not move', !(await D.tuneTo(9470))); tuner.dead = false;
  ok('gives up on a station between steps', !(await D.tuneTo(9475)));

  click('.dock [aria-label="All apps"]'); await wait(80); ok('drawer opens', screen() === 'apps');
  click('[data-app="3"]'); ok('app launches', last() === '["open","a/b3"]');
  { const n = calls.filter(c => c[0] === 'open').length; await hold('[data-app="2"]'); ok('hold pins an app and does not open it', !!$('[data-fav="0"]') && calls.filter(c => c[0] === 'open').length === n); }
  await hold('[data-app="4"]'); await hold('[data-app="5"]'); await hold('[data-app="6"]'); ok('three pins at most', JSON.parse(prefs.favoriteApps).length === 3);
  click('[data-fav="1"]'); ok('pinned app opens', last() === '["open","a/b4"]');

  { const b = $('.fm .nm'), other = () => $('.fm').classList.contains('other'), src = id => onFrame({what: 0x301, id, arg2: 0, data: '', n: 1, at: Date.now(), changed: Date.now()});
    src(0); radioState.playing = {allowed: true, app: 'CarPlay', title: '<b>Song</b>', artist: 'Someone', playing: true}; await wait(1100);
    ok('home shows the song from CarPlay', other() && txt('.song b') === '<b>Song</b>' && txt('.song span') === 'Someone' && txt('.fm .hd span') === 'CarPlay' && getComputedStyle(b).display === 'none');
    click('[data-media="next"]'); ok('next goes to that app', last() === '["media","next"]');
    src(1); await wait(1100); ok('the radio takes over when it plays', !other() && txt('.fm .hd span') === 'FM radio' && getComputedStyle(b).display !== 'none' && getComputedStyle($('.song')).display === 'none');
    src(0); radioState.playing = {allowed: true, app: 'CarPlay', title: '', artist: '', playing: true}; await wait(1100); ok('says so when the song is not shared', /does not share/.test(txt('.song span')));
    radioState.playing.playing = false; await wait(1100); ok('back to the radio when nothing plays', !other()); }

  click('.dock [aria-label="Quick controls"]'); ok('quick controls open', !!$('#q-bright') && $('#q-bright').value === '70' && txt('#q-vol') === '12');
  $('#q-bright').value = 40; $('#q-bright').oninput(); ok('dragging changes brightness', last() === '["brightness",40,false]'); await wait(1100); ok('slider stays put while dragging', $('#q-bright').value === '40'); $('#q-bright').onchange(); ok('letting go keeps it', last() === '["brightness",40,true]');
  click('#q-mute'); ok('mute', last() === '["mute"]'); click('[data-qv="1"]'); ok('volume from the panel', last() === '["volume",1]');
  click('[data-look="day"]'); await wait(80); ok('day colors', document.documentElement.dataset.theme === 'day' && prefs.autoNight === '0'); click('[data-look="night"]'); await wait(80); ok('night colors', document.documentElement.dataset.theme === 'night' && $('[data-look="night"]').classList.contains('go'));
  radioState.canDim = false; await wait(1100); ok('asks for permission instead of a dead slider', $('.ql').hidden && !$('#q-allow').hidden); radioState.canDim = true;
  click('#q-off'); ok('screen off closes the panel', last() === '["screenOff"]' && $('#modal').hidden);

  click('.dock [aria-label="Phone"]'); await wait(80); ok('phone screen', screen() === 'phone' && txt('#p-who') === 'No call');
  click('#p-call'); ok('does not call an empty number', last() !== '["dial",""]'); for (const k of '5550100') click(`[data-dial="${k}"]`); click('#p-call'); ok('does not call without a phone', !calls.some(c => c[0] === 'dial'));
  radioState.call.bt = 1; await wait(1100); click('#p-del'); click('#p-call'); ok('calls the number shown', last() === '["dial","555010"]');
  radioState.call = {bt: 1, status: 1, number: '5550100', name: 'Sample Caller'}; await wait(1100); ok('shows who is calling', txt('#p-who') === 'Sample Caller' && txt('#p-num') === '5550100'); click('#p-answer'); ok('answer', last() === '["answer"]'); click('#p-hang'); ok('hang up', last() === '["hangUp"]');
  drive.autoIn = 5; await wait(1100); ok('counts down to CarPlay', txt('#toast').includes('CarPlay in 5') && $('#toast').classList.contains('show')); drive.autoIn = null; await wait(1100); ok('countdown clears', !$('#toast').classList.contains('show'));

  click('.dock [aria-label="Quick controls"]'); click('#q-all'); await wait(80); ok('settings opens with 15 switches', screen() === 'settings' && document.querySelectorAll('[data-sw]').length === 15);
  for (const k of ['autoCarplay', 'nowPlaying', 'autoDim', 'readout', 'battery', 'trips', 'range', 'trail', 'path', 'autoNight', 'service', 'favorites', 'stations', 'doors', 'upload']) { const was = prefs[k]; click(`[data-sw="${k}"]`); const a = prefs[k]; if (k === 'upload') { ok('upload asks for an address', !$('#modal').hidden); click('#modal [data-no]'); } click(`[data-sw="${k}"]`); if (!$('#modal').hidden) click('#modal [data-no]'); ok(`switch ${k}`, a !== was && prefs[k] === was); }
  click('[data-sw="favorites"]'); ok('favorites off hides them', !$('[data-fav]')); click('[data-sw="favorites"]');
  click('[data-step^="rangeMiles,10"]'); ok('range step', prefs.rangeMiles === '50'); for (let i = 0; i < 20; i++) click('[data-step^="lowVolts,0.1"]'); ok('voltage stops at its limit', prefs.lowVolts === '13.4');
  click('[data-sw="upload"]'); $('#url').value = 'http://example.com'; click('#modal [data-yes]'); ok('refuses an unencrypted outside address', prefs.uploadUrl === '' && !$('#modal').hidden);
  $('#url').value = 'http://192.168.1.10:8428'; click('#modal [data-yes]'); ok('accepts a home address', prefs.uploadUrl.endsWith(':8428') && $('#modal').hidden);
  click('[data-sw="path"]'); click('[data-act="clear"]'); click('#modal [data-no]'); ok('keeping the path keeps it', !calls.some(c => c[0] === 'clearPath')); click('[data-act="clear"]'); click('#modal [data-yes]'); ok('clearing asks first', last() === '["clearPath"]');

  click('[data-act="doors"]'); click('[data-door="Driver door"]'); ok('door needs to be open first', prefs.doorNames === '{}');
  drive.doorBits = 0x40; await wait(1100); click('[data-door="Driver door"]'); ok('learns a door', prefs.doorNames === '{"6":"Driver door"}');
  drive.doorBits = 0x60; await wait(1100); click('[data-door="Hood"]'); ok('ignores two at once', prefs.doorNames === '{"6":"Driver door"}'); click('#modal [data-no]');
  drive.doors = ['Driver door']; menu('truck'); await wait(1100); ok('truck screen shows the door', txt('#s-doors') === 'Driver open'); drive.doors = []; await wait(1100); ok('all closed', txt('#s-doors') === 'All closed');

  menu('service'); await wait(80); ok('oil miles left', $('#svc').textContent.includes('3,690 mi left')); ok('tires overdue', $('#svc').textContent.includes('310 mi overdue'));
  click('[data-done="tires"]'); ok('done now resets it', prefs.tiresAt === '84310' && $('#svc').textContent.includes('5,000 mi left'));
  click('[data-odo]'); click('[data-k="Clear"]'); for (const k of '90125') click(`[data-k="${k}"]`); click('[data-k="Save"]'); ok('mileage keypad', prefs.odo === '90125');
  menu('trips'); await wait(80); ok('trips listed', document.querySelectorAll('.trip').length === 9 && txt('#now b') === '12.4 mi');
  click('.dock [data-go="trail"]'); await wait(80); ok('grade', txt('.dial b') === '6%');
  prefs.autoNight = '1'; drive.day = true; await wait(1100); ok('day theme by the sun', document.documentElement.dataset.theme === 'day' && screen() === 'trail'); drive.day = false; await wait(1100); ok('night theme by the sun', document.documentElement.dataset.theme === 'night');
  onHome(''); await wait(80); ok('Home button returns home', screen() === 'home'); ok('still no errors', !$('.broke'));
  } catch (e) { ok('checks ran to the end: ' + e.message, false); }
  const p = document.createElement('pre'); p.id = 'checks'; p.textContent = out.join('\n') + (out.some(l => l.startsWith('FAIL')) ? '\nSOME FAILED' : '\nALL PASSED'); document.body.append(p);
})();
