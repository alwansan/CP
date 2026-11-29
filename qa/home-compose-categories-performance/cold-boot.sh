#!/usr/bin/env bash
# Fresh standard API35 Pixel 6 boot. Deliberately no automatic MENU key event.
set -euo pipefail
mode=both
P=qa/home-compose-search-query-settled
B=evidence/cold-boot
mkdir -p "$B"
printf '%s\n' "$mode" > evidence/mode.txt
export ANDROID_SERIAL=emulator-5554
export ANDROID_AVD_HOME="$RUNNER_TEMP/cp-query-avds"
mkdir -p "$ANDROID_AVD_HOME"
name=cp-query-cold
image='system-images;android-35;google_apis;x86_64'
pid=
cleanup(){
  rc=$?
  trap - EXIT
  set +e
  if [[ -n "$pid" ]]; then
    timeout 15 adb logcat -d -b events -b system -v threadtime > "$B/system-events.txt" 2>&1
    timeout 10 adb shell dumpsys -t 8 activity lastanr > "$B/final-lastanr.txt" 2>&1 || rc=1
    grep -Fq "<no ANR has occurred since boot>" "$B/final-lastanr.txt" || rc=1
    timeout 10 adb emu kill >> "$B/cleanup.txt" 2>&1
    for _ in 1 2 3 4 5; do kill -0 "$pid" 2>/dev/null || break; sleep 1; done
    if kill -0 "$pid" 2>/dev/null; then kill "$pid" 2>/dev/null; fi
  fi
  if [[ ! -f evidence/REPORT.md ]]; then
    printf '# Cold boot blocked before categories performance runtime\nRuntime exit: %s\nSee cold-boot/ raw logs and readiness. No successful performance witness.\n' "$rc" > evidence/REPORT.md
  fi
  printf "\nFinal cold-boot cleanup exit: %s\n" "$rc" >> evidence/REPORT.md
  exit "$rc"
}
trap cleanup EXIT
sdkmanager --install emulator "$image" --channel=0
cp "$ANDROID_HOME/emulator/source.properties" "$B/emulator-source.properties"
cp "$ANDROID_HOME/system-images/android-35/google_apis/x86_64/source.properties" "$B/image-source.properties"
# Host dependency observed missing in BOTH previous version checks.
# Install only the normal Ubuntu package; no guest changes.
ldconfig -p > "$B/host-libraries-before.txt"
if ! grep -F 'libpulse.so.0 ' "$B/host-libraries-before.txt" >/dev/null; then
    sudo apt-get update
    sudo apt-get install -y --no-install-recommends libpulse0
fi
dpkg-query -W -f='${Package} ${Version}\n' libpulse0 > "$B/host-libpulse.txt"
ldconfig -p > "$B/host-libraries-after.txt"
grep -F 'libpulse.so.0 ' "$B/host-libraries-after.txt"
ldd "$ANDROID_HOME/emulator/qemu/linux-x86_64/qemu-system-x86_64" > "$B/qemu-ldd.txt" 2>&1 || true
"$ANDROID_HOME/emulator/emulator" -version > "$B/emulator-version.txt" 2>&1
adb start-server
test "$(adb devices | awk 'NR>1 && NF {n++} END {print n+0}')" = 0
printf 'no\n' | avdmanager create avd --force -n "$name" --package "$image" --device pixel_6 --path "$ANDROID_AVD_HOME/$name.avd"
python3 - "$ANDROID_AVD_HOME/$name.avd/config.ini" <<'PY'
from pathlib import Path
import sys
p=Path(sys.argv[1])
lines=[line for line in p.read_text().splitlines() if not line.startswith("hw.cpu.ncore=")]
p.write_text("\n".join(lines+["hw.cpu.ncore=2"])+"\n")
PY
cp "$ANDROID_AVD_HOME/$name.avd/config.ini" "$B/avd-config.ini"
printf '%s\n' 'emulator -port 5554 -avd cp-query-cold -no-window -gpu swiftshader_indirect -no-snapshot -noaudio -no-boot-anim' > "$B/launch-command.txt"
"$ANDROID_HOME/emulator/emulator" -port 5554 -avd "$name" -no-window -gpu swiftshader_indirect -no-snapshot -noaudio -no-boot-anim > "$B/emulator.log" 2>&1 &
pid=$!
deadline=$((SECONDS+900))
timeout 900 adb wait-for-device
until [[ "$(timeout 5 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" = 1 ]]; do
  kill -0 "$pid"
  if (( SECONDS >= deadline )); then echo 'cold boot timed out' >&2; exit 1; fi
  sleep 2
done
api="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
abi="$(adb shell getprop ro.product.cpu.abi | tr -d '\r')"
qemu="$(adb shell getprop ro.kernel.qemu | tr -d '\r')"
test "$api" = 35 && test "$abi" = x86_64 && test "$qemu" = 1
printf 'api=%s\nabi=%s\nqemu=%s\nprofile=pixel_6\ncpu=2\n' "$api" "$abi" "$qemu" > "$B/identity.txt"
python3 "$P/boot.py" observe
python3 -c 'import time; print(time.monotonic_ns())' > "$B/start-query.ns"
# Same prior offline commands, APK install, final preflight and instrumentation.
bash "qa/home-compose-categories-performance/run.sh"
