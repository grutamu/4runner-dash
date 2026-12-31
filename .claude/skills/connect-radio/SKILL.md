---
name: connect-radio
description: How to reach the 4Runner's Android radio (head unit) with ADB from any computer, at home or while the truck is out. Use whenever you need the radio's address, or want its logs, a screenshot, a file, settings or a live check in the truck, and when adb says offline, unauthorized, timed out or no route to host.
---

# Connect to the radio

The radio is on the owner's Tailscale network as `4runner`. Use that name everywhere. Do not look for its Wi-Fi address:
it changes between home Wi-Fi and a phone hotspot, and the name works on both.

    adb connect 4runner:5555
    adb -s 4runner:5555 get-state        # must say "device"
    adb -s 4runner:5555 shell uptime </dev/null
    adb disconnect 4runner:5555          # when finished

Always pass `-s 4runner:5555`, since emulators and phones may be attached too. Scripts here that ask for
`<head unit IP>:5555` take `4runner:5555`.

## Rules

- **Read only, unless the user asked for a change.** This is the screen of a real truck and someone may be driving. Do not tap,
  open apps, restart, or change settings without asking first.
- **Do not install the app this way.** Merging ships it; see the `ship-change` skill. Never uninstall it to get past a signature
  error: that erases trips and settings.
- Do not turn off USB debugging, Wi-Fi or Tailscale on the radio. You would cut off your own way in.
- This repo is public. Keep logs, screenshots and anything else copied off the radio out of commits; `probe-output/` is ignored.
- Disconnect when finished. Do not leave a loop reconnecting to a parked truck.

## If it does not connect

Start with `tailscale status` and `tailscale ping -c 3 4runner`.

| What you see | Meaning | What to do |
|---|---|---|
| `4runner` shows offline, or the ping fails | The radio sleeps when the key is off, it has no internet, or it stopped Tailscale | Ask the user to turn the truck on, check its Wi-Fi or hotspot, then open the Tailscale app on the radio. Do not keep retrying |
| `4runner` is not listed, or the name is unknown | This computer is not on the tailnet, or cannot see the radio | Set up this computer, below |
| Ping works, `adb connect` times out | The Tailscale policy blocks this computer | Set up this computer, step 2 |
| Ping works, connection refused | ADB's network port is off | Ask the user; it has to be turned on at the radio |
| `unauthorized` | The radio does not trust this computer's ADB key | Set up this computer, step 3 |

## Set up another computer

Each step needs the owner. Ask; do not work around it.

1. Install `adb` and Tailscale, and sign in to the owner's tailnet.
2. The tailnet blocks what is not listed. The owner's private Tailscale policy repo must allow this computer to reach `4runner` on
   `tcp:5555`. Propose the change there and let the owner merge it.
3. The radio must trust this computer's ADB key. It should ask "Allow USB debugging?", but on 2026-12-30 it never showed that for a
   new computer, although it received the request. What worked was the owner copying `~/.android/adbkey` from a
   trusted computer to `~/.android/4runner-adbkey` on the new one. That is a private key: never print, commit or paste it. Then:

       chmod 600 ~/.android/4runner-adbkey
       export ADB_VENDOR_KEYS="$HOME/.android/4runner-adbkey"    # also add this to the shell profile
       adb kill-server && adb connect 4runner:5555

   `adb` reads that setting only when its server starts, hence `kill-server`.

## Not yet confirmed

Set up on 2026-12-30 and used over a phone hotspot. Tailscale did **not** come back after the radio slept, because the radio
force-stops it ("What the radio does when the key goes off" in `docs/head-unit.md`). Two fixes were made that day, a file on the radio and a
switch in the dash. Neither has been confirmed. After a restart that evening it was not reachable within 3 minutes; the reason is not known.
