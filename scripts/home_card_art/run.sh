#!/usr/bin/env bash
set -euo pipefail
tools="$ANDROID_HOME/build-tools/35.0.0"
platform="$ANDROID_HOME/platforms/android-35/android.jar"
source=scripts/home_card_art
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir -p "$tmp/classes" "$tmp/dex"
javac --release 8 -cp "$platform" -d "$tmp/classes" "$source/Probe.java"
jar cf "$tmp/probe.jar" -C "$tmp/classes" .
"$tools/d8" --min-api 28 --lib "$platform" --output "$tmp/dex" "$tmp/probe.jar"
"$tools/aapt" package -f -M "$source/AndroidManifest.xml" -I "$platform" -F "$tmp/probe-unsigned.apk"
(cd "$tmp/dex" && zip -q "$tmp/probe-unsigned.apk" classes.dex)
"$tools/zipalign" -f 4 "$tmp/probe-unsigned.apk" "$tmp/probe-aligned.apk"
"$tools/apksigner" sign --ks signing/checkpoint145-debug.keystore --ks-key-alias "$KEY_ALIAS" \
  --ks-pass env:KEYSTORE_PASSWORD --key-pass env:KEY_PASSWORD --out "$tmp/probe.apk" "$tmp/probe-aligned.apk"
adb install "$tmp/probe.apk"
timeout 120 adb shell am instrument -w -r cpdl.homecardprobe/.Probe | tr -d '\r' | tee "$tmp/result.txt"
grep -Fx 'INSTRUMENTATION_RESULT: home_card=CP_HOME_CARD_INFLATE_DRAW_PASS' "$tmp/result.txt"
grep -Fx 'INSTRUMENTATION_CODE: -1' "$tmp/result.txt"
adb uninstall cpdl.homecardprobe
