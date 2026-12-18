#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
bt=${BT:-$ANDROID_HOME/build-tools/35.0.0}
jar=${ANDROID_JAR:-$ANDROID_HOME/platforms/android-35/android.jar}
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p ../dist "$tmp/classes"
"$bt/aapt2" compile --dir res -o "$tmp/resources.zip"
"$bt/aapt2" link -I "$jar" --manifest AndroidManifest.xml -o "$tmp/base.apk" "$tmp/resources.zip"
javac --release 8 -encoding UTF-8 -cp "$jar" -d "$tmp/classes" Main.java MoveData.java
"$bt/d8" --min-api 26 --lib "$jar" --output "$tmp" "$tmp"/classes/dev/controlwatch/day/*.class
(cd "$tmp"; zip -q base.apk classes.dex)
"$bt/zipalign" -f 4 "$tmp/base.apk" "$tmp/aligned.apk"
key="$HOME/.android/controlwatch-debug.jks"
mkdir -p "$HOME/.android"
if [ ! -f "$key" ]; then
 keytool -genkeypair -alias local -dname CN=ControlWatchDebug -keystore "$key" -storepass android -keypass android -keyalg RSA -validity 3650
fi
"$bt/apksigner" sign --ks "$key" --ks-pass pass:android --out ../dist/ControlWatch.apk "$tmp/aligned.apk"
"$bt/apksigner" verify --verbose ../dist/ControlWatch.apk
