#!/usr/bin/env bash
# Run the app's page in desktop Chrome against mock.js: screenshots plus button checks. Usage: app/test/run.sh [out-dir]
set -euo pipefail
cd "$(dirname "$0")/.."
CHROME="${CHROME:-/Applications/Google Chrome.app/Contents/MacOS/Google Chrome}"; out="${1:-build/shots}"; mkdir -p "$out"; out="$(cd "$out" && pwd)"
tmp="$(mktemp -d)"; page="$tmp/page"; mkdir "$page"; cp build/page/* test/mock.js test/checks.js "$page/"
sed 's#<script src="live.js"></script><script src="features.js"></script>#<script src="mock.js"></script><script src="live.js"></script><script src="features.js"></script><script src="checks.js"></script>#' build/page/index.html > "$page/index.html"
run() { "$CHROME" --headless=new --disable-gpu --hide-scrollbars --force-device-scale-factor=1 --window-size=1280,640 --user-data-dir="$tmp/$1" --virtual-time-budget="${VT:-4000}" "${@:3}" "file://$page/index.html$2" 2>/dev/null; }
pids=(); for s in home radio apps test truck trail data trips service settings; do run $s "#$s" --screenshot="$out/$s.png" >/dev/null & pids+=($!); done
run quiet '?quiet#home' --screenshot="$out/quiet.png" >/dev/null & pids+=($!)
run crash '?crash#home' --screenshot="$out/crash.png" >/dev/null & pids+=($!)
run song '?song#home' --screenshot="$out/song.png" >/dev/null & pids+=($!)
run noaccess '?noaccess#home' --screenshot="$out/noaccess.png" >/dev/null & pids+=($!)
run tuner '?tuner#home' --screenshot="$out/tuner.png" >/dev/null & pids+=($!)
run phone '?calling#phone' --screenshot="$out/phone.png" >/dev/null & pids+=($!)
run update '?update#home' --screenshot="$out/update.png" >/dev/null & pids+=($!)
run controls '?controls#home' --screenshot="$out/controls.png" >/dev/null & pids+=($!)
for s in home data trail truck settings test service; do run obd-$s "?obd#$s" --screenshot="$out/obd-$s.png" >/dev/null & pids+=($!); done
run graph '?obd&graph#trips' --screenshot="$out/graph.png" >/dev/null & pids+=($!)
run fills '?obd&fills#trips' --screenshot="$out/fills.png" >/dev/null & pids+=($!)
run pairing '?obd&pairing#settings' --screenshot="$out/pairing.png" >/dev/null & pids+=($!)
run dongle '?dongle#settings' --screenshot="$out/dongle.png" >/dev/null & pids+=($!)
run path '?path#trail' --screenshot="$out/path.png" >/dev/null & pids+=($!)
VT=90000 run checks '?check#home' --dump-dom > "$tmp/dom" & pids+=($!)
for p in "${pids[@]}"; do wait "$p"; done
sed -n '/<pre id="checks">/,/<.pre>/p' "$tmp/dom" | sed 's/.*<pre id="checks">//; s/<.pre>.*//'
grep -q 'ALL PASSED' "$tmp/dom"
