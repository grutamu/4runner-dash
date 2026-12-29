#!/usr/bin/env bash
# Run the real app on an emulator with a pretend radio, and check the parts a browser cannot.
# Usage: app/test/device/run.sh <emulator serial, such as emulator-5580> [out-dir]
# Refuses anything that is not an emulator: it installs a pretend CarPlay and wipes this app's data.
set -uo pipefail
cd "$(dirname "$0")/../.."
E="${1:?emulator serial}"; OUT="${2:-build/device}"; mkdir -p "$OUT"
case "$E" in emulator-*) ;; *) echo "Only for an emulator"; exit 1;; esac
[ "$(adb -s "$E" shell "getprop ro.kernel.qemu; getprop ro.boot.qemu" | tr -dc 1 | cut -c1)" = 1 ] || { echo "$E is not an emulator"; exit 1; }
a() { adb -s "$E" "$@" </dev/null; }
sh_() { a shell "$1" | tr -d '\r'; }
APP=dev.fourrunner.dash; DATA=/data/data/$APP; failed=0
ok() { if [ "$2" = 1 ]; then echo "ok   $1"; else echo "FAIL $1"; failed=1; fi; }
has() { case "$1" in *"$2"*) echo 1;; *) echo 0;; esac; }
overlays() { sh_ "dumpsys window windows" | grep -A3 "Window #.*$APP" | grep -c 'APPLICATION_OVERLAY\|ty=APPLICATION_OVERLAY'; }
radio() { # range in hex, second byte of 0x24, reverse
  printf '501 21 7 00 00 00 05 00 %s 01\n501 22 3 01 00 C8\n501 23 d 01 00 A0 00 9B 00 A7 00 A2 00 A3 00 87\n501 24 2 00 %s\n401 0 0 10 F8 24 FE 09 41 42 43 20 20 20 20 20\n9f1c %s 0\n' "$1" "$2" "$3" > "$OUT/tw.txt"
  a push "$OUT/tw.txt" /data/local/tmp/tw.txt >/dev/null; sh_ "chmod 644 /data/local/tmp/tw.txt"; }
shot() { a exec-out screencap -p > "$OUT/$1.png"; }

BT="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"; JAR="$BT/platforms/android-35/android.jar"; BT="$BT/build-tools/36.0.0"
"$BT/aapt2" link -o "$OUT/cp-raw.apk" -I "$JAR" --manifest test/device/carplay/AndroidManifest.xml
"$BT/zipalign" -f 4 "$OUT/cp-raw.apk" "$OUT/carplay.apk"
"$BT/apksigner" sign --ks ~/.android/debug.keystore --ks-pass pass:android "$OUT/carplay.apk"
FAKE_RADIO=1 ./build.sh 2>&1 | grep Built

a root >/dev/null; sleep 2; a wait-for-device; sh_ "setenforce 0; wm size 1280x640; wm density 160" >/dev/null
a uninstall $APP >/dev/null 2>&1
a install -r build/4runner-dash-test.apk | tail -1; a install -r "$OUT/carplay.apk" | tail -1
radio 7B 03 0
sh_ "pm grant $APP android.permission.ACCESS_FINE_LOCATION; appops set $APP SYSTEM_ALERT_WINDOW allow; logcat -c; am start -W -n $APP/.MainActivity" | grep Status
sleep 6; shot 1-home
sh_ "am force-stop $APP"
python3 -I - > "$OUT/dash.xml" <<PY
p={'readout':'1','upload':'1','uploadUrl':'http://10.0.2.2:8429','odo':'1000','oilAt':'500','path':'0','autoNight':'0'}
print("<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map>"+''.join('<string name="%s">%s</string>'%i for i in p.items())+'</map>')
PY
a push "$OUT/dash.xml" /data/local/tmp/dash.xml >/dev/null
sh_ "mkdir -p $DATA/shared_prefs; cp /data/local/tmp/dash.xml $DATA/shared_prefs/dash.xml; chown -R \$(stat -c %u:%g $DATA) $DATA/shared_prefs; chmod 771 $DATA/shared_prefs; chmod 660 $DATA/shared_prefs/dash.xml"

# A pretend VictoriaMetrics that keeps what it is sent.
python3 -I - "$OUT/received.txt" <<'PY' &
import sys, http.server
open(sys.argv[1], 'w').close()
class H(http.server.BaseHTTPRequestHandler):
    def do_POST(self):
        b = self.rfile.read(int(self.headers.get('Content-Length') or 0)); open(sys.argv[1], 'ab').write((self.path + '\n').encode() + b)
        self.send_response(204); self.end_headers()
    def log_message(self, *a): pass
s = http.server.HTTPServer(('127.0.0.1', 8429), H); s.timeout = 1
import time
end = time.time() + 150
while time.time() < end: s.handle_request()
PY
server=$!

sh_ "am start -W -n $APP/.MainActivity" >/dev/null; sleep 4
ok "no readout while the dash is showing" "$([ "$(overlays)" = 0 ] && echo 1 || echo 0)"
sh_ "input tap 1092 494"; sleep 3
ok "CarPlay opened" "$(has "$(sh_ 'dumpsys activity activities | grep -E "ResumedActivity"')" manstep)"
ok "readout shows over CarPlay" "$([ "$(overlays)" -ge 1 ] && echo 1 || echo 0)"; shot 2-readout
radio 7B 03 1; sleep 1.5
ok "readout gone in reverse" "$([ "$(overlays)" = 0 ] && echo 1 || echo 0)"; shot 3-reverse
radio 14 03 1; sleep 13
ok "low range alert waits while in reverse" "$([ "$(overlays)" = 0 ] && echo 1 || echo 0)"
radio 14 03 0; sleep 2.5
ok "alert and readout return after reverse" "$([ "$(overlays)" -ge 2 ] && echo 1 || echo 0)"; shot 4-alert

# Drive north at about 22 m/s for 24 s, with CarPlay in front the whole time.
la=10.0; for i in $(seq 1 24); do la=$(python3 -c "print(10.0+$i*22/111195)"); a emu geo fix -140.0 "$la" $((100 + i)) 8 43 >/dev/null; sleep 0.9; done
sleep 11
t="$(sh_ "cat $DATA/files/open-trip.json")"; echo "     trip: $t"
m=$(echo "$t" | python3 -c "import sys,json; print(int(json.load(sys.stdin)['m']))" 2>/dev/null || echo 0)
ok "trip recorded behind CarPlay (${m} m of about 520)" "$([ "$m" -gt 330 ] && [ "$m" -lt 620 ] && echo 1 || echo 0)"
ok "no location saved while that switch is off" "$([ -z "$(sh_ "ls $DATA/files | grep path.csv")" ] && echo 1 || echo 0)"
odo=$(sh_ "grep -o 'name=\"odo\">[0-9.]*' $DATA/shared_prefs/dash.xml" | grep -oE '[0-9.]+$'); ok "mileage went up ($odo)" "$(python3 -c "print(1 if 1000.18 < float('${odo:-0}') < 1000.42 else 0)")"

sh_ "am force-stop $APP; am start -W -n $APP/.MainActivity" >/dev/null; sleep 13
m2=$(sh_ "cat $DATA/files/open-trip.json" | python3 -c "import sys,json; print(int(json.load(sys.stdin)['m']))" 2>/dev/null || echo 0)
ok "trip survives losing power" "$([ "$m2" -ge "$m" ] && [ "$m2" -gt 0 ] && echo 1 || echo 0)"
sh_ "input tap 818 594"; sleep 2; shot 5-settings
for i in $(seq 1 45); do [ -s "$OUT/received.txt" ] && break; sleep 1; done
r="$(cat "$OUT/received.txt")"
ok "drive data uploaded in the right format" "$([ "$(has "$r" '/api/v1/import/prometheus')" = 1 ] && [ "$(has "$r" 'truck_speed_mph{truck="4runner"}')" = 1 ] && echo 1 || echo 0)"
ok "no location in the upload" "$(echo "$r" | grep -qiE 'lat|lon|140\.0' && echo 0 || echo 1)"
c="$(sh_ "logcat -d | grep -E 'FATAL EXCEPTION|E Dash|dash failed'" | head -5)"; ok "no crashes ${c:+: $c}" "$([ -z "$c" ] && echo 1 || echo 0)"
kill $server 2>/dev/null
[ $failed = 0 ] && echo "ALL PASSED" || echo "SOME FAILED"
exit $failed
