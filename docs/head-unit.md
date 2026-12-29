# Head unit research

Researched 2026-12-29 without access to the unit. Items marked **check** need the probe script.

## The truck and the unit

- **Truck:** 2019 4Runner TRD Pro, Voodoo Blue.
- **Unit:** the original T10, sold as '9" Android 10+ T10', model TYRN10190602T10, black, 4 GB + 64 GB,
  for 2014-2019 factory radios.
- **CarPlay:** bought with the store's wired and wireless CarPlay dongle.

CarTrimHome has since reused that model number for the T10 V2.1, so today's product page describes a
different unit:

| | Original T10 (this one) | T10 V2.1 (sold now) |
|---|---|---|
| Screen | 9" in the listing; owner reports 9.5" | 9.5" |
| Resolution | 1280x720, from search results for the old listing and an XDA owner | 1920x720 |
| Shape | 16:9 | Ultra-wide |
| Android | 10+ | 12 |
| Chip | UIS7862 | UIS7862 |

**Check** the resolution first, since it decides the layout. Without ADB, measure the lit area: about
4.5" tall means 16:9, about 3.3" tall means ultra-wide. The sketches cover both, 16:9 first.

Sources: [old listing](https://cartrimhome.cn/pre-sale-t10-head-unit-for-toyota-4runner) and
[XDA owner](https://xdaforums.com/t/t10-toyota-4runner-head-unit-only-able-to-connect-using-a-mint-mobile-sim-and-not-t-mobile-or-att-help.4263649/)
(both read only as search excerpts), [current listing](https://cartrimhome.com/pre-sale-t10-head-unit-for-toyota-4runner),
[Trail4Runner install review](https://trail4runner.com/2021/09/23/t10-head-unit-5th-gen-4runner-install-review/)

## Firmware: probably Topway, not FYT

CarTrimHome describes the current T10 as TS10, which is Topway firmware. The original is assumed to be
the same; the probe will say. Most launcher projects for this chip target FYT firmware and its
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
- **CarPlay:** the dongle needs an app installed on the radio, which the store distributes as
  [StubApp](https://cartrimhome.com/Wireless-Carplay-Dongle). The radio may also have TLink built in.
  **Check** which one is in use, so the CarPlay button opens the right app. CarPlay owns maps and music. The dash opens it and
  does not duplicate either one.
- **Touch targets:** at 9" and 1280x720 (about 163 pixels per inch) dock buttons are about 13 mm
  and the smallest text is about 3 mm.
- **Reverse camera:** leave it to the firmware. The app must never block it.

## Controlling the radio

`com.tw.service.xt` has calls for next, previous, seek, set channel, and change band, and reports
the tuned channel back. Station names and song text (RDS) are not in that interface. Other projects
read them through `TWUtil`. **Check** both, and whether saved presets can be read or the dash should
keep its own.

## Showing things over CarPlay

Android lets an app draw over others once the owner grants permission, which is how sketch 3 would
work. No report was found of anyone doing this over CarPlay on a TS10, so **test it early**. If it
does not work, the fallbacks are an alert sound, or bringing the dash to the front for serious
alerts only.

The V4 listing advertises split screen but excludes some preinstalled apps. **Check** whether
this unit has it and whether the CarPlay app is allowed, since split screen would allow a permanent metrics strip beside CarPlay.

## Proposed app

- Kotlin and Jetpack Compose, installed over ADB and set as the home app. The stock launcher stays
  installed as the way back.
- One vehicle-data layer with interchangeable sources: sample data, `carinfoservice`, OBD-II, and
  phone-style sensors (GPS). The interface can then be built without the truck.
- **Check** whether the unit has an accelerometer. If not, pitch and roll need a small USB or
  Bluetooth sensor.
