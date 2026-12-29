#!/usr/bin/env bash
# Render every prototype screen at 1280x640 (this head unit) into design/sketches.
# Usage: scripts/render-sketches.sh          this head unit
#        scripts/render-sketches.sh ultra    1920x720 (T10 V2.1) into design/sketches/ultra-wide
# Set CHROME to your browser binary if it isn't found.
set -euo pipefail
cd "$(dirname "$0")/.."
CHROME="${CHROME:-$(command -v chromium || command -v google-chrome || echo '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome')}"
page="file://$PWD/design/prototype/index.html"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
mkdir -p design/sketches/ultra-wide

shot() { # name hash width,height; each browser needs its own profile to run alongside the others
  "$CHROME" --headless=new --disable-gpu --hide-scrollbars --force-device-scale-factor=1 \
    --user-data-dir="$tmp/$2" --window-size="$3" --virtual-time-budget=6000 \
    --screenshot="$PWD/design/sketches/$1.png" "$page#$2" >/dev/null 2>&1
  echo "design/sketches/$1.png"
}
batch() { # folder theme suffix size; renders the six screens together
  local pids=() p s
  for s in 1-home:home 2-radio:radio 3-over-carplay:carplay 4-truck:truck 5-data:data 6-trail:trail; do
    shot "$1${s%%:*}-$2" "${s##*:}$3" "$4" & pids+=($!)
  done
  for p in "${pids[@]}"; do wait "$p"; done
}

if [ "${1:-}" = ultra ]; then batch ultra-wide/ night "" 1920,720
else batch "" night "" 1280,640; batch "" day -day 1280,640; fi
