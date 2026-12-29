#!/usr/bin/env bash
# Identify the head unit over ADB. Read-only: changes nothing on the device.
# Usage: scripts/probe-head-unit.sh [ip:port]
# Works with the bash 3.2 that ships with macOS.
set -u
cd "$(dirname "$0")/.."

command -v adb >/dev/null || { echo "adb not found. On a Mac: brew install android-platform-tools"; exit 1; }
if [ $# -gt 0 ]; then adb connect "$1"; ADB="adb -s $1"; else ADB="adb"; fi
if [ "$($ADB get-state 2>/dev/null | tr -d '\r')" != "device" ]; then
  echo "No single authorized device. Check 'adb devices', or pass the address: $0 192.168.x.x:5555"; exit 1
fi

out="probe-output/$(date +%Y%m%d-%H%M%S)"
mkdir -p "$out"
# Each device command gets 30 seconds, so a dropped connection cannot hang the script.
limit() { perl -e 'alarm shift; exec @ARGV or exit 127' 30 "$@"; }
sh_() { limit $ADB shell "$1" </dev/null 2>&1 | tr -d '\r'; }
# Without this, a dropped connection would look like "not found" in the results.
require_link() {
  if [ "$(sh_ 'echo link-ok')" != "link-ok" ]; then
    echo "Lost the connection to the head unit $1. Results in $out are incomplete; ignore them and run again."; exit 2
  fi
}
require_link "before starting"

{
  echo "== Build";      for p in ro.product.model ro.product.device ro.board.platform ro.build.version.release ro.build.version.sdk ro.build.display.id ro.build.tags; do echo "$p = $(sh_ "getprop $p")"; done
  echo; echo "== Screen"; sh_ "wm size; wm density"
  echo; echo "== Memory and storage"; sh_ "head -n 2 /proc/meminfo; df -h /data"
  echo; echo "== USB host support"; sh_ "pm list features" | grep -i usb
  echo; echo "== Current home app"; sh_ "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME"
} > "$out/summary.txt" &
# These do not depend on each other, so they run together.
sh_ "pm list packages -f" | sort > "$out/packages.txt" &
sh_ "dumpsys sensorservice" | head -n 80 > "$out/sensors.txt" &
sh_ "dumpsys usb" > "$out/usb.txt" &
limit $ADB exec-out screencap -p </dev/null > "$out/screen.png" 2>/dev/null &
wait
for p in com.tw.carinfoservice com.tw.service.xt com.tw.service com.tw.core; do
  if grep -q "=$p\$" "$out/packages.txt"; then sh_ "dumpsys package $p" > "$out/$p.txt"; fi
done

require_link "partway through"
if ! grep -q '^package:' "$out/packages.txt" || grep -qE '^(error:|adb:)' "$out"/*.txt; then
  echo "Some commands failed. Results in $out are incomplete; ignore them and run again."; exit 2
fi

{
  echo; echo "== Firmware family"
  if grep -q '=com\.tw\.' "$out/packages.txt"; then echo "Topway (com.tw.*)"; fi
  if grep -q '=com\.syu\.' "$out/packages.txt"; then echo "FYT (com.syu.*)"; fi
  if grep -q '=com\.tw\.carinfoservice$' "$out/packages.txt"; then echo "carinfoservice: present"; else echo "carinfoservice: not found"; fi
  echo; echo "== Likely CarPlay apps"; grep -iE 'link|autokit|manstep|carplay|zjinnova|suding|stubapp' "$out/packages.txt" | sed 's/^package://'
  echo; echo "== Motion sensors"; grep -iE 'accelerometer|gyroscope' "$out/sensors.txt" | head -n 5
} >> "$out/summary.txt"

cat "$out/summary.txt"
echo; echo "Saved to $out"
