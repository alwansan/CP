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
python3 -m py_compile "$P/prepare.py" "$P/verify.py"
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
API=$(python3 "$C/dex_format.py" "$TMP/stable-source.apk")
test "$API" = 24
java -jar "$JAR" d -r -f --api-level "$API" -p "$TMP/framework" "$TMP/stable-source.apk" -o "$TMP/decoded" > "$OUT/dex-decode.txt" 2>&1
python3 "$R" --decoded "$TMP/decoded" --out "$TMP/report/parcel" | tee "$OUT/parcel-relocation.txt"
java -jar "$JAR" b "$TMP/decoded" --api-level "$API" -p "$TMP/framework" -o "$TMP/relocated.apk" > "$OUT/dex-build.txt" 2>&1
python3 "$C/dex_format.py" "$TMP/stable-source.apk" --result "$TMP/relocated.apk"
java -jar "$JAR" d -r -f --api-level "$API" -p "$TMP/framework" "$TMP/relocated.apk" -o "$TMP/roundtrip" > "$OUT/dex-roundtrip.txt" 2>&1
python3 "$R" --decoded "$TMP/roundtrip" --out "$TMP/report/parcel" --verify-only | tee -a "$OUT/parcel-relocation.txt"
python3 "$S" verify --original "$ORIG" --apk "$TMP/relocated.apk" --aapt2 "$BT/aapt2" --out "$TMP/report"
java -jar "$JAR" d -s -f -p "$TMP/framework" "$TMP/stable-source.apk" -o "$TMP/res-source" > "$OUT/res-decode.txt" 2>&1
python3 "$C/combine_lab.py" prepare --original "$ORIG" --apk "$TMP/stable-source.apk" --decoded "$TMP/res-source" --out "$TMP/report" --aapt2 "$BT/aapt2"
"$BT/aapt2" compile --dir "$TMP/report/res" -o "$TMP/compiled.zip"
"$BT/aapt2" link -o "$TMP/res-linked.apk" -I "$ANDROID_HOME/platforms/android-35/android.jar" --manifest "$TMP/report/AndroidManifest.xml" --min-sdk-version 24 --target-sdk-version 35 --stable-ids "$TMP/report/stable.ids" "$TMP/compiled.zip"
python3 "$P/verify.py" "$B" "$CAND" "$TMP/relocated.apk" "$TMP/res-linked.apk" "$TMP/stable-source.apk" "$BT/aapt2" "$OUT" | tee "$OUT/preflight.txt"
# Never upload, install, align/sign or assemble an original-app derivative.
test "$(sha256sum "$CAND" | cut -d ' ' -f 1)" = ddb61181f6be3735d9c36f7d67aa7a374255679a9fc6defcf73ccc508612ebfe
test "$(git -C "$F" status --porcelain)" = ""
echo CP_APPEARANCE_LINK_BUILD_ONLY_COMPLETE
