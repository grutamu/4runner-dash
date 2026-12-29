#!/usr/bin/env bash
# Build app/build/4runner-dash.apk with the Android command-line tools and a JDK. No Gradle needed.
# Usage: app/build.sh [ip:port]     with an address, also installs it on that radio
#        FAKE_RADIO=1 app/build.sh  test copy with a pretend radio inside, for test/device/run.sh only
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}"
BT="$SDK/build-tools/36.0.0"; JAR="$SDK/platforms/android-35/android.jar"; KEY="$HOME/.android/debug.keystore"
NAME=4runner-dash; EXTRA=""; if [ "${FAKE_RADIO:-}" = 1 ]; then [ $# = 0 ] || { echo "The test copy is never installed on a radio"; exit 1; }; NAME=4runner-dash-test; EXTRA=test/device/fake; fi
OUT="$PWD/build"; W="$(mktemp -d)"; mkdir -p "$OUT" "$W/assets" "$W/stubs" "$W/classes" "$W/dex"

# The page is the design prototype plus live.css and live.js, so there is one copy of the design.
python3 -I - "$W/assets/index.html" <<'PY'
import re,sys
s=open('../design/prototype/index.html').read()
s,n=re.subn(r'<link rel="stylesheet" href="https://fonts[^>]*>','<link rel="stylesheet" href="live.css">',s); assert n==1
i=s.rindex('</body>'); s=s[:i]+'<script src="live.js"></script><script src="features.js"></script>\n'+s[i:]
open(sys.argv[1],'w').write(s)
PY
cp assets/* "$W/assets/"

[ -f "$KEY" ] || keytool -genkeypair -keystore "$KEY" -storepass android -keypass android -alias androiddebugkey \
  -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
"$BT/aapt2" compile --dir res -o "$W/res.zip"
"$BT/aapt2" link -o "$W/raw.apk" -I "$JAR" --manifest AndroidManifest.xml --java "$W/gen" -A "$W/assets" "$W/res.zip"
javac -nowarn -source 11 -target 11 -Xlint:-options -cp "$JAR" -d "$W/stubs" $(find stubs -name '*.java')
javac -nowarn -source 11 -target 11 -Xlint:-options -Xlint:-deprecation -cp "$JAR:$W/stubs" -d "$W/classes" $(find src "$W/gen" $EXTRA -name '*.java')
"$BT/d8" --release --min-api 29 --lib "$JAR" --classpath "$W/stubs" --output "$W/dex" $(find "$W/classes" -name '*.class')
(cd "$W/dex" && zip -q ../raw.apk classes.dex)
"$BT/zipalign" -f 4 "$W/raw.apk" "$OUT/$NAME.apk"
"$BT/apksigner" sign --ks "$KEY" --ks-pass pass:android --key-pass pass:android build/$NAME.apk
[ -n "$EXTRA" ] || { mkdir -p "$OUT/page"; cp "$W/assets/"* "$OUT/page/"; }   # for test/run.sh
echo "Built app/build/$NAME.apk ($(du -h build/$NAME.apk | cut -f1 | tr -d ' '))"
if [ $# -gt 0 ]; then adb -s "$1" install -r build/$NAME.apk; fi
