# Vehicle data

Researched 2026-12-29. Nothing here has been tried on the truck.

## How OBD-II works

Every 4Runner this radio fits has an OBD-II port under the dash. A small adapter plugs into it. The
app asks a question ("engine speed?"), the truck's computer answers, and the app repeats that many
times a second. Reading is what a repair shop's scan tool does.

Some answers are standard on every car. Others are Toyota-specific, and the
[OBDb 4Runner project](https://github.com/OBDb/Toyota-4Runner) has worked many of those out.

## What can be read

| Signal | Source | Confidence |
|---|---|---|
| Speed, RPM, coolant, throttle, engine load, intake air, fuel trims | Standard OBD-II | High |
| Fault codes and check-engine status | Standard OBD-II | High |
| Transmission temp, pan and converter | Toyota request `2182` to `7E0` | High, widely used by owners |
| Current gear, converter lock-up | Toyota `2185` to `7E0` | Good |
| Odometer | Toyota `2128` to `7E0` | Good |
| Fuel in gallons | Toyota `2129` to `7C0` | Good |
| Yaw, lateral and forward g, steering angle | Toyota `2147` to `7B0` | Good |
| Parking brake | Toyota `211F` to `7B0` | Good |
| Tire pressures | Toyota `2115` to `750`, then `221005` | Needs testing |
| Location, altitude, heading | Head unit GPS | High |

"Good" means OBDb lists the request for 2019 and does not flag it for debugging that year. Tire
request `2130` is not listed for 2019. The tire sensors report by number, so which number is which
wheel has to be worked out by changing one tire's pressure.

Request data comes from OBDb under CC BY-SA 4.0. If the
app ships its signal file, it needs attribution and any changes to that file shared alike.

## Getting the data: two routes

1. **The T10's own CAN box, free.** It is already wired in and may supply some values through
   `com.tw.carinfoservice`. Test this first.
2. **An OBD-II adapter.** Far more signals, and it does not depend on what the T10 decodes.

### Which adapter

| Adapter | Connection | For | Against |
|---|---|---|---|
| **OBDLink EX** (suggested) | USB | No pairing; leaves the radio's Bluetooth for the phone; reported working on an Android head unit | Cable to hide; standby draw needs checking |
| OBDLink MX+ | Bluetooth | No cable; about 2 mA asleep; $139.95 when checked | May conflict with the phone on this radio |
| Generic ELM327 | Bluetooth or Wi-Fi | Cheap | Clones are unreliable; Wi-Fi ones take over the radio's Wi-Fi |

USB is suggested because TS10 owners report the radio dropping the phone to connect a Bluetooth OBD
adapter ([XDA thread](https://forum.xda-developers.com/t/new-ts10-uis7862-6gb-ram-128gb-head-unit-q-as.4227947/page-212)).
That is a few posts, not proof. The one head-unit report for the EX did not name the radio
([source](https://www.powerstroke.org/threads/torque-pro-reading-speeds.1402623/)).

**The probe confirmed USB host support, and that the CarPlay dongle uses one port.** The T10 comes with
two USB leads. Before buying, check that the second is free and see what `carinfoservice` supplies.

**OBDLink EX, checked 2026-12-29:** $69.95 on [obdlink.com](https://www.obdlink.com/products/obdlink-ex/), rated 6.5 mA
awake and under 1 mA asleep. Whether it sleeps while the radio stays on is unknown, so measure it.

[Known fault](https://www.obdlink.com/support/ex/obdlink-ex-can-error-7-2-1): some revision 2.7.1 units made after June 2026
lose contact with the car when USB voltage is above 5.10 V. OBDLink says it affects under 0.5% of users, and has paused
production. Ask OBDLink which revision ships, buy from a seller with easy returns, and measure the radio's USB voltage.

## Getting it to Grafana

```
truck -> app -> database on the head unit -> (home Wi-Fi) -> VictoriaMetrics -> Grafana
```

- The app stores every reading locally with its own timestamp, so tunnels and trails lose nothing.
- When the truck reaches home Wi-Fi it uploads the backlog, then clears what was accepted.
- **Add VictoriaMetrics.** The existing Grafana has Prometheus and Loki. Prometheus rejects old
  samples by default, and a drive uploaded hours later is all old samples. VictoriaMetrics accepts
  them, and Grafana reads it through its normal Prometheus data source. Set its retention period,
  which defaults to about a month, to several years.
- Keep raw drives as files too, so they can be reprocessed when a better question comes up.

Starting rates: speed, RPM and throttle several times a second; temperatures every few seconds;
tires, fuel and odometer about once a minute. The adapter's real throughput sets the ceiling.

**Location history shows where you live and when you are away.** Keep it on the home network, out of
this repository, and make recording it a separate switch.

### Questions the data could answer

- Does the transmission run hot when towing, climbing, or on sand? Would a cooler help?
- Is the battery or alternator fading? Track resting and cranking voltage over months.
- Is a tire leaking slowly, once temperature is accounted for?
- What did bigger tires or a roof rack do to fuel economy?
- What was happening in the 30 seconds before that noise? Use "Mark this moment".

## What can be controlled

| | Examples | Verdict |
|---|---|---|
| **The radio itself** | Volume, brightness, screen off, radio, media, calls | Yes, through Topway's services |
| **Added accessories** | Light bar, rock lights, compressor, fridge | Yes, and the best place to start. Use a fused relay or switch panel the app can talk to; it never touches the truck's computers |
| **Stored settings** | Auto-lock behavior, key-fob beep volume | Already done by the Carista app, so not worth rebuilding |
| **Clearing fault codes** | Turn off check-engine after a repair | Possible. Also resets emissions readiness, so it needs a confirmation |
| **Locks, hazards, possibly windows** | Lock from the screen | Plausible. Toyota's service tool can command [locks](https://www.to4runner.net/data_list_active_test-1665.html) and hazards, but no published command for this truck was found. Research project, parked only |
| **Climate** | Set temperature | Not planned. Physical knobs, and no known route |
| **Throttle, brakes, steering, transmission, airbags** | | **No.** A bug could cause a crash |

Rules for the app:

1. Version 1 only reads. The OBD code has an allow-list of read requests and no way to send others.
2. Any later control feature is a separate module, off by default, and works only in Park.
3. If the adapter causes a warning light or odd behavior, unplug it. The dash must work without it.
4. One app uses the adapter at a time. Close Torque or similar first.

## Order of work

1. Done: see [what the truck and radio send](can-and-radio.md). RPM, coolant and transmission temperature are not
   among it while parked, so they need the adapter below. Check once more on a drive.
2. Choose and buy an adapter.
3. Log one drive to a file, and compare it with the gauges.
4. Add home upload and a first Grafana dashboard.
5. Consider accessories. Consider locks last.
