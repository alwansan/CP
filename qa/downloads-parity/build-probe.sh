#!/usr/bin/env bash
set -euo pipefail
P=qa/downloads-parity
OUT="$RUNNER_TEMP/cp-downloads-parity"
BT="$ANDROID_HOME/build-tools/35.0.0"
SDK="$ANDROID_HOME/platforms/android-35/android.jar"
ORIG=pinned/patches/native-compose-active-startup
APK=candidate/Cinemana-Pro-Native-Compose-Candidate.apk
test "$(git -C pinned rev-parse HEAD)" = 6d6511c22b6e80be6c26e6a05d6cef265d5cbcff
mkdir -p "$OUT"/{src,classes,dex,manifest,assets} evidence
python3 "$P/derive_probe.py" "$ORIG/GateInstrumentation.java" "$P/ParityMethods.inc" "$OUT/src/GateInstrumentation.java"
javac -encoding UTF-8 -source 8 -target 8 -cp "$SDK" -d "$OUT/classes" "$OUT/src/GateInstrumentation.java"
jar cf "$OUT/probe.jar" -C "$OUT/classes" .
"$BT/d8" --min-api 28 --lib "$SDK" --output "$OUT/dex" "$OUT/probe.jar"
cp "$ORIG/test-manifest.xml" "$OUT/manifest/AndroidManifest.xml"
"$BT/aapt" package -f -M "$OUT/manifest/AndroidManifest.xml" -I "$SDK" -A "$OUT/assets" -F "$OUT/unsigned.apk"
(cd "$OUT/dex" && zip -q "$OUT/unsigned.apk" classes.dex)
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
# Use the existing project signing configuration solely for the test APK.
# The downloaded candidate is not signed again or modified.
"$BT/apksigner" sign --ks pinned/signing/checkpoint145-debug.keystore --ks-key-alias "$KEY_ALIAS" --ks-pass env:KEYSTORE_PASSWORD --key-pass env:KEY_PASSWORD --out "$OUT/probe.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose --print-certs "$APK" > evidence/candidate-signature.txt
"$BT/apksigner" verify --verbose --print-certs "$OUT/probe.apk" > evidence/probe-signature.txt
grep -E '^Signer #[0-9]+ certificate SHA-256 digest:' evidence/candidate-signature.txt > "$OUT/candidate-certs.txt"
grep -E '^Signer #[0-9]+ certificate SHA-256 digest:' evidence/probe-signature.txt > "$OUT/probe-certs.txt"
cmp "$OUT/candidate-certs.txt" "$OUT/probe-certs.txt"
"$BT/aapt2" dump badging "$APK" > evidence/candidate-badging.txt
grep -E "^package: name='com\.cinemana\.pro' " evidence/candidate-badging.txt
grep -E "^native-code: .*'arm64-v8a'" evidence/candidate-badging.txt
"$BT/zipalign" -c -p 4 "$APK"
printf '%s\n' "$GITHUB_SHA" > evidence/qa-commit.txt
sha256sum "$OUT/src/GateInstrumentation.java" "$OUT/probe.apk" > evidence/probe-sha256.txt
