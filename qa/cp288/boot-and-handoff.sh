#!/usr/bin/env bash
# Fresh standard runner only; no host permission/configuration changes.
set -euo pipefail
: "${RUNNER_TEMP:?}" "${ANDROID_HOME:?}" "${GH_TOKEN:?}"
E="$RUNNER_TEMP/cp288-readiness"
mkdir -p "$E"
A="$ANDROID_HOME/platform-tools/adb"
EMU="$ANDROID_HOME/emulator/emulator"
T="$ANDROID_HOME/build-tools/35.0.0"
[[ -z ${ADB_SERVER_SOCKET:-} && -z ${ANDROID_ADB_SERVER_ADDRESS:-} && -z ${ANDROID_ADB_SERVER_PORT:-} && -z ${ADB_SERVER_PORT:-} && -z ${ANDROID_SERIAL:-} && -z ${ANDROID_I_WANT_MY_TCG:-} ]]
[[ $(uname -s) == Darwin && $(uname -m) == x86_64 ]]
[[ ${BASH_VERSINFO[0]} -ge 4 ]]
for tool in timeout sha256sum; do command -v "$tool" >/dev/null; done
for tool in "$A" "$EMU" "$T/apksigner" "$T/aapt2" "$ANDROID_HOME/cmdline-tools/latest/bin/apkanalyzer"; do [[ -x "$tool" ]]; done
"$EMU" -version > "$E/emulator-version.txt" 2>&1
"$EMU" -accel-check > "$E/accel-check.txt" 2>&1
python3 qa/cp287-macos/check-accel.py "$E/accel-check.txt" | tee "$E/accel-validation.txt"
sysctl -n hw.logicalcpu > "$E/host-logicalcpu.txt"
sysctl -n hw.memsize > "$E/host-memory.txt"
"$A" devices -l > "$E/before-devices.txt"
[[ $(sed '/^List of devices attached$/d; /^[[:space:]]*$/d' "$E/before-devices.txt" | wc -l) == 0 ]]
export ANDROID_AVD_HOME="$RUNNER_TEMP/cp288-avd"
mkdir -p "$ANDROID_AVD_HOME"
"$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager" create avd --name cp_qa_288 --package 'system-images;android-35;default;x86_64' --device pixel_6 <<< no > "$E/avd-create.txt" 2>&1
"$EMU" -avd cp_qa_288 -port 5554 -accel on -gpu swiftshader -no-window -noaudio -no-snapshot -no-boot-anim -no-metrics > "$E/emulator.txt" 2>&1 &
pid=$!
finish() {
  rc=$?
  trap - EXIT
  printf 'exit=%s\n' "$rc" > "$E/result.txt"
  if kill -0 "$pid" 2>/dev/null; then kill "$pid" 2>/dev/null || true; fi
  wait "$pid" 2>/dev/null || true
  exit "$rc"
}
trap finish EXIT
ready=0
started=$SECONDS
last_sample=-30
deadline=$((SECONDS+1200))
printf 'elapsed_s\ttransport\tboot_completed\n' > "$E/boot-progress.tsv"
while ((SECONDS < deadline)); do
  kill -0 "$pid" 2>/dev/null || { echo 'CP_288_EMULATOR_EXIT_BEFORE_READY' | tee "$E/blocker.txt"; exit 1; }
  timeout 12 "$A" devices -l > "$E/devices.txt" || { sleep 5; continue; }
  mapfile -t rows < <(tr -d '\r' < "$E/devices.txt" | sed '/^List of devices attached$/d; /^[[:space:]]*$/d')
  if (( ${#rows[@]} > 1 )); then echo 'CP_288_MULTIPLE_DEVICES' | tee "$E/blocker.txt"; exit 1; fi
  if (( ${#rows[@]} == 1 )); then
    [[ ${rows[0]} =~ ^emulator-5554[[:space:]] ]] || { echo 'CP_288_UNEXPECTED_DEVICE' | tee "$E/blocker.txt"; exit 1; }
    if [[ ${rows[0]} =~ ^emulator-5554[[:space:]]+device([[:space:]]|$) ]]; then
      boot=$(timeout 12 "$A" -s emulator-5554 shell getprop sys.boot_completed 2>/dev/null | tr -d '\r') || boot=''
      elapsed=$((SECONDS-started))
      printf '%s\tdevice\t%s\n' "$elapsed" "$boot" >> "$E/boot-progress.tsv"
      if ((elapsed-last_sample >= 30)); then
        last_sample=$elapsed
        {
          printf '\n--- elapsed=%ss ---\n' "$elapsed"
          timeout 15 "$A" -s emulator-5554 shell 'for p in sys.boot_completed dev.bootcomplete init.svc.zygote init.svc.zygote_secondary init.svc.bootanim; do printf "%s=" "$p"; getprop "$p"; done; service check package; service check activity' 2>&1 || printf 'sample unavailable\n'
        } >> "$E/guest-progress.txt"
      fi
      if [[ "$boot" == 1 ]]; then
        if timeout 12 "$A" -s emulator-5554 shell pm path android > "$E/pm-ready.txt" 2>&1 && grep -q '^package:' "$E/pm-ready.txt"; then ready=1; break; fi
        printf '%s\tpm_not_ready\n' "$elapsed" >> "$E/pm-progress.txt"
      fi
    fi
  fi
  sleep 10
done
if [[ "$ready" != 1 ]]; then
  echo 'CP_288_BOOT_TIMEOUT' | tee "$E/blocker.txt"
  # Read diagnostics only from the sole known local emulator, before any APK install.
  if timeout 12 "$A" devices -l > "$E/final-devices.txt"; then
    mapfile -t final_rows < <(tr -d '\r' < "$E/final-devices.txt" | sed '/^List of devices attached$/d; /^[[:space:]]*$/d')
    if [[ ${#final_rows[@]} == 1 && ${final_rows[0]} =~ ^emulator-5554[[:space:]]+device([[:space:]]|$) ]]; then
      timeout 20 "$A" -s emulator-5554 logcat -d -b system -t 300 > "$E/boot-system-log.txt" 2>&1 || true
      timeout 12 "$A" -s emulator-5554 logcat -d -b crash > "$E/boot-crash.txt" 2>&1 || true
    fi
  fi
  exit 1
fi
for pair in 'ro.kernel.qemu 1' 'ro.build.version.sdk 35' 'ro.product.cpu.abi x86_64' 'sys.boot_completed 1'; do
  read -r prop value <<< "$pair"
  actual=$(timeout 12 "$A" -s emulator-5554 shell getprop "$prop" | tr -d '\r')
  printf '%s=%s\n' "$prop" "$actual" >> "$E/props.txt"
  [[ "$actual" == "$value" ]]
done
timeout 12 "$A" -s emulator-5554 logcat -d -b crash > "$E/pre-crash.txt"
[[ ! -s "$E/pre-crash.txt" ]]
timeout 12 "$A" -s emulator-5554 shell dumpsys -t 8 activity lastanr > "$E/pre-anr.txt"
grep -Fq '<no ANR has occurred since boot>' "$E/pre-anr.txt"
for pkg in com.cinemana.pro com.alwansan.cp.syntheticplayerdisplay; do
  packages=$(timeout 12 "$A" -s emulator-5554 shell pm list packages "$pkg" | tr -d '\r')
  [[ -z "$packages" ]]
done
printf 'CP_288_API35_READY local=true abi=x86_64 image=aosp acceleration=HVF production_absent=true\n' | tee "$E/readiness.txt"
# Exact archived ZIP, not gh run download (which extracts and changes the container).
archive="$RUNNER_TEMP/cp288-original-15349673345.zip"
curl --fail --silent --show-error --location --max-time 120 \
  -H "Authorization: Bearer $GH_TOKEN" -H 'Accept: application/vnd.github+json' \
  "https://api.github.com/repos/alwansan/CP/actions/artifacts/15349673345/zip" -o "$archive"
printf '089277cb4a366990a33d87f4ff7d4917c744904a28b7c32c5c99be748b9f9b15  %s\n' "$archive" | sha256sum -c | tee "$E/archive-sha256.txt"
unset GH_TOKEN
# Session 260 re-verifies APK signature/manifest, local emulator and crash/ANR.
bash qa/player-display-runtime-handoff/run-existing.sh "$archive" "$RUNNER_TEMP/cp288-handoff"
