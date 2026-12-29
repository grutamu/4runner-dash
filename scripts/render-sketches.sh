#!/usr/bin/env bash
# Render every prototype screen: 1280x720 (original T10) into design/sketches, and
# 1920x720 (T10 V2.1) into design/sketches/ultra-wide.
# Usage: scripts/render-sketches.sh   (set CHROME to your browser binary if it isn't found)
set -euo pipefail
cd "$(dirname "$0")/.."
CHROME="${CHROME:-$(command -v chromium || command -v google-chrome || echo '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome')}"
page="file://$PWD/design/prototype/index.html"
mkdir -p design/sketches/ultra-wide

shot() { # name hash width,height
  "$CHROME" --headless=new --disable-gpu --hide-scrollbars --force-device-scale-factor=1 \
    --window-size="$3" --virtual-time-budget=6000 \
    --screenshot="$PWD/design/sketches/$1.png" "$page#$2" >/dev/null 2>&1
  echo "design/sketches/$1.png"
}

shot 1-home-night home 1280,720
shot 1-home-day home-day 1280,720
shot ultra-wide/1-home-night home 1920,720
shot 2-radio-night radio 1280,720
shot 2-radio-day radio-day 1280,720
shot ultra-wide/2-radio-night radio 1920,720
shot 3-over-carplay-night carplay 1280,720
shot 3-over-carplay-day carplay-day 1280,720
shot ultra-wide/3-over-carplay-night carplay 1920,720
shot 4-truck-night truck 1280,720
shot 4-truck-day truck-day 1280,720
shot ultra-wide/4-truck-night truck 1920,720
shot 5-data-night data 1280,720
shot 5-data-day data-day 1280,720
shot ultra-wide/5-data-night data 1920,720
shot 6-trail-night trail 1280,720
shot 6-trail-day trail-day 1280,720
shot ultra-wide/6-trail-night trail 1920,720
