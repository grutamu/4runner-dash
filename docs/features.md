# Optional features

Each has a switch under **Settings** (the sliders icon in the bottom bar, then **All settings**). Added in version 0.3 on
2026-12-29, and 0.4 on 2026-12-30. **None of these has run in the truck yet.**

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
| Start in CarPlay | **Off** until tested | Opens CarPlay once per start-up, after the radio has said "not in reverse" for 8 seconds without a break and the dash is in front. A touch cancels it. It does not know whether a phone is connected |
| Quick controls | Always | The sliders icon: brightness, volume, mute, colors, screen off, Wi-Fi |
| Day and night brightness | On | Remembers the level you set by day and by night, and switches at sunrise and sunset |
| Now playing | On | The tuner when it is the source, otherwise the song another app or Bluetooth phone reports |
| Phone | Always | Keypad, answer and hang up for a phone on Bluetooth. Pairing and contacts still open the stock app |

**Not finished:**

- *CarPlay song names.* They show only if AutoKit gives them to Android, which is unknown. AutoKit also contains an
  interface for other apps with listeners for songs, calls and connection (`cn.manstep.phonemirrorBox.sdk`, seen in a
  [public scan](https://hybrid-analysis.com/sample/8804809a167e3fac8c893616373f561be09e7fa45903a8b7669d8134b42d1356/6786b5e0735f6133b10a5089)
  of a slightly newer version). How to call it is not published.
- *A pop-up for incoming calls.* The radio reports calls with a code whose meaning is not published. The app records the
  code, never the name or number.

`scripts/pull-radio-apps.sh <head unit IP>:5555` copies the apps that answer both. Run it while CarPlay plays a song.

### Permissions

Android asks for two on its own pages, both reached from Settings in the dash:

- **Modify system settings**, for brightness.
- **Notification access**, for now playing. Android has no narrower permission for this. It would let an app read every
  notification; `MediaAccess` is empty and reads none.

### Test in the truck, parked, foot on the brake

1. **Camera first.** Finish the [version 0.2 camera test](head-unit.md#carplay-covering-the-backup-camera), then turn on
   Start in CarPlay. Restart and select reverse at once, hold 30 seconds: the camera must stay. Shift to Park: CarPlay
   opens about 8 seconds later. Restart again and select reverse **just as CarPlay is opening**, several times. That is
   the one moment the app cannot guard. If the camera is ever covered, turn the switch off.
2. **Screen off.** Touch the screen to wake it. Until a touch has worked once, it comes back by itself after 15 seconds.
   Then turn it off and select reverse: the camera must appear.
3. **Brightness.** If the slider does nothing, try Radio dimmer and Radio brighter on the Test page.
4. **Calls**, with a phone on Bluetooth and CarPlay disconnected: dial, answer, hang up, and one missed call. Note the
   call code at the bottom of the Test page at each step.

## Reverse

Nothing may cover the backup camera. The radio announces reverse with message `0x9f1c` and through
`com.tw.service.xt` (callback 6, request 52). On either, both overlays are removed at once, and alerts wait until
reverse ends. The readout is not drawn at all until the radio has said it is *not* in reverse. Do not use the
`revserse_status` system setting: it is set to 1 and was seen stuck there while parked.

## Sending drives to Grafana

Sends speed, voltage, elevation, range, mpg and trip totals every 10 seconds of driving to
`<address>/api/v1/import/prometheus`, the VictoriaMetrics import format. Location is never sent. Readings queue on
the radio (up to 40 MB) and go when Wi-Fi is available. Plain `http` is only accepted for home network addresses,
and redirects are not followed. The page itself is blocked from the network; only this uploader uses it.

Still needed at home: a VictoriaMetrics server, and a Grafana data source pointing at it.

## Tests

- `app/test/logic.sh`: trips, alerts, sunset, grade and upload rules, on the computer.
- `app/test/run.sh`: every switch and button, in desktop Chrome.
- `app/test/device/run.sh emulator-5580`: the real app on an emulator with a pretend radio, including reverse.
