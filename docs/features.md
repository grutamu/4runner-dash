# Optional features

Each has a switch under **Settings** (the sliders icon in the bottom bar). Added in version 0.3 on 2026-12-29.
**None of these has run in the truck yet.**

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
