# Head unit research

Researched 2026-12-29, then checked the same day with `scripts/probe-head-unit.sh` on the unit itself.
Items marked **check** are still open.

## The truck and the unit

- **Truck:** 2019 4Runner TRD Pro, Voodoo Blue.
- **Unit:** the original T10, sold as '9" Android 10+ T10', model TYRN10190602T10, black, 4 GB + 64 GB,
  for 2014-2019 factory radios.
- **CarPlay:** bought with the store's wired and wireless CarPlay dongle.

### Confirmed by the probe

| | |
|---|---|
| Screen | **1280x640** (2:1), density 160, so 1 dp = 1 px |
| Usable area | 1280x582 while the 58 px system bar shows; the full 1280x640 needs a full-screen app |
| Android | 10 (API 29), 64-bit |
| Chip | `ums512`, the UIS7862 platform |
| Memory, storage | 4 GB; 47 GB of 54 GB free |
| Firmware | Topway, `TS10.1.2_20230411.174729_THEME1`; no FYT (`com.syu.*`) packages |
| `com.tw.carinfoservice` | Installed (V1.0.0_230212) and running; Topway's own `com.tw.service` is connected to it |
| `com.tw.service.xt` | Installed (2022.02.17) and running |
| CarPlay app | `cn.manstep.phonemirrorBox` (2024.04.29.1049) |
| CarPlay dongle | Connected over USB as "Auto Box", ID 1314:1521 |
| USB host | Supported, and in use by the dongle |
| Motion sensors | **None.** Android lists an accelerometer and gyroscope as features, but the sensor service reports no sensors |
| GPS | Listed as a feature; reception not tested |
| Bluetooth | Not probed. TS10 owners describe two radios, one for phones and one for accessories. **Check**; see [vehicle data](vehicle-data.md#which-adapter-obdlink-mx-over-bluetooth) |
| Radio apps | Stock `com.tw.radio`, plus NavRadio (`com.navimods.radio` 4.25) and `su.boba.twradioselect` |
| Home apps | `com.dofun.variety` and `com.autolauncher.motorcar`; no default is set |

The store has reused this model number for the T10 V2.1 (1920x720, Android 12), so its current product
page describes a different unit. The 1280x720 found in search results for the old listing was also
wrong for this one.

Sources: [current listing](https://cartrimhome.com/pre-sale-t10-head-unit-for-toyota-4runner),
[Trail4Runner install review](https://trail4runner.com/2021/09/23/t10-head-unit-5th-gen-4runner-install-review/)

## Firmware: Topway, not FYT

The probe confirmed TS10, which is Topway firmware. Most launcher projects for this chip target FYT
firmware and its `com.syu.*` services, which this unit does not have. Topway has its own interfaces:

| Interface | What it offers |
|---|---|
| `com.tw.carinfoservice` | Vehicle data: speed, RPM, gear, doors, tire pressure, transmission temp, coolant, fuel, odometer, steering angle |
| `com.tw.service.xt` | Radio, Bluetooth calls, media, volume, brightness, screen on/off |
| `android.tw.john.TWUtil` | Low-level messages to the radio's microcontroller |

These come from reading another TS10 launcher,
[vw-mib3-launcher](https://github.com/junior071295/vw-mib3-launcher). It has no license, so use it
as a reference and do not copy its code.

The service is running, but the interface listing a value does not mean the 4Runner supplies it. Values pass through the small
CAN bus box included with the T10, and only what that box decodes for this truck will arrive.
**Check** each one while the truck is running.

## Consequences for the design

- **Climate:** the 4Runner keeps its physical climate knobs, so there is no Tesla-style temperature
  control in the dock. It shows outside temperature.
- **Surrounding traffic:** Tesla draws nearby cars from its cameras. This truck has no equivalent
  feed, so the drive view shows only the truck.
- **CarPlay:** the CarPlay button opens `cn.manstep.phonemirrorBox`, the app the dongle is assigned to.
  CarPlay owns maps and music. The dash opens it and does not duplicate either one.
- **Touch targets:** on a 9.5" screen, 1280x640 is about 150 pixels per inch, so dock buttons are
  about 13 mm and the smallest text is about 3.5 mm.
- **System bar:** the sketches use the full 1280x640, so the app has to hide the system bar.
- **Reverse camera:** leave it to the firmware. The app must never block it. See the next section.

## CarPlay covering the backup camera

**Status: switched on 2026-12-30, not yet confirmed.** Until then Android's USB settings still named AutoKit as the app for the
dongle, so the fix from version 0.2 never ran, and CarPlay opened by itself when the truck was started that evening. The setting
was then changed to the dash over ADB. The camera test below has not been done since.

- **To check:** `adb shell dumpsys usb`. Under `device_preferences`, "Auto Box" must say `dev.fourrunner.dash`.
- **To fix it on the radio:** when another app has the dongle, the dash warns at the top of Settings. Tap **Fix**, tick the "always"
  box in Android's question, then OK. This button has not been tried in the truck.

The owner saw CarPlay cover the camera when reversing straight after start-up. The restart log shows Android
opening AutoKit when the dongle powers up, about 2 seconds after the dash:

`USB_DEVICE_ATTACHED -> cn.manstep.phonemirrorBox/.Main1Activity -> .MainActivity`

The camera is an ordinary screen (`com.tw.reverse/.ReverseActivity`), so whatever opens later covers it. AutoKit's
"Automatic Start" only controls opening when a phone connects, and it is off. Opening for the dongle
(`InsertBoxAutoStart`) is fixed to on in its code, with no setting.

`DongleActivity` in the dash takes the dongle instead, with no window. The camera screen closes its picture when
anything pauses it and reopens it on return, so expect one short blink when the dongle connects. On 2026-12-30 the dongle was seen
reconnecting every 11-12 seconds while AutoKit was closed, so that blink could repeat. The dash now
[keeps the dongle awake](features.md#keep-the-carplay-dongle-awake) to stop that; not tried in the truck.

**Installing it**, parked:

1. Turn the radio on, wait until CarPlay has settled, and install with `app/build.sh <head unit IP>:5555`.
2. Unplug and replug the dongle, or restart. If asked, choose **4Runner Dash (keep CarPlay closed)** and **Always**.
3. Tap **Open CarPlay**. If AutoKit asks to use the dongle, allow it, but do not tick any "always open" box, which
   would give the dongle back to AutoKit.

**Testing it**, parked with a foot on the brake: restart three times, select reverse at once, and hold it for
30 seconds. The camera must appear and stay, apart from the blink. The app log records `dongle attached` each
time. Also check that CarPlay still connects and how long it takes.

**Undoing it:** uninstall the dash, or clear its defaults in Android's app settings, then choose AutoKit.

## What the radio does when the key goes off

It sleeps rather than shutting down: on 2026-12-30 it had been up for 28 hours. Just before sleeping, `com.tw.service` closes the
recent apps and force-stops nearly every other app, the dash and Tailscale included. The dash comes back because it is the home
screen. Nothing starts the others again, and Android does not restart a force-stopped VPN, even an always-on one.

The apps it spares are a list in its code, plus any package names in `/sdcard/.Tcfg/sleepKillPackage.cfg`, one per line. It reads
that file each time it goes to sleep. The file did not exist; it was added on 2026-12-30 with `com.tailscale.ipn` in it. **Not
confirmed yet**, and its effect on battery drain is unknown. Deleting the file undoes it.

## Controlling the radio

`com.tw.service.xt` has calls for next, previous, seek, set channel, and change band, and reports
the tuned channel back. Station names and song text (RDS) are not in that interface. Other projects
read them through `TWUtil`. **Check** both, and whether saved presets can be read or the dash should
keep its own.

NavRadio is installed next to the stock radio app. **Check** which one the owner uses, since the dash
must not fight it for the tuner.

## Showing things over CarPlay

**Works.** The owner saw the app's test banner on top of CarPlay on 2026-12-29. It uses Android's "display over
other apps" permission. A permanent readout over CarPlay (sketch 3) can use the same method; not built yet.

## Proposed app

- Built as a small Java app around the prototype page instead of Compose, so the sketches are the interface.
  Installed over ADB and set as the home app. The old launcher stays installed as the way back.
- One vehicle-data layer with interchangeable sources: sample data, `carinfoservice`, OBD-II, and
  phone-style sensors (GPS). The interface can then be built without the truck.
- The unit has no motion sensor, so pitch and roll on the Trail screen need a small USB or Bluetooth
  sensor, or an estimate from the truck's own g-force readings.
