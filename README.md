# 4Runner Dash

A Tesla-style home screen for a Toyota 4Runner with a CarTrimHome T10 Android head unit. It controls
the FM/AM radio and shows what the truck is doing. CarPlay keeps doing maps and music.

**Status:** design sketches. There is no Android app yet.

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
An alert and a small readout that stay visible while CarPlay fills the screen. Untested; see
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

## Identify the head unit

Already done for this truck; the results are in [head unit research](docs/head-unit.md#confirmed-by-the-probe).
To run it again, with the MacBook and the head unit on the same network:

```bash
scripts/probe-head-unit.sh <head unit IP>:5555
```

It only reads information, and stops if the connection drops. Results go in `probe-output/`, which git ignores.

## Docs

- [Head unit research](docs/head-unit.md): what the T10 is and how an app can talk to it
- [Vehicle data](docs/vehicle-data.md): OBD-II, adapters, Grafana, and what can be controlled
