#!/usr/bin/env bash
# Test the trip, alert, sunset, grade and upload rules on this computer. No radio needed.
set -euo pipefail
cd "$(dirname "$0")/.."
W="$(mktemp -d)"
javac -nowarn -d "$W" src/dev/fourrunner/dash/core/*.java test/logic/LogicTest.java
java -cp "$W" LogicTest
