# 4Runner Dash

A Tesla-style home screen for a Toyota 4Runner with a CarTrimHome T10 Android head unit. It controls
the FM/AM radio and shows what the truck is doing. CarPlay keeps doing maps and music.

**Status:** version 0.6 runs on the truck's radio as the home screen, installed 2026-12-30; most of what is new since 0.1 is not yet checked in the truck. Version 0.1 showed live range, mpg, battery, GPS speed,
station, volume and an app drawer. Values the radio does not supply show as a dash, never as a sample number.

## Sketches

Drawn at 1280x640, the size the probe reported for this head unit. Every number on these screens is made up. The truck is drawn as
a 2019 4Runner TRD Pro in Voodoo Blue (paint code 8T6). Toyota publishes no screen color for it, so the shade is matched by eye.

### 1. Home
Speed and fuel, engine health, and the radio on one screen, with CarPlay one tap away. The grey band
on each bar is the normal range.
![Home, night](design/sketches/1-home-night.png)

### 2. Radio
Presets, seek, and a scale to drag along.
![Radio, night](design/sketches/2-radio-night.png)

### 3. Over CarPlay
An alert and a small readout that stay visible while CarPlay fills the screen. The alert works on the radio;
the readout is not built yet. See
[head unit research](docs/head-unit.md#showing-things-over-carplay).
![Over CarPlay, night](design/sketches/3-over-carplay-night.png)

### 4. Truck
Tire pressures, service, and quick controls.
![Truck, night](design/sketches/4-truck-night.png)

### 5. Live data
What the logger is recording, with a button to mark a moment worth looking at later.
![Live data, night](design/sketches/5-data-night.png)

### 6. Trail
Pitch and roll, elevation, and drivetrain temperatures.
![Trail, night](design/sketches/6-trail-night.png)

Day versions are in [design/sketches](design/sketches). Versions for the newer ultra-wide T10 are in
[design/sketches/ultra-wide](design/sketches/ultra-wide).

## Try the prototype

Open [design/prototype/index.html](design/prototype/index.html) in a browser. The dock icons switch
screens, and Truck > Night toggles day and night. It scales to the window, so it can also be opened
in a browser on the head unit to check sizes from the driver's seat.

`scripts/render-sketches.sh` re-renders the images.

## The app

```bash
app/build.sh                      # build app/build/4runner-dash.apk
app/build.sh <head unit IP>:5555  # build and install, from the MacBook only
app/test/run.sh                   # check the page in desktop Chrome with captured truck messages
```

It is a small Java app showing the prototype page full screen. `app/assets/live.js` connects the page to the
truck, so a design change in `design/prototype` reaches the app on the next build. It needs a JDK and the Android
command-line tools, but no Gradle. Only two parts may use the network: the updater, which reads this project's GitHub
releases, and the optional Grafana uploader, which starts switched off.

### Releases and updates

GitHub builds the app. Work goes on a branch and into a pull request, which is built and tested. Merging it to `main` publishes a
[release](https://github.com/grutamu/4runner-dash/releases/latest), and the dash downloads it and
[asks to install it](docs/features.md#automatic-updates). Any computer can do this, because GitHub holds the signing key.

Android only updates an app signed with the same key. That key is `~/.android/debug.keystore` on the MacBook. GitHub will not show
its copy again, so **keep a backup**: without it, updating means uninstalling, which erases trips and settings.

The wrench icon opens a test page with every message from the truck and radio. Changes are also saved on the
radio in `Android/data/dev.fourrunner.dash/files/log`, without location.

To go back to the old home screen, open **Car Launcher** from the app drawer, or uninstall 4Runner Dash.

## Identify the head unit

Already done for this truck; the results are in [head unit research](docs/head-unit.md#confirmed-by-the-probe).
To run it again, with the MacBook and the head unit on the same network:

```bash
scripts/probe-head-unit.sh <head unit IP>:5555
```

It only reads information, and stops if the connection drops. Results go in `probe-output/`, which git ignores.

## Docs

- [Head unit research](docs/head-unit.md): what the T10 is and how an app can talk to it
- [Version 0.4](docs/features.md#version-04): CarPlay at start-up, quick controls, now playing, phone, and how to test them
- [Now playing](docs/features.md#home-shows-what-is-playing): Home shows the radio only while it plays
- [Version 0.6](docs/features.md#version-06-alerts-codes-tires-fill-ups-and-drive-graphs): heat and tire alerts, engine codes, automatic fill-ups, drive graphs
- [Version 0.5](docs/features.md#version-05-truck-data-adapter): engine and transmission readings from a Bluetooth OBD-II adapter
- [Optional features](docs/features.md): what each switch does and what still needs checking in the truck
- [CAN and radio messages](docs/can-and-radio.md): what this truck really sends, and what it does not
- [Vehicle data](docs/vehicle-data.md): OBD-II, adapters, Grafana, and what can be controlled
