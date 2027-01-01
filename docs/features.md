# Optional features

Each has a switch under **Settings** (the sliders icon in the bottom bar, then **All settings**). Added in version 0.3 on
2026-12-29, and 0.4 to 0.6 on 2026-12-30. **None of these has run in the truck yet.**

| Feature | Starts | How it works | Check in the truck |
|---|---|---|---|
| Readout over CarPlay | Off | Speed, voltage and elevation in a corner of your choice. Tap it to return to the dash | It disappears in reverse, before turning it on for driving |
| Battery watch | On | Warns after 30 s below the limit (12.8 V) while driving. Also records one voltage per start-up | Voltage on the Trips screen |
| Trip log | On | Distance, moving time, climb and mpg. A drive ends 2 minutes after the key is off, or 15 minutes after the last movement | Compare with the trip meter |
| Low range alert | On | Warns once at 40 miles, and again only after refuelling | |
| Trail screen | On | Elevation graph and road grade from GPS altitude, so both are approximate | A known hill |
| Save my path | Off | **Saves location**, in the app's private storage only. Shows the way back to the start | |
| Automatic day and night | On | Calculated from date and position; nothing is looked up online. The Night button turns it off | |
| Service reminders | On | Needs the mileage once; GPS adds to it | |
| Favorite apps | On | Hold an app in the drawer to pin it to the bottom bar, up to 3 | |
| Saved stations | On | Hold a preset to save. There is no known command to jump to a station, so the dash steps there and watches the tuner | **Stepping has never been tried on the radio** |
| Door open display | On | Learns doors one at a time under Set up | Every door |
| Send drives to Grafana | Off | See below | |

## Version 0.4

| Feature | Starts | How it works |
|---|---|---|
| Start in CarPlay | **Off** until tested | Opens CarPlay once per start-up, when a phone connects to it. Without a phone it never opens. [How](#start-in-carplay) |
| Quick controls | Always | The sliders icon: brightness, volume, mute, colors, screen off, Wi-Fi |
| Day and night brightness | On | Remembers the level you set by day and by night, and switches at sunrise and sunset |
| Now playing | On | Home shows the tuner only while it is the source, otherwise the song another app or Bluetooth phone reports. See [below](#home-shows-what-is-playing) |
| Phone | Always | Keypad, answer and hang up for a phone on Bluetooth. Pairing and contacts still open the stock app |

**Not finished:**

- *CarPlay song names.* They show only if AutoKit gives them to Android, which is unknown. If it does not, the service that
  Start in CarPlay asks (below) also offers songs and calls (its requests 4 and 5). Not built.
- *A pop-up for incoming calls.* The radio reports calls with a code whose meaning is not published. The app records the
  code, never the name or number.

`scripts/pull-radio-apps.sh <head unit IP>:5555` copies the apps that answer both. Run it while CarPlay plays a song.

### Start in CarPlay

AutoKit, the CarPlay app, has a service that other apps may use. The dash connects to it, which also starts AutoKit in the
background without its window, and asks once a second for its state: 0 nothing, 2 dongle, 4 phone connected.

- It opens CarPlay when the state is 4, after a 4 second notice on screen. A touch during the notice cancels it.
- It first needs 8 seconds of "not in reverse" without a break, with the dash in front. Until then the dash does not even
  connect to AutoKit, and it lets go as soon as reverse is selected.
- Opening CarPlay by hand, or 30 seconds in another app, cancels it until the next start-up.
- No answer, or an unexpected one, counts as no phone. Settings shows what AutoKit last said.

**Not tried in the truck.** The service was read from a [published copy of AutoKit 2025.03.19](https://github.com/lvalen91/CPC200-CCPA_resources/tree/main/carlinkit/autokit/original).
The truck has 2024.04.29. Three things decide whether it works there:

1. Whether 2024.04.29 has the same service with the same numbers.
2. Whether AutoKit may use the dongle while its window is closed. It only asks for that permission when its window is open.
   Android gives it without asking to the app chosen for the dongle, which the [camera fix](head-unit.md#carplay-covering-the-backup-camera) makes the dash.
3. Whether AutoKit opens its own window when it finds the dongle. 2024.04.29 was seen doing that; in 2025.03.19 that setting is off by default.

`scripts/pull-radio-apps.sh` collects what is needed to answer all three.

### Permissions

Android asks for two on its own pages, both reached from Settings in the dash:

- **Modify system settings**, for brightness.
- **Notification access**, for now playing. Android has no narrower permission for this. It would let an app read every
  notification; `MediaAccess` is empty and reads none.

### Test in the truck, parked, foot on the brake

1. **Camera first.** Finish the [version 0.2 camera test](head-unit.md#carplay-covering-the-backup-camera). Leave AutoKit's own
   "Automatic Start" off, then turn on Start in CarPlay here.
   - *Phone off:* restart and wait two minutes. CarPlay must not open. Settings should say "Ready".
   - *Phone on:* restart. A notice appears once the phone connects, then CarPlay opens.
   - *Reverse:* restart, select reverse at once and hold 30 seconds: the camera must stay. Then select reverse **during the
     notice**, and **just as CarPlay is opening**, several times. That last moment is the one the app cannot guard.
     If the camera is ever covered, turn the switch off.
2. **Screen off.** Touch the screen to wake it. Until a touch has worked once, it comes back by itself after 15 seconds.
   Then turn it off and select reverse: the camera must appear.
3. **Brightness.** If the slider does nothing, try Radio dimmer and Radio brighter on the Test page.
4. **Calls**, with a phone on Bluetooth and CarPlay disconnected: dial, answer, hang up, and one missed call. Note the
   call code at the bottom of the Test page at each step.

## Version 0.5: truck data adapter

Reads the truck through a Bluetooth OBD-II adapter. Made for the [OBDLink MX+](vehicle-data.md#which-adapter-obdlink-mx-over-bluetooth);
others that use classic Bluetooth should work too. **Off** until switched on. Tested only against a pretend adapter.

| Where | What it adds |
|---|---|
| Home | Engine speed, transmission temperature and coolant replace drive time, elevation and heading. Shifter position or gear, and gallons too |
| Right now | Mpg at this moment, worked out from road speed and the air going into the engine. **An estimate, and a dash without the adapter**: the CAN box only sends 0. Coasting reads up to 99, which also lifts the average on a drive's mpg graph |
| Live data | Graphs of engine speed, transmission temperature and coolant |
| Trail, Truck | Transmission temperature and coolant; outside temperature |
| Service | The truck's odometer, if it is within 300 miles of the mileage entered or none was entered |
| Grafana | The same readings, if sending is on |

When the adapter is off or silent the screens go back to how they were. A reading that stops is shown as a dash.

**Setting it up**, parked with the engine running:

1. Plug the adapter in and press its button.
2. Settings, **Truck data adapter**, on. Tap **Bluetooth settings** and pair the adapter there.
3. Come back. A paired OBDLink is chosen by itself; tap any other brand.
4. Close Torque, OBDLink or similar apps, here and on your phone. Only one can use the adapter at a time.

**Check in the truck:**

- CarPlay and a phone on Bluetooth both stay connected. If either drops, turn the switch off.
- Mileage, fuel and engine speed on the Test page agree with the dash gauges.
- Home says Park, Reverse, Neutral and a gear as you shift, foot on the brake. `gear` alone says 1 in Park (seen in this truck), so the
  dash also asks where the shifter is. If the truck does not answer that, Home shows a gear only above 2 mph.
- "Right now" is believable at a steady speed. If it stays a dash, the truck does not answer the airflow request (`air` on the Test page).
- Settings says how long the adapter waits before sleeping, and its [light blinks](vehicle-data.md#battery-drain) 20 minutes after parking.

If Android's Bluetooth is off, the dash turns it on once per drive while this switch is on. The log keeps the adapter's first
raw reply to each request, and all readings every 5 seconds.

## Version 0.6: alerts, codes, tires, fill-ups and drive graphs

All start on, and all but the graphs need the data adapter. Tested against a pretend adapter and replies recorded from
real 4Runners by [OBDb](https://github.com/OBDb/Toyota-4Runner), not yet in this truck.

| Feature | Where | How it works |
|---|---|---|
| Transmission heat alert | Any screen, over CarPlay | Pan temperature at 240 F for 15 s. Adjustable, 200-280 |
| Engine heat alert | Any screen, over CarPlay | Coolant at 230 F for 10 s. Adjustable, 215-250 |
| Engine codes | Truck, Service | Reads stored, pending and permanent codes with a plain meaning, and alerts once for a new one. **It cannot clear codes** |
| Tire pressure | Truck, Tires | Each wheel, once a minute. Alerts at 28 psi for 90 s. Adjustable, 15-45. Turn it off when airing down |
| Fill-up log | Trips, Fill-ups | See below. Nothing to type |
| Drive graphs | Trips, tap a drive | Lowest, average, highest and a graph of each reading. Slide along it to read a moment. Speed, battery, elevation and mpg work without the adapter. The last 150 drives are kept, without location |

**Why 240 F.** Toyota's limit was not found. Owners report the truck's own light coming on between
[270 and 302 F](https://www.toyota-4runner.org/threads/a-t-oil-temperature-light-what-temperature.297126/), 160-170 F on the highway, and up to about
[235 F](https://www.escapeforum.org/threads/5th-gen-4runner-mods.99703/page-4) towing up a steep climb. 230 F for coolant is a judgment, not a Toyota figure. Adjust both after seeing normal drives.

### Fill-ups without typing

The dash watches the fuel gauge. A rise of 2.5 gallons or more that stays is a fill-up, logged 5 to 15 minutes after driving
away. Mpg is miles from the truck's odometer divided by how far the gauge fell.

- The gauge cannot see the top of the tank: no recorded 4Runner reads above 21.8 of 23 gallons. So each tank is measured from
  where the needle starts to fall. "Over 15 gal" means it was filled past what the gauge sees.
- In a simulation of 200 fill-ups none were missed or imagined. Averages were within 5%, or 8% if the needle is very slow, and
  a single tank can be 10% off. A real gauge may also be uneven across its range, so compare a few tanks with pump receipts.
- A splash of under 2.5 gallons is not noticed, and makes that tank look better than it was.

### Check in the truck

- **Tires, first.** Nobody has recorded a proper try on a 2019; the 2018 and 2020 both answer. Drive 10 minutes, then compare with a
  gauge. "No answer yet" after that means it does not work on this truck.
- **Which wheel is which.** Let 5 psi out of one tire, or compare all four. If two are the wrong way round, hold one and tap the
  other. A tire rotation can change this.
- **Codes.** With no light on, Service should say "No engine codes".
- **Heat.** Set the transmission alert to 200 F for one drive to see it appear over CarPlay, then put it back.

### Music for someone without CarPlay

Already there from version 0.4: a phone on the radio's Bluetooth shows its song on Home, with previous, play and next. Not tested yet.

## Automatic updates

Starts on. The dash reads this project's GitHub releases 30 seconds after starting and every 6 hours, downloads a newer version,
and checks it against its published checksum. Nothing about the truck is sent.

- It offers each version once, on Home, never while moving or in reverse, nor until GPS says the truck is stopped. After that it
  waits under Settings, **Install**.
- Android asks **"Do you want to install an update?"** every time. Android 10 gives an ordinary app no way to skip that.
- The first time, Android also wants **Allow from this source** switched on for 4Runner Dash. Then go back and tap Install again.
- **Restart the radio once after replacing version 0.1 or 0.2.** They had no internet permission, and Android 10 keeps blocking the app
  until a restart (`EPERM` in the log). Turning the key off is not enough, because the radio only sleeps. Seen on the truck and on an emulator.
- Settings, trips and permissions are kept. Android refuses an update that is not signed with the same key.

**Check in the truck:** the dash comes back as the home screen after an update, and the dongle still does not open CarPlay by itself.

## Keep Tailscale connected

Starts on. The radio force-stops Tailscale [when the key goes off](head-unit.md#what-the-radio-does-when-the-key-goes-off), which
also cuts off remote access to the radio. When there is internet but no VPN, the dash asks Tailscale to connect.

- It waits 20 seconds, then asks up to four times with growing gaps. Turning the key on starts that over.
- It never asks in reverse or with the key off.
- It cannot tell why Tailscale is off. **Turn this switch off before disconnecting Tailscale on purpose**, or it will come back.
- Settings says whether it is connected. The log keeps each change and request under `"src":"tailscale"`.

**Not tried in the truck.** Check: turn the key off for a few minutes, then on, and leave Tailscale alone. Settings should say
"Connected" within a minute of the internet coming back. Then do the same with a full restart.

How a change becomes a release: [the ship-change skill](../.claude/skills/ship-change/SKILL.md).

## Keep the CarPlay dongle awake

Starts on. The dongle restarts itself about 11 seconds after the last app stopped talking to it. Once the dash became its chosen app
it did that every 11-12 seconds whenever CarPlay was closed (seen on the 2026-12-30 drive), and each time Android opens
`DongleActivity`, which may blink the backup camera. The dash now tells the dongle "still here" every 2 seconds.

- **AutoKit still runs CarPlay.** The [published AutoKit code](https://github.com/lvalen91/CPC200-CCPA_resources/tree/main/carlinkit/autokit) takes the dongle by force when it opens, and the dash then lets go. If
  it has not been taken 10 seconds after CarPlay was opened, the dash lets go anyway.
- The dash never takes the dongle by force, and never asks for permission to use it. It takes it back once CarPlay has released it.
- It opens nothing on screen and keeps going in reverse, which is when a restart would do harm.
- If the dongle says a phone is connected, **Start in CarPlay** uses that too. It may not say so unless a CarPlay session has been
  asked for, which the dash does not do yet: the phone's sound would have nowhere to go.
- The log notes what the dongle sends under `"src":"dongle"`: kinds and lengths only, never names or addresses.

This is the first step towards CarPlay inside the dash, without AutoKit. Picture, touch, sound and microphone are not built. The
messages were worked out by [node-CarPlay](https://github.com/rhysmorgan134/node-CarPlay) and
[CPC200-CCPA_resources](https://github.com/lvalen91/CPC200-CCPA_resources).

**Not tried in the truck**, only against a pretend dongle. Check, parked:

1. Close CarPlay and restart the radio. After a minute Settings should say "Connected", and the log should have one `attached`, not one
   every 12 seconds.
2. Open CarPlay. It must connect as before. Play music, go Home, and wait a minute: it must keep playing.
3. With CarPlay closed, select reverse for 30 seconds: the camera must not blink.
4. Leave CarPlay closed with your phone nearby and play music on it. If the phone joins CarPlay by itself and goes silent, note it.

If CarPlay does not connect, turn this switch off.

## Home shows what is playing

Not yet installed or tested in the truck. Before this, Home fell back to the FM panel whenever no other app reported a song.
Now the upper right of Home shows:

| When | Home shows |
|---|---|
| The tuner is the source | Station, seek and presets, as before |
| Another app or a Bluetooth phone reports a song | Song, artist, previous, play and next |
| Something is playing but no app says what | "Audio is playing", and **Allow song names** if notification access is off |
| Nothing is playing | "Nothing playing" |

To start FM, use the Radio screen. With the **Now playing** switch off, Home always shows the radio.

**Check in the truck:** play music in CarPlay, go Home, and tap **Allow song names** if it is there. If Home then still says
"Audio is playing", AutoKit does not share song names with Android, and its own interface (see version 0.4) is the next thing to try.

## Reverse

Nothing may cover the backup camera. The radio announces reverse with message `0x9f1c` and through
`com.tw.service.xt` (callback 6, request 52). On either, both overlays are removed at once, and alerts wait until
reverse ends. An alert that reverse cut short is shown again. Alerts take turns, 20 seconds each: heat first, then an open door. The readout is not drawn at all until the radio has said it is *not* in reverse. Do not use the
`revserse_status` system setting: it is set to 1 and was seen stuck there while parked.

## Sending drives to Grafana

Sends speed, voltage, elevation, range, mpg and trip totals every 10 seconds of driving to
`<address>/api/v1/import/prometheus`, the VictoriaMetrics import format. Location is never sent. Readings queue on
the radio (up to 40 MB) and go when Wi-Fi is available. Plain `http` is only accepted for home network addresses,
and redirects are not followed. The page itself is blocked from the network; only this uploader and the updater use it.

Still needed at home: a VictoriaMetrics server, and a Grafana data source pointing at it.

## Tests

- `app/test/logic.sh`: trips, alerts, sunset, grade, upload rules, the adapter code against a pretend adapter, and fill-ups against a simulated truck, on the computer.
- `app/test/run.sh`: every switch and button, in desktop Chrome.
- `app/test/device/run.sh emulator-5580`: the real app on an emulator with a pretend radio, including reverse.
