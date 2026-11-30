#!/usr/bin/env bash
set -euo pipefail
P="$(realpath qa-checkout/qa/appearance-original-link-preflight)"
B="$(realpath pinned)"
F="$(realpath fixture)"
OUT="$RUNNER_TEMP/cp-appearance-original-link"
TMP="$RUNNER_TEMP/cp-appearance-link-scratch"
BT="$ANDROID_HOME/build-tools/35.0.0"
mkdir -p "$OUT" "$TMP/report"
test "$(git -C qa-checkout rev-parse HEAD)" = "$GITHUB_SHA"
printf '%s\n' "$GITHUB_SHA" > "$OUT/qa-head.txt"
python3 -m py_compile "$P/prepare.py" "$P/verify.py" "$P/mapping.py"
python3 "$P/mapping.py" selftest | tee "$OUT/mapping-selftest.txt"
python3 "$P/prepare.py" "$B" "$F" "$OUT"
CAND="$TMP/Cinemana-Pro-Native-Compose-Candidate.apk"
python3 - "$TMP/candidate.zip" "$CAND" <<'PY'
import hashlib,sys,zipfile
from pathlib import Path
p,q=map(Path,sys.argv[1:])
assert hashlib.sha256(p.read_bytes()).hexdigest()=="76cbfb7cf2ad846db77cfd1a93791582cafd558ae3891bc17dd3e89cdc9d923d"
with zipfile.ZipFile(p) as z:
    assert z.testzip() is None and set(z.namelist())=={q.name,"SOURCE_COMMIT.txt","SHA256SUMS.txt"}
    assert z.read("SOURCE_COMMIT.txt").decode().strip()=="c88acc8b3a17bdc03c4131c637b58afb4d7967da"
    b=z.read(q.name)
    assert hashlib.sha256(b).hexdigest()=="ddb61181f6be3735d9c36f7d67aa7a374255679a9fc6defcf73ccc508612ebfe"
    assert z.read("SHA256SUMS.txt").decode().split()[0]==hashlib.sha256(b).hexdigest()
    q.write_bytes(b)
q.chmod(0o444)
PY
"$BT/apksigner" verify --verbose --print-certs "$CAND" > "$OUT/fixed-signature.txt"
grep -Fx 'Signer #1 certificate SHA-256 digest: e0e4879ed041af1273691e3c6965f966ab0daa51cb8d7647accc881cfc7d8eee' "$OUT/fixed-signature.txt"
cd "$B"
L=patches/compose-lab
ORIG=Cinemana_PATCH252_Project/app
JAR=Cinemana_PATCH252_Project/tools/apktool_2.12.1.jar
C=patches/native-compose-combined-probe
S=patches/native-compose-minified-combined/source_ids.py
R=patches/native-compose-parcel-isolation/relocate_parcel_classes.py
RULE=patches/native-compose-isolation/probe.pro
RENDER="$L/app/src/main/java/com/alwansan/cinemana/appearancehost"
MAP="$L/app/build/outputs/mapping/release/mapping.txt"
# Preserve the reviewed overlay, then reconstruct the baseline with the exact old
# R8 rule and no Appearance source. Still unsigned, disposable and offline-app only.
test "$(git hash-object "$RULE")" != 11e445dee22b7217748a0f3ddbc3a2f906f155fe
cp "$RULE" "$TMP/overlay.pro"
mv "$RENDER" "$TMP/renderer-overlay"
git show "HEAD:$RULE" > "$RULE"
test "$(git hash-object "$RULE")" = 11e445dee22b7217748a0f3ddbc3a2f906f155fe
test "$(git diff --name-only)" = "$L/app/build.gradle.kts"
test -z "$(git ls-files --others --exclude-standard)"
echo CP_APPEARANCE_REPRODUCE_FIXED_DEX | tee -a "$OUT/build.txt"
build() {
    gradle --no-daemon -p "$L" :app:assembleRelease 2>&1 | tee -a "$OUT/build.txt"
    test -s "$L/app/build/outputs/apk/release/app-release-unsigned.apk"
}
build
APK="$L/app/build/outputs/apk/release/app-release-unsigned.apk"
python3 "$S" plan --original "$ORIG" --apk "$APK" --aapt2 "$BT/aapt2" --out "$TMP/report"
python3 - "$L/app/build.gradle.kts" "$TMP/report/stable-input.ids" <<'PY'
from pathlib import Path
import sys
p,ids=map(Path,sys.argv[1:])
s=p.read_text();anchor="    buildFeatures { compose = true }"
assert s.count(anchor)==1 and "androidResources {" not in s
stable=str(ids.resolve());assert '"' not in stable and "\\" not in stable
p.write_text(s.replace(anchor,'    androidResources { additionalParameters += listOf("--stable-ids", "'+stable+'") }\n'+anchor))
PY
build
cp "$APK" "$TMP/stable-source.apk"
python3 "$S" verify --original "$ORIG" --apk "$TMP/stable-source.apk" --aapt2 "$BT/aapt2" --out "$TMP/report"
relocate() {
    local stage="$1" source="$2" w="$TMP/$1" api
    mkdir -p "$w"
    api=$(python3 "$C/dex_format.py" "$source")
    test "$api" = 24
    java -jar "$JAR" d -r -f --api-level "$api" -p "$w/framework" "$source" -o "$w/decoded" > "$OUT/$stage-dex-decode.txt" 2>&1
    python3 "$R" --decoded "$w/decoded" --out "$w/parcel" | tee "$OUT/$stage-parcel-relocation.txt"
    java -jar "$JAR" b "$w/decoded" --api-level "$api" -p "$w/framework" -o "$w/relocated.apk" > "$OUT/$stage-dex-build.txt" 2>&1
    python3 "$C/dex_format.py" "$source" --result "$w/relocated.apk"
    java -jar "$JAR" d -r -f --api-level "$api" -p "$w/framework" "$w/relocated.apk" -o "$w/roundtrip" > "$OUT/$stage-dex-roundtrip.txt" 2>&1
    python3 "$R" --decoded "$w/roundtrip" --out "$w/parcel" --verify-only | tee -a "$OUT/$stage-parcel-relocation.txt"
    python3 "$S" verify --original "$ORIG" --apk "$w/relocated.apk" --aapt2 "$BT/aapt2" --out "$TMP/report"
}
test -s "$MAP"
cp "$MAP" "$TMP/fixed-reproduced-mapping.txt"
relocate baseline "$TMP/stable-source.apk"
python3 "$P/mapping.py" attest "$CAND" "$TMP/baseline/relocated.apk" "$TMP/fixed-reproduced-mapping.txt" "$OUT"
# The digest guard above must pass before applying any recovered mapping.
mv "$TMP/renderer-overlay" "$RENDER"
cp "$TMP/overlay.pro" "$RULE"
case "$TMP" in *[[:space:]]*) echo "mapping path contains whitespace"; exit 1;; esac
printf '\n-applymapping %s\n' "$TMP/fixed-reproduced-mapping.txt" >> "$RULE"
echo CP_APPEARANCE_BUILD_MAPPED_OVERLAY | tee -a "$OUT/build.txt"
build
test -s "$MAP"
cp "$MAP" "$TMP/overlay-mapping.txt"
python3 "$P/mapping.py" verify "$CAND" "$TMP/fixed-reproduced-mapping.txt" "$TMP/overlay-mapping.txt" "$OUT"
cp "$APK" "$TMP/stable-source.apk"
python3 "$S" verify --original "$ORIG" --apk "$TMP/stable-source.apk" --aapt2 "$BT/aapt2" --out "$TMP/report"
relocate mapped "$TMP/stable-source.apk"
java -jar "$JAR" d -s -f -p "$TMP/mapped/framework" "$TMP/stable-source.apk" -o "$TMP/res-source" > "$OUT/res-decode.txt" 2>&1
python3 "$C/combine_lab.py" prepare --original "$ORIG" --apk "$TMP/stable-source.apk" --decoded "$TMP/res-source" --out "$TMP/report" --aapt2 "$BT/aapt2"
"$BT/aapt2" compile --dir "$TMP/report/res" -o "$TMP/compiled.zip"
"$BT/aapt2" link -o "$TMP/res-linked.apk" -I "$ANDROID_HOME/platforms/android-35/android.jar" --manifest "$TMP/report/AndroidManifest.xml" --min-sdk-version 24 --target-sdk-version 35 --stable-ids "$TMP/report/stable.ids" "$TMP/compiled.zip"
python3 "$P/verify.py" "$B" "$CAND" "$TMP/mapped/relocated.apk" "$TMP/res-linked.apk" "$TMP/stable-source.apk" "$BT/aapt2" "$OUT" | tee "$OUT/preflight.txt"
# Never upload, install, align/sign or assemble an original-app derivative.
test "$(sha256sum "$CAND" | cut -d ' ' -f 1)" = ddb61181f6be3735d9c36f7d67aa7a374255679a9fc6defcf73ccc508612ebfe
test "$(git -C "$F" status --porcelain)" = ""
echo CP_APPEARANCE_LINK_BUILD_ONLY_COMPLETE
