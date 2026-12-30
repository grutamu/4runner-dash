#!/usr/bin/env bash
# Copy the radio's CarPlay, Bluetooth and service apps to this computer, to read how they share songs, calls and connections.
# Also saves AutoKit's version and permissions, and which app Android gives the CarPlay dongle to.
# Read-only: changes nothing on the radio. Results go in probe-output/, which git ignores. Do not publish them:
# the apps belong to their makers, and media.txt can contain what you are listening to.
# Usage: scripts/pull-radio-apps.sh <head unit IP>:5555     best run while CarPlay is playing a song
set -u
cd "$(dirname "$0")/.."
[ $# = 1 ] || { echo "Usage: $0 <head unit IP>:5555"; exit 1; }
adb connect "$1" >/dev/null
[ "$(adb -s "$1" get-state 2>/dev/null | tr -d '\r')" = device ] || { echo "Cannot reach $1. Check 'adb devices'."; exit 1; }
out="probe-output/apps-$(date +%Y%m%d-%H%M%S)"; mkdir -p "$out"; failed=0
for p in cn.manstep.phonemirrorBox com.tw.bt com.tw.service.xt; do
  path="$(adb -s "$1" shell "pm path $p" </dev/null | tr -d '\r' | sed -n 's/^package://p' | head -n 1)"
  if [ -n "$path" ] && adb -s "$1" pull "$path" "$out/$p.apk" </dev/null >/dev/null; then echo "ok   $p"; else echo "FAIL $p"; failed=1; fi
done
if adb -s "$1" shell "dumpsys media_session" </dev/null > "$out/media.txt" && [ -s "$out/media.txt" ]; then echo "ok   media sessions"; else echo "FAIL media sessions"; failed=1; fi
save() { if adb -s "$1" shell "$2" </dev/null > "$out/$3" && [ -s "$out/$3" ]; then echo "ok   $3"; else echo "FAIL $3"; failed=1; fi; }
save "$1" "dumpsys package cn.manstep.phonemirrorBox" autokit-package.txt
save "$1" "appops get cn.manstep.phonemirrorBox" autokit-appops.txt
save "$1" "dumpsys activity services cn.manstep.phonemirrorBox" autokit-services.txt
save "$1" "dumpsys usb" usb.txt
echo "Saved to $out"; exit $failed
