# Head unit research

Researched 2026-12-29 without access to the unit. Items marked **check** need the probe script.

## Which T10

The store is CarTrimHome (cartrimhome.com). It sells more than one T10 for the 2010-2024 4Runner:

| | T10 V2.1 | T10 V4 |
|---|---|---|
| Screen | 9.5" | 12.3", no knobs |
| Listed resolution | 1920x720 | 1920x1080 |
| Chip | Unisoc UIS7862 | Unisoc UIS7862 |
| Memory | 4 or 6 GB | 4 or 6 GB |
| Listed Android version | 12 | 12+ |
| Firmware | TS10 | TS10 |

**Check** the version, the real resolution, and the real Android version. TS10 units often run
Android 10 whatever the listing says; two TS10 projects below target Android 10. The sketches are
drawn at 1920x720 and also adapt to 1920x1080.

Sources: [V2.1 listing](https://cartrimhome.com/pre-sale-t10-head-unit-for-toyota-4runner),
[V4 listing](https://cartrimhome.com/Car-Multimedia-Stereo-Radio-Audio-Head-Unit-For-TOYOTA-4Runner),
[Trail4Runner install review](https://trail4runner.com/2021/09/23/t10-head-unit-5th-gen-4runner-install-review/)

## Firmware: Topway, not FYT

TS10 is Topway firmware. Most launcher projects for this chip target FYT firmware and its
`com.syu.*` services, which should not be expected on this unit. Topway has its own interfaces:

| Interface | What it offers |
|---|---|
| `com.tw.carinfoservice` | Vehicle data: speed, RPM, gear, doors, tire pressure, transmission temp, coolant, fuel, odometer, steering angle |
| `com.tw.service.xt` | Radio, Bluetooth calls, media, volume, brightness, screen on/off |
| `android.tw.john.TWUtil` | Low-level messages to the radio's microcontroller |

These come from reading another TS10 launcher,
[vw-mib3-launcher](https://github.com/junior071295/vw-mib3-launcher). It has no license, so use it
as a reference and do not copy its code.

The interface listing a value does not mean the 4Runner supplies it. Values pass through the small
CAN bus box included with the T10, and only what that box decodes for this truck will arrive.
**Check** each one while the truck is running.

## Consequences for the design

- **Climate:** the 4Runner keeps its physical climate knobs, so there is no Tesla-style temperature
  control in the dock. It shows outside temperature.
- **Surrounding traffic:** Tesla draws nearby cars from its cameras. This truck has no equivalent
  feed, so the drive view shows only the truck.
- **CarPlay:** it runs in the unit's own TLink app and owns maps and music. The dash opens it and
  does not duplicate either one.
- **Touch targets:** on the 9.5" screen (about 216 pixels per inch) dock buttons are about 12 mm
  and the smallest text is about 3 mm tall.
- **Reverse camera:** leave it to the firmware. The app must never block it.

## Controlling the radio

`com.tw.service.xt` has calls for next, previous, seek, set channel, and change band, and reports
the tuned channel back. Station names and song text (RDS) are not in that interface. Other projects
read them through `TWUtil`. **Check** both, and whether saved presets can be read or the dash should
keep its own.

## Showing things over CarPlay

Android lets an app draw over others once the owner grants permission, which is how sketch 3 would
work. No report was found of anyone doing this over TLink on a TS10, so **test it early**. If it
does not work, the fallbacks are an alert sound, or bringing the dash to the front for serious
alerts only.

The V4 listing advertises split screen but excludes some preinstalled apps. **Check** whether TLink
is one of them, since split screen would allow a permanent metrics strip beside CarPlay.

## Proposed app

- Kotlin and Jetpack Compose, installed over ADB and set as the home app. The stock launcher stays
  installed as the way back.
- One vehicle-data layer with interchangeable sources: sample data, `carinfoservice`, OBD-II, and
  phone-style sensors (GPS). The interface can then be built without the truck.
- **Check** whether the unit has an accelerometer. If not, pitch and roll need a small USB or
  Bluetooth sensor.
