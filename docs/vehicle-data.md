# Vehicle data

Researched 2026-12-29 and 2026-12-30. Nothing here has been tried on the truck. The app can use an adapter from
[version 0.5](features.md#version-05-truck-data-adapter).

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
| Current gear, converter lock-up | Toyota `2185` to `7E0` | Good, but it says 1 in Park |
| Shifter in P, R, N or D | Toyota `2125` to `7E0` | Likely. The same bits in every recording from 2013 to 2023; none is from a 2019 |
| Odometer | Toyota `2128` to `7E0` | Good |
| Fuel in gallons | Toyota `2129` to `7C0` | Good |
| Yaw, lateral and forward g, steering angle | Toyota `2147` to `7B0` | Good |
| Parking brake | Toyota `211F` to `7B0` | Good |
| Tire pressures, by wheel | Toyota `2130` to `750`, extra address byte `2A` | Likely. Works on 2018 and 2020; no proper try on a 2019 is recorded |
| Location, altitude, heading | Head unit GPS | High |

"Good" means OBDb lists the request for 2019 and does not flag it for debugging that year. For transmission temperature, gear,
odometer and fuel it also has replies recorded from real 2019 trucks, which the app's tests use.

Tires: these notes used to suggest `2115` or `221005`, but the 2018 and 2020 trucks refuse both and answer `2130`. The 2019
attempts on record were sent without the extra address byte, so they prove nothing. The adapter must be an OBDLink.

Request data comes from OBDb under CC BY-SA 4.0. The app does not ship its signal file, but its Toyota requests come from
it and are credited in `Obd.java`. OBDb asks
people who build on its data to register by email, and to write before releasing a product; see its README.

## Getting the data: two routes

1. **The T10's own CAN box, free.** It is already wired in and may supply some values through
   `com.tw.carinfoservice`. Test this first.
2. **An OBD-II adapter.** Far more signals, and it does not depend on what the T10 decodes.

### Which adapter: OBDLink MX+, over Bluetooth

Chosen 2026-12-30, because running a USB cable from the port to the radio is a pain. **Not yet tried on this radio.**

| Adapter | Connection | For | Against |
|---|---|---|---|
| **OBDLink MX+** (chosen) | Bluetooth 3.0 | No cable; 2 mA asleep, 62 mA awake; 180-day returns; $139.95 on [obdlink.com](https://www.obdlink.com/products/obdlink-mxp/) | One owner had [dropouts on a phone](https://www.4runners.com/threads/obd2-scanner-users.30055/) for 18 months |
| vLinker MC+ | Bluetooth 3.0 and 4.0 | Roughly $50-70; [liked on another Android radio](https://www.e46fanatics.com/threads/obd-ii-torque-connection.1311817/) | No TS10 reports. Get the BT3.0/BLE4.0 version; the dash cannot use Bluetooth LE |
| OBDLink EX | USB | No pairing at all; $69.95 | The cable. The dash has no USB support. [Known fault](https://www.obdlink.com/support/ex/obdlink-ex-can-error-7-2-1) in some made after June 2026 |
| OBDLink LX, CX | Bluetooth, Bluetooth LE | | LX: a TS10 owner [could not pair it](https://xdaforums.com/t/new-topway-ts10-uis7862-6gb-ram-128gb-head-unit-q-as.4227947/page-207). CX: LE only |
| Generic ELM327 | Bluetooth or Wi-Fi | Cheap | Clones are unreliable; Wi-Fi ones take over the radio's Wi-Fi |

**Closest match found:** Trail4Runner shows an MX+ feeding gauges on a [T9 from Car Trim Home](https://trail4runner.com/2020/01/28/obdlink-mx-bluetooth-obd2-scanner/)
in a 5th gen 4Runner. That is the same store as this T10, but an older radio.

**Will it fight with the phone?** These notes used to favor USB because a TS10 owner had to
[drop the phone](https://forum.xda-developers.com/t/new-ts10-uis7862-6gb-ram-128gb-head-unit-q-as.4227947/page-212) to connect an adapter. Two things weaken that:

- TS10 radios seem to have two Bluetooth radios: "CarKit_blink" for phones, and Android's own, sometimes shown as "topway",
  [for things like OBD adapters](https://forum.xda-developers.com/t/new-ts10-uis7862-6gb-ram-128gb-head-unit-q-as.4227947/page-117). The dash uses Android's own.
- Wireless CarPlay pairs with the dongle, so it probably uses neither. A guest's phone on regular Bluetooth is the case to test.

XDA could not be opened directly, so its posts were read as search excerpts. Leave the Bluetooth chip setting in the factory menu
alone: owners report losing Bluetooth or call sound after changing it.

**Free test before buying:** with CarPlay running, pair a speaker or old phone in Android's own Bluetooth settings. CarPlay
must stay connected. Repeat with a second phone on the radio's regular Bluetooth. If that menu is missing or will not pair, use USB.

### Battery drain

Asleep, the MX+ uses about 1.5 Ah a month. Stuck awake it would use that every day, and could flatten a battery in 2 to 3 weeks.
An adapter only sleeps once nobody talks to it, so the dash:

- connects only while the CAN box says the ignition is on, and hangs up within about 10 seconds of that stopping;
- treats not knowing as off;
- reads the adapter's sleep setting on every connection, and says so in Settings if it is not set to sleep. It never changes it.
  OBDLink's [manual](https://www.scantool.net/scantool/downloads/682/obdlink_frpm_f.pdf) (section 15.2.2) says the idle timer is off by default on the chip.
  The MX+ is reported to ship with 10 minutes, so check.

After the first drive, wait 20 minutes with the truck off. A quick blink every 3 seconds
[means asleep](https://support.obdlink.com/support/solutions/articles/43000722033-understand-obdlink-bluetooth-adapter-leds). Unplug it if the truck will sit for more than a couple of weeks.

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
| **Clearing fault codes** | Turn off check-engine after a repair | Possible, not built. The app only reads codes. Also resets emissions readiness, so it needs a confirmation |
| **Locks, hazards, possibly windows** | Lock from the screen | Plausible. Toyota's service tool can command [locks](https://www.to4runner.net/data_list_active_test-1665.html) and hazards, but no published command for this truck was found. Research project, parked only |
| **Climate** | Set temperature | Not planned. Physical knobs, and no known route |
| **Throttle, brakes, steering, transmission, airbags** | | **No.** A bug could cause a crash |

Rules for the app:

1. The app only reads. `Obd.java` has a list of the commands it may send, and refuses any other.
2. Any later control feature is a separate module, off by default, and works only in Park.
3. If the adapter causes a warning light or odd behavior, unplug it. The dash must work without it.
4. One app uses the adapter at a time. Close Torque or similar first.

## Order of work

1. Done: see [what the truck and radio send](can-and-radio.md). RPM, coolant and transmission temperature are not
   among it while parked, so they need the adapter below. Check once more on a drive.
2. Done: the OBDLink MX+ is chosen and the app supports it. Do the free test above, then buy it.
3. Log one drive (the app does this by itself), and compare it with the gauges.
4. Add home upload and a first Grafana dashboard.
5. Consider accessories. Consider locks last.
