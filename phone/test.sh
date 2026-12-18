#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac -encoding UTF-8 -d "$out" MoveData.java tests/MoveDataTest.java
java -ea -cp "$out" dev.controlwatch.day.MoveDataTest
if [[ -z ${ROBO_DIR:-} ]]; then
    echo "UI tests not run. Set ROBO_DIR for Robolectric tests."
    exit 0
fi
platforms="$ROBO_DIR/platforms"
cp="$platforms/android-all-15-robolectric-12650502.jar:$ROBO_DIR/*"
javac -proc:none --release 11 -encoding UTF-8 -d "$out" -cp "$cp" Main.java MoveData.java tests/MainTest.java
java -Drobolectric.usePreinstrumentedJars=false -Drobolectric.offline=true \
    -Drobolectric.dependency.dir="$platforms" -cp "$out:$cp" \
    org.junit.runner.JUnitCore dev.controlwatch.day.MainTest
