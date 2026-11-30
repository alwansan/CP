#!/usr/bin/env bash
# Explicit invocation on an already authorized, disposable local API35 x86_64 emulator only.
set -euo pipefail
[[ $# == 2 ]] || { echo 'Usage: bash run-existing.sh ARCHIVE.zip NEW_OUTPUT_DIRECTORY' >&2; exit 2; }
HERE="$(cd -- "$(dirname -- "$0")" && pwd -P)"
FIXTURE="$HERE/../synthetic-player-display-android"
[[ $(git hash-object "$FIXTURE/run.sh") == f9a0e78b3eec644854e23715200bff184a149d0b ]]
[[ $(git hash-object "$FIXTURE/verify_manifest.py") == d7a3d28f146595ebac0c8290e1163171166e0482 ]]
: "${ANDROID_HOME:?SDK required; no automatic installation}"
T="$ANDROID_HOME/build-tools/35.0.0"
ADB="$ANDROID_HOME/platform-tools/adb"
ANALYZER="$ANDROID_HOME/cmdline-tools/latest/bin/apkanalyzer"
for tool in "$ADB" "$T/apksigner" "$T/aapt2" "$ANALYZER"; do [[ -x "$tool" ]]; done
# Never select a remote ADB endpoint or an arbitrary connected physical device.
[[ -z ${ADB_SERVER_SOCKET:-} && -z ${ANDROID_ADB_SERVER_ADDRESS:-} && -z ${ANDROID_ADB_SERVER_PORT:-} && -z ${ADB_SERVER_PORT:-} && -z ${ANDROID_SERIAL:-} ]]
mkdir -- "$2"
export RUNNER_TEMP="$(cd -- "$2" && pwd -P)"
OUT="$RUNNER_TEMP/cp-synthetic-player-display-android"
python3 "$HERE/admit.py" "$1" --extract-new "$OUT"
APK="$OUT/fixture.apk"
# Receipts alone are not a current SDK verification. Recheck actual binary before ADB.
"$T/apksigner" verify --verbose --print-certs "$APK" > "$OUT/handoff-signature.txt"
grep -Fxq 'Number of signers: 1' "$OUT/handoff-signature.txt"
grep -Fxq 'Verified using v2 scheme (APK Signature Scheme v2): true' "$OUT/handoff-signature.txt"
grep -Fxq 'Signer #1 certificate SHA-256 digest: 3230d5f00ed1a0f6d73ecb432d45e54d639fca1919a75b91c073400871fdb74f' "$OUT/handoff-signature.txt"
"$ANALYZER" manifest print "$APK" > "$OUT/handoff-manifest.xml"
"$T/aapt2" dump permissions "$APK" > "$OUT/handoff-permissions.txt"
python3 "$FIXTURE/verify_manifest.py" "$OUT/handoff-manifest.xml" "$OUT/handoff-permissions.txt" | tee "$OUT/handoff-isolation.txt"
"$ADB" devices -l > "$OUT/handoff-adb-devices.txt"
mapfile -t rows < <(tr -d '\r' < "$OUT/handoff-adb-devices.txt" | sed '/^List of devices attached$/d; /^[[:space:]]*$/d')
[[ ${#rows[@]} == 1 && ${rows[0]} =~ ^(emulator-[0-9]+)[[:space:]]+device([[:space:]]|$) ]]
export ANDROID_SERIAL="${BASH_REMATCH[1]}"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
[[ $(command -v adb) == "$ADB" ]]
for pair in 'ro.kernel.qemu 1' 'ro.build.version.sdk 35' 'ro.product.cpu.abi x86_64' 'sys.boot_completed 1'; do
  read -r prop value <<< "$pair"
  [[ $("$ADB" -s "$ANDROID_SERIAL" shell getprop "$prop" | tr -d '\r') == "$value" ]]
done
for pkg in com.alwansan.cp.syntheticplayerdisplay com.cinemana.pro; do
  packages="$("$ADB" -s "$ANDROID_SERIAL" shell pm list packages "$pkg" | tr -d '\r')"
  [[ -z "$packages" ]]
done
"$ADB" -s "$ANDROID_SERIAL" logcat -d -b crash > "$OUT/handoff-pre-crash.txt"
[[ ! -s "$OUT/handoff-pre-crash.txt" ]]
"$ADB" -s "$ANDROID_SERIAL" shell dumpsys -t 8 activity lastanr > "$OUT/handoff-pre-anr.txt"
grep -Fq '<no ANR has occurred since boot>' "$OUT/handoff-pre-anr.txt"
printf 'serial=%s\nexact_archive=true\nlocal_emulator_only=true\n' "$ANDROID_SERIAL" > "$OUT/handoff-device.txt"
bash "$FIXTURE/run.sh"
