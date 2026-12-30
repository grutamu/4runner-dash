# What this truck and radio really send

Measured on the truck on 2026-12-29, parked with the engine running. The layouts come from how the radio's own
apps read the same messages. The CAN box plugged in behind the radio decides what gets through; it passes on
only a small part of what the truck knows.

## From the CAN box

Topway message `0x501`, about once a second each. `arg1` is the ID.

| ID | Example | Meaning | Status |
|---|---|---|---|
| 0x21 | `00 00 00 00 00 7B 01` | Average speed x10, minutes driven, range (0x7B = 123), unit (1 = miles) | Range confirmed counting down. Average speed and minutes stay at 0, so the dash times the drive itself |
| 0x22 | `01 00 00` | Fuel use right now, x10 | Stays at 0, so the dash treats 0 as not supplied |
| 0x23 | `01 00 A0 00 9B ...` | Average x10 (0xA0 = 16.0), then the last five trips | Plausible; compare with the truck's display |
| 0x24 | `00 03` | Doors and other body switches | First byte: went to `40` for 28 seconds, probably one door; which one is not confirmed. Second byte: `03` running, fell to `00` with the key off for 8 seconds and came back, so it follows the ignition |
| 0x25 | `07 40 40 40 40 40` | Tires | All five identical, so probably a placeholder. Not shown as pressure |
| 0x26 | `20 00 00 00 00 00` | Vehicle settings | Not decoded |
| 0x27 | `01 FF FF ...` | Fuel use, minute by minute | Empty while parked |

The first byte of 0x22 and 0x23 is a unit in the radio's code, where 1 means km/L. Here it flips between 0 and 1
while the values stay the same, and 16 km/L is not possible for this truck, so the app treats them as mpg.

**Not supplied while parked and idling:** RPM, coolant, transmission temperature, gear, throttle, fuel level,
odometer, outside temperature. `com.tw.carinfoservice` has a slot for each, but returns -1, or 0 for RPM with
the engine running. These need an [OBD-II adapter](vehicle-data.md#which-adapter-obdlink-mx-over-bluetooth). A drive could still reveal messages that are not sent when parked.

`carinfoservice` does supply battery voltage, measured by the radio.

**Turn signals: not known.** `carinfoservice` has slots for `leftSignal`, `rightSignal` and `hazards`, and the app already reads and
logs them, but nobody has watched them with a signal on. To check: ignition on, open the Test page, and try left, right and hazards for 10
seconds each. Watch those three under Vehicle service, and 0x24 on the left, which carries body switches.

- If one changes, arrows on Home are a small job. The app reads this service once a second, so the arrows would blink on their own timer.
- If nothing changes, the OBD-II adapter is the other route, and a long shot. [OBDb](https://github.com/OBDb/Toyota-4Runner) lists no turn signal
  request for the 4Runner. Other Toyotas broadcast it as CAN message [0x614](https://github.com/commaai/opendbc/blob/master/opendbc/dbc/generator/toyota/_toyota_2017.dbc),
  but whether this truck does, and whether it reaches the OBD port, is unknown. Listening for it would also interrupt the other readings.

## Tuner

| Message | Meaning |
|---|---|
| receive 0x401, arg1 0 | Bytes 2-3 are the frequency (0x24FE = 94.70 MHz), byte 4 program type, then 8 characters |
| receive 0x404, arg1 0 | Station text (RDS), 8 characters at a time |
| receive 0x402 | A saved preset. None received so far |
| send 0x401, 1, 0 or 1 | Seek. Direction not confirmed |
| send 0x401, 2, 0 or 1 | Step. Direction not confirmed |
| send 0x401, 5, 0-2 | Change band |
| send 0x401, 8, n | **Overwrites preset n.** The app does not use it |
| send 0x301, 192, 1 | **Sound on:** route the tuner to the speakers. Then 0x9e00, 1 and 0x9e11, 192, 1, as NavRadio does |
| send 0x301, 192, 0 | Sound off |
| receive 0x301 | arg1 is the current source: 1 tuner, 0 none |

Tuning works without any sound, so a station on screen does not mean FM is playing. Topway's service takes Android
audio focus for the tuner and switches it off when another app plays. Confirmed with CarPlay music on 2026-12-29.

No command to tune straight to a frequency has been found, so the scale on the Radio screen is display only.

## Volume

`com.tw.service.xt`, bind action `com.tw.service.xt.CommandService.Bind`: 40 up, 41 down, 46 report. Register a
callback with 1 to be told about changes.

The same service has more commands. Volume (40, 41, 46) and reverse (52) match the
[published list](https://github.com/junior071295/vw-mib3-launcher) and work on the truck; the rest follow it and are **untested**:

| Number | Command | Number | Command |
|---|---|---|---|
| 16 | Tune to a frequency, as text. Not used yet; could replace stepping to saved stations | 42, 47 | Mute, report mute |
| 19, 20, 21 | Dial, answer, hang up | 59, 60 | Brighter, dimmer |
| 23, 24, 25 | Bluetooth music: play or pause, previous, next | 65, 66 | Screen off, screen on |
| 28 | Report whether a phone is connected | | |

Callbacks: 1 volume, 2 mute, 4 call (code, number, name), 5 phone connected, 6 reverse.
