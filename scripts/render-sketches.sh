#!/usr/bin/env bash
# Render every prototype screen to design/sketches/*.png at the head unit's 1920x720.
# Usage: scripts/render-sketches.sh   (set CHROME to your browser binary if it isn't found)
set -euo pipefail
cd "$(dirname "$0")/.."
CHROME="${CHROME:-$(command -v chromium || command -v google-chrome || echo '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome')}"
page="file://$PWD/design/prototype/index.html"
mkdir -p design/sketches

shot() { # name hash width,height
  "$CHROME" --headless=new --disable-gpu --hide-scrollbars --force-device-scale-factor=1 \
    --window-size="$3" --virtual-time-budget=6000 \
    --screenshot="$PWD/design/sketches/$1.png" "$page#$2" >/dev/null 2>&1
  echo "design/sketches/$1.png"
}

shot 1-home-night home 1920,720
shot 1-home-day home-day 1920,720
shot 2-radio-night radio 1920,720
shot 2-radio-day radio-day 1920,720
shot 3-over-carplay-night carplay 1920,720
shot 3-over-carplay-day carplay-day 1920,720
shot 4-truck-night truck 1920,720
shot 4-truck-day truck-day 1920,720
shot 5-data-night data 1920,720
shot 5-data-day data-day 1920,720
shot 6-trail-night trail 1920,720
shot 6-trail-day trail-day 1920,720
shot 1-home-night-1080 home 1920,1080
