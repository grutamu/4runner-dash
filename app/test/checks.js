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
  ok('the zeros from the CAN box are not shown as mpg', txt('[data-v=instant]') === '–'); ok('drive time comes from the trip', txt('[data-v=driving]') === '1:00 h:mm');
  { const t = drive.trip; drive.trip = {...t, end: t.start + 7.9 * 60000}; drive.mpgNow = 18.24; await wait(1100); ok('drive time counts minutes, and mpg shows', txt('[data-v=driving]') === '0:07 h:mm' && txt('[data-v=instant]') === '18.2 mpg');
    drive.trip = null; await wait(1100); ok('0:00 before setting off', txt('[data-v=driving]') === '0:00 h:mm'); drive.trip = t; drive.mpgNow = null; }
  { const t = drive.trip; drive.trip = {...t, moving: 119.6}; onHome(''); click('.dock [data-go="truck"]'); await wait(1100); menu('trips'); await wait(80); ok('119.6 minutes is 2 h 0 min', document.querySelectorAll('#now b')[1].textContent === '2 h 0 min'); drive.trip = t; onHome(''); await wait(80); }
  ok('parked GPS drift reads 0', txt('.speed b') === '0'); ok('station', txt('[data-freq]') === '94.7' && txt('[data-name]') === 'TEST FM');
  { const b = $('#stage').getBoundingClientRect(), W = document.documentElement.clientWidth, H = document.documentElement.clientHeight, near = (x, y) => Math.abs(x - y) < 1.5; ok('fits the window', b.width < W + 1.5 && b.height < H + 1.5 && (near(b.width, W) || near(b.height, H))); }
  click('.cp'); ok('CarPlay opens the real app', last() === '["carplay"]');
  { const was = Dash.alertOverCarplay; Dash.alertOverCarplay = () => false; click('#t-alert'); ok('the test alert says when there is no CarPlay app', /not installed/.test(txt('#t-msg'))); Dash.alertOverCarplay = was; }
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
    src(0); radioState.playing = {allowed: true, app: 'CarPlay', title: '', artist: '', playing: true}; await wait(1100); ok('says so when the song is not shared', txt('.song span') === 'Song name not shared');
    radioState.playing.playing = false; await wait(1100); ok('no radio on home when nothing plays', other() && txt('.song b') === 'Nothing playing' && getComputedStyle($('.song-keys')).display === 'none' && getComputedStyle($('.fm .pr')).display === 'none');
    radioState.playing = {allowed: false, app: '', title: '', artist: '', playing: false, audio: true}; await wait(1100); ok('says audio is playing when the app is unknown', txt('.song b') === 'Audio is playing' && !$('.names').hidden);
    click('.names'); ok('asks to see song names', last() === '["allowPlaying"]');
    prefs.nowPlaying = '0'; await wait(1100); ok('with the switch off, home always shows the radio', !other() && getComputedStyle($('.fm .pr')).display !== 'none'); prefs.nowPlaying = '1';
    radioState.playing = {allowed: true, app: '', title: '', artist: '', playing: false, audio: false}; }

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
  drive.autoIn = 5; await wait(1100); ok('counts down to CarPlay', txt('#toast').includes('Phone connected. Opening CarPlay in 5') && $('#toast').classList.contains('show')); drive.autoIn = null; await wait(1100); ok('countdown clears', !$('#toast').classList.contains('show'));

  click('.dock [aria-label="Quick controls"]'); click('#q-all'); await wait(80); ok('settings opens with 24 switches', screen() === 'settings' && document.querySelectorAll('[data-sw]').length === 24);
  for (const k of ['autoCarplay', 'dongleLink', 'nowPlaying', 'autoDim', 'readout', 'battery', 'trips', 'range', 'trail', 'path', 'autoNight', 'service', 'favorites', 'stations', 'doors', 'hotTrans', 'hotCoolant', 'tireWatch', 'codes', 'fillUps', 'obd', 'upload', 'tailscale', 'updates']) { const was = prefs[k]; click(`[data-sw="${k}"]`); const a = prefs[k]; if (k === 'upload') { ok('upload asks for an address', !$('#modal').hidden); click('#modal [data-no]'); } click(`[data-sw="${k}"]`); if (!$('#modal').hidden) click('#modal [data-no]'); ok(`switch ${k}`, a !== was && prefs[k] === was); }
  { const ts = () => txt('[data-about="tailscale"]'); ok('says Tailscale is connected', ts() === 'Connected'); radioState.tailscale = 'failed'; await wait(1100); ok('says when Tailscale will not start', ts().startsWith('It will not start')); radioState.tailscale = 'up';
    ok('no dongle warning when the dash has it', !$('[data-act="dongle"]')); radioState.dongle = 'other'; await wait(1100); ok('warns when CarPlay can open by itself', !!$('[data-act="dongle"]'));
    click('[data-act="dongle"]'); ok('Fix asks Android', last() === '["keepDongle"]'); window.dongleSays = 'Park first.'; click('[data-act="dongle"]'); ok('says why it cannot ask', txt('#toast') === 'Park first.'); window.dongleSays = '';
    radioState.dongle = 'ours'; await wait(1100); ok('the warning goes away once fixed', !$('[data-act="dongle"]')); }
  for (const [k, t] of [['held', 'Connected'], ['phone', 'Connected, and a phone'], ['carplay', 'In use by CarPlay'], ['none', 'The dongle is not plugged in'], ['other', 'Android gives'], ['lost', 'Lost it'], ['off', 'Checking']]) { radioState.dongleLink = k; await wait(1100); ok(`dongle status ${k}`, txt('[data-about="dongleLink"]').startsWith(t)); }
  radioState.dongleLink = 'held';
  const cp = () => txt('[data-about="autoCarplay"]'); ok('says CarPlay waits for a phone', cp().startsWith('Opens when a phone connects')); click('[data-sw="autoCarplay"]'); ok('says it is checking', cp().startsWith('Checking'));
  for (const [k, t] of [['dongle', 'Ready'], ['phone', 'A phone is connected'], ['idle', 'AutoKit is not using'], ['refused', 'AutoKit on this radio does not answer']]) { radioState.carplay = k; await wait(1100); ok(`CarPlay status ${k}`, cp().startsWith(t)); }
  radioState.carplay = 'off'; click('[data-sw="autoCarplay"]');
  click('[data-sw="favorites"]'); ok('favorites off hides them', !$('[data-fav]')); click('[data-sw="favorites"]');
  click('[data-step^="rangeMiles,10"]'); ok('range step', prefs.rangeMiles === '50'); for (let i = 0; i < 20; i++) click('[data-step^="lowVolts,0.1"]'); ok('voltage stops at its limit', prefs.lowVolts === '13.4');
  click('[data-sw="upload"]'); $('#url').value = 'http://example.com'; click('#modal [data-yes]'); ok('refuses an unencrypted outside address', prefs.uploadUrl === '' && !$('#modal').hidden);
  $('#url').value = 'http://192.168.1.10:8428'; click('#modal [data-yes]'); ok('accepts a home address', prefs.uploadUrl.endsWith(':8428') && $('#modal').hidden);
  click('[data-sw="path"]'); click('[data-act="clear"]'); click('#modal [data-no]'); ok('keeping the path keeps it', !calls.some(c => c[0] === 'clearPath')); click('[data-act="clear"]'); click('#modal [data-yes]'); ok('clearing asks first', last() === '["clearPath"]');

  ok('says the version is current', /Up to date/.test(txt('[data-about=updates]'))); click('[data-act="check"]'); ok('check now', last() === '["checkUpdate"]');
  radioState.update = {ready: true, version: '0.6.15', notes: '<b>New</b>', text: 'Version 0.6.15 is ready to install'}; await wait(1100); ok('install button appears by itself, with no pop-up over Settings', !!$('[data-act="install"]') && $('#modal').hidden);
  window.installSays = 'Park first.'; click('[data-act="install"]'); ok('says why it cannot install', txt('#toast') === 'Park first.'); window.installSays = '';
  drive.reverse = 1; onHome(''); await wait(1100); ok('no offer in reverse', $('#modal').hidden); drive.reverse = 0; drive.speed = 40; await wait(1100); ok('no offer while driving', $('#modal').hidden); drive.speed = null; await wait(1100); ok('no offer before GPS says the truck is stopped', $('#modal').hidden); drive.speed = 0.6; await wait(1100);
  ok('offers the update once parked', /0\.6\.15 is ready/.test(txt('#modal')) && txt('.news') === '<b>New</b>'); click('#modal [data-no]'); await wait(1100); ok('and only once', $('#modal').hidden && prefs.updateSeen === '0.6.15');
  prefs.updateSeen = ''; await wait(1100); click('#modal [data-yes]'); ok('installs', last() === '["installUpdate"]' && $('#modal').hidden); radioState.update.ready = false; click('.dock [aria-label="Quick controls"]'); click('#q-all'); await wait(80);

  click('[data-act="doors"]'); click('[data-door="Driver door"]'); ok('door needs to be open first', prefs.doorNames === '{}');
  drive.doorBits = 0x40; await wait(1100); click('[data-door="Driver door"]'); ok('learns a door', prefs.doorNames === '{"6":"Driver door"}');
  drive.doorBits = 0x60; await wait(1100); click('[data-door="Hood"]'); ok('ignores two at once', prefs.doorNames === '{"6":"Driver door"}'); click('#modal [data-no]');
  drive.doors = ['Driver door']; menu('truck'); await wait(1100); ok('truck screen shows the door', txt('#s-doors') === 'Driver open'); drive.doors = []; await wait(1100); ok('all closed', txt('#s-doors') === 'All closed'); drive.doors = null; await wait(1100); ok('does not say closed when the truck is quiet', txt('#s-doors') === '–'); drive.doors = [];

  menu('data'); await wait(80); ok('no adapter readings while it is off', txt('#l-obd') === 'Off' && !$('[data-v=rpm]') && !/rpm/.test(txt('#plots')));
  menu('settings'); await wait(80); click('[data-sw="obd"]'); ok('turning the adapter on asks for one', !$('#modal').hidden && /Nothing is paired/.test(txt('#obdmsg')));
  click('[data-pair]'); ok('opens Bluetooth settings', last() === '["bluetooth"]');
  radioState.obd.state = 'unpaired'; pairedDevices = [{name: '<i>Speaker</i>', id: 'AA:02'}]; await wait(1100); ok('a newly paired device appears', txt('[data-obd="0"]') === '<i>Speaker</i>' && !$('#obdlist .go'));
  pairedDevices.push({name: 'OBDLink MX+ 12345', id: 'AA:01'}); await wait(1100); ok('an OBDLink is picked without asking', txt('#obdlist .go') === 'OBDLink MX+ 12345' && prefs.obdDevice === '');
  click('[data-obd="0"]'); ok('another can be chosen', prefs.obdDevice === 'AA:02'); click('[data-obd="1"]'); ok('and changed back', prefs.obdDevice === 'AA:01'); click('#modal [data-no]');
  radioState.obd = {state: 'problem', text: 'Could not reach OBDLink MX+ 12345', name: 'OBDLink MX+ 12345', sleep: -1, live: false, values: {}}; await wait(1100); ok('says what is wrong', /Could not reach/.test(txt('[data-about=obd]')));
  radioState.obd = {state: 'connected', text: '', name: 'OBDLink MX+ 12345', sleep: 0, live: true, values: {rpm: 1596, coolant: 189, transPan: 196.2, gear: 4, shifter: 4, fuel: 12.4, outside: 54}}; await wait(1100);
  ok('warns about an adapter that never sleeps', /NOT set to sleep/.test(txt('[data-about=obd]'))); radioState.obd.sleep = 10; await wait(1100); ok('says when it sleeps', /after 10 quiet minutes/.test(txt('[data-about=obd]')));
  onHome(''); await wait(80); ok('home shows engine readings', txt('[data-v=rpm]') === '1,596 rpm' && txt('.met [data-v=trans]') === '196 °F' && txt('.met [data-v=coolant]') === '189 °F' && txt('.met [data-v=battery]') === '13.7 V' && !$('.met [data-v=heading]'));
  ok('gear and fuel', txt('.gear') === 'Gear 4' && txt('#ago') === '12.4 gal'); delete radioState.obd.values.transPan; radioState.obd.values.gear = 0; delete radioState.obd.values.shifter; await wait(1100); ok('a missing reading shows a dash, not an old number', txt('.met [data-v=trans]') === '–' && txt('.gear') === '');
  { const v = radioState.obd.values, says = async (n, want, set) => { Object.assign(v, set); await wait(1100); ok(n, txt('.gear') === want); };
    await says('Park, though the transmission says first gear', 'Park', {gear: 1, shifter: 1, speed: 0}); await says('Reverse', 'Reverse', {shifter: 2}); await says('Neutral', 'Neutral', {shifter: 3}); await says('stopped in Drive', 'Gear 1', {shifter: 4}); await says('Drive before a gear is known', 'Drive', {gear: 0});
    await says('no gear while stopped if the shifter is not known', '', {gear: 1, shifter: null}); await says('a gear once moving', 'Gear 2', {gear: 2, speed: 14}); drive.reverse = 1; await says('the radio knows reverse by itself', 'Reverse', {}); drive.reverse = 0; }
  click('.dock [data-go="truck"]'); await wait(80); ok('outside temperature', txt('#s-outside') === '54 °F' && !$('#s-outside').hidden); menu('data'); await wait(1100); ok('engine graphs', txt('#l-obd') === 'Connected' && /Engine/.test(txt('#plots')));
  radioState.obd = {state: 'waiting', text: '', name: '', sleep: -1, live: false, values: {}}; await wait(1100); ok('goes back when the truck is off', txt('#l-obd') === 'Truck is off' && !$('[data-v=rpm]') && !!$('.met [data-v=heading]') && !/Engine/.test(txt('#plots')) && $('#s-outside').hidden); prefs.obd = '0';

  drive.tires = [33, 33, 32, null]; menu('truck'); await wait(1100); ok('no tire status without the adapter', txt('#s-tires') === 'No adapter');
  radioState.obd = {state: 'connected', text: '', name: 'OBDLink', sleep: 10, live: true, askTires: true, values: {coolant: 231, transPan: 200, fuel: 12.4, odometer: 84310.4}}; prefs.obd = '1'; await wait(1100);
  const psi = i => document.querySelectorAll('.psi')[i]; ok('tire pressures, and one not heard yet', psi(0).textContent.includes('33 psi') && psi(3).textContent.includes('–') && txt('#s-tires') === 'Some missing');
  drive.tires = [33, 33, 24.4, 32]; await wait(1100); ok('low tire', psi(2).classList.contains('low') && /Low, rear left/.test(psi(2).textContent) && txt('#s-tires') === '1 low');
  click('.psi'); ok('a tap does not swap tires', prefs.tireMap === '0,1,2,3'); psi(0).onpointerdown(); await wait(750); psi(0).onpointerup(); psi(0).onclick(); psi(3).onclick(); ok('hold, then tap, swaps two', prefs.tireMap === '3,1,2,0'); psi(1).onclick(); ok('and only once', prefs.tireMap === '3,1,2,0');
  radioState.obd.askTires = false; drive.tires = [null, null, null, null]; await wait(1100); ok('says when the adapter cannot ask', txt('#s-tires') === 'Not supported');
  drive.hot = {trans: false, coolant: true}; onHome(''); await wait(1100); ok('a hot reading turns amber', $('.met [data-v=coolant]').parentElement.classList.contains('warn') && !$('.met [data-v=trans]').parentElement.classList.contains('warn')); drive.hot.coolant = false;
  click('.dock [data-go="truck"]'); await wait(80); menu('service'); await wait(80); ok('codes not read yet', /Not read yet/.test(txt('#codes'))); ok('mileage from the truck', /Read from the truck/.test(txt('#svc')));
  drive.codes = {t: Date.now(), light: false, stored: [], pending: [], permanent: []}; await wait(1100); ok('no codes', /No engine codes/.test(txt('#codes')));
  drive.codes = {t: Date.now(), light: true, stored: [{code: 'P0420', text: '<b>x</b>', first: Date.now()}], pending: [{code: 'P0420', text: 'x', first: null}, {code: 'P0171', text: 'Lean', first: null}], permanent: []}; await wait(1100); ok('codes appear by themselves, once each', /1 engine code/.test(txt('#codes')) && document.querySelectorAll('.code').length === 2 && txt('.code span') === '<b>x</b>');
  menu('trips'); await wait(80); click('[data-drive]'); ok('a drive opens its graph', last().startsWith('["graph"') && $('#triplist').hidden && !!$('.graph path') && document.querySelectorAll('[data-signal]').length === 6);
  click('[data-signal="trans"]'); ok('lowest, average, highest', /120 °F/.test(txt('.stats')) && /247 °F/.test(txt('.stats')) && /Alert at 240/.test(txt('.graph')));
  { const a = $('.plotarea'), r = a.getBoundingClientRect(); a.onpointermove({clientX: r.left}); ok('sliding reads a moment', /120 °F/.test(txt('.at')) && !$('.cross').hidden); } click('[data-back]'); ok('back to the list', !$('#triplist').hidden && $('#drive').hidden);
  window.noGraph = true; click('#now>div'); ok('says when there is no graph', /This drive/.test(txt('#drive')) && /No graph was saved/.test(txt('#drive'))); window.noGraph = false; menu('trips'); ok('Trips goes back to the list', $('#drive').hidden);
  click('[data-tab="fills"]'); ok('explains an empty fill-up log', /by themselves/.test(txt('#fills'))); fillList = [{t: Date.now(), added: 12.2, full: false, miles: 200, mpg: 15, measured: 150, used: 10}, {t: Date.now(), added: 15.6, full: true, miles: 280, mpg: 20, measured: 100, used: 5}, {t: Date.now(), added: 9, full: false, miles: null, mpg: null, measured: null, used: null}]; click('[data-tab="fills"]');
  ok('fill-ups and a fair average', /over 16 gal/.test(txt('#fills')) && document.querySelectorAll('.fill').length === 3 && txt('#fills .cards b') === '16.7 mpg'); click('[data-tab="drives"]');
  radioState.obd = {state: 'waiting', text: '', name: '', sleep: -1, live: false, values: {}}; prefs.obd = '0'; drive.codes = null;

  menu('service'); await wait(80); ok('oil miles left', $('#svc').textContent.includes('3,690 mi left')); ok('tires overdue', $('#svc').textContent.includes('310 mi overdue'));
  click('[data-done="tires"]'); ok('done now resets it', prefs.tiresAt === '84310' && $('#svc').textContent.includes('5,000 mi left'));
  click('[data-odo]'); click('[data-k="Clear"]'); for (const k of '90125') click(`[data-k="${k}"]`); click('[data-k="Save"]'); ok('mileage keypad', prefs.odo === '90125');
  menu('trips'); await wait(80); ok('trips listed', document.querySelectorAll('#triplist .trip').length === 9 && txt('#now b') === '12.4 mi');
  click('.dock [data-go="trail"]'); await wait(80); ok('grade', txt('.dial b') === '6%');
  prefs.autoNight = '1'; drive.day = true; await wait(1100); ok('day theme by the sun', document.documentElement.dataset.theme === 'day' && screen() === 'trail'); drive.day = false; await wait(1100); ok('night theme by the sun', document.documentElement.dataset.theme === 'night');
  onHome(''); await wait(80); ok('Home button returns home', screen() === 'home'); ok('still no errors', !$('.broke'));
  } catch (e) { ok('checks ran to the end: ' + e.message, false); }
  const p = document.createElement('pre'); p.id = 'checks'; p.textContent = out.join('\n') + (out.some(l => l.startsWith('FAIL')) ? '\nSOME FAILED' : '\nALL PASSED'); document.body.append(p);
})();
