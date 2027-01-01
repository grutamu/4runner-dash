#!/usr/bin/env bash
# Test the trip, alert, sunset, grade, upload, OBD adapter, fill-up, drive graph and CarPlay dongle code on this computer. No radio, adapter or truck needed.
set -euo pipefail
cd "$(dirname "$0")/.."
W="$(mktemp -d)"
javac -nowarn -d "$W" src/dev/fourrunner/dash/core/*.java test/logic/*.java
java -cp "$W" LogicTest
java -cp "$W" ObdTest
java -cp "$W" DriveTest
java -cp "$W" DongleTest
