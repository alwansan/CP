#!/usr/bin/env bash
set -euo pipefail
P=qa/collection-observer-art
OUT="$RUNNER_TEMP/cp-collection-observer-art"
BT="$ANDROID_HOME/build-tools/35.0.0"
SDK="$ANDROID_HOME/platforms/android-35/android.jar"
APK=candidate/Cinemana-Pro-Native-Compose-Candidate.apk
mkdir -p "$OUT"/{classes,dex,manifest,assets} evidence
test "$(git rev-parse HEAD)" = "$GITHUB_SHA"
python3 "$P/prepare.py" "$OUT/cold-boot.sh" | tee evidence/pinned.txt
bash -n "$OUT/cold-boot.sh" "$P/run.sh"
printf '%s\n' "$GITHUB_SHA" > evidence/qa-commit.txt
cp "$P/source-lock.json" evidence/
sha256sum "$P/"*.py "$P/"*.sh "$P/GateInstrumentation.java" "$P/source-lock.json" "$OUT/cold-boot.sh" > evidence/source-sha256.txt
javac -encoding UTF-8 -source 8 -target 8 -cp "$SDK" -d "$OUT/classes" "$P/GateInstrumentation.java"
jar cf "$OUT/probe.jar" -C "$OUT/classes" .
"$BT/d8" --min-api 28 --lib "$SDK" --output "$OUT/dex" "$OUT/probe.jar"
# aapt v1 keys the supplied manifest by its basename, then looks up AndroidManifest.xml.
cp pinned/patches/native-compose-active-startup/test-manifest.xml "$OUT/manifest/AndroidManifest.xml"
cmp pinned/patches/native-compose-active-startup/test-manifest.xml "$OUT/manifest/AndroidManifest.xml"
echo CP_COLLECTION_OBSERVER_AAPT_BEGIN manifest=AndroidManifest.xml
"$BT/aapt" package -f -M "$OUT/manifest/AndroidManifest.xml" -I "$SDK" -A "$OUT/assets" -F "$OUT/unsigned.apk"
echo CP_COLLECTION_OBSERVER_AAPT_PASS
(cd "$OUT/dex" && zip -q "$OUT/unsigned.apk" classes.dex)
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
# Existing project test signing configuration only; never re-sign candidate.
"$BT/apksigner" sign --ks pinned/signing/checkpoint145-debug.keystore --ks-key-alias "$KEY_ALIAS" --ks-pass env:KEYSTORE_PASSWORD --key-pass env:KEY_PASSWORD --out "$OUT/probe.apk" "$OUT/aligned.apk"
for type in candidate probe; do
  file="$APK"
  if [[ "$type" = probe ]]; then file="$OUT/probe.apk"; fi
  "$BT/apksigner" verify --verbose --print-certs "$file" > "evidence/$type-signature.txt"
  grep -Fx 'Signer #1 certificate SHA-256 digest: e0e4879ed041af1273691e3c6965f966ab0daa51cb8d7647accc881cfc7d8eee' "evidence/$type-signature.txt"
  test "$(grep -Ec '^Signer #[0-9]+ certificate SHA-256 digest:' "evidence/$type-signature.txt")" = 1
  "$BT/aapt2" dump badging "$file" > "evidence/$type-badging.txt"
  "$BT/aapt2" dump permissions "$file" > "evidence/$type-permissions.txt"
done
grep -E "^package: name='com\.cinemana\.pro' " evidence/candidate-badging.txt
grep -E "^package: name='cp\.nativegate\.test' " evidence/probe-badging.txt
if grep -Eq '^[[:space:]]*(uses-permission|permission)(-[[:alnum:]-]+)?:' evidence/probe-permissions.txt; then echo 'Unexpected test permissions' >&2; exit 1; fi
for abi in arm64-v8a armeabi-v7a x86 x86_64; do grep -E "^native-code: .*'$abi'" evidence/candidate-badging.txt; done
"$BT/zipalign" -c -p 4 "$APK"
sha256sum "$APK" "$OUT/probe.apk" > evidence/apk-sha256.txt
cp "$OUT/probe.apk" evidence/probe.apk
echo CP_COLLECTION_OBSERVER_BUILD_PASS
