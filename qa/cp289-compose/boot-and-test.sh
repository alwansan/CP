#!/usr/bin/env bash
# Fresh standard runner only; no host permission/configuration changes.
set -euo pipefail
: "${RUNNER_TEMP:?}" "${ANDROID_HOME:?}"
E="$RUNNER_TEMP/cp289-compose-readiness"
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
export ANDROID_AVD_HOME="$RUNNER_TEMP/cp289-compose-avd"
mkdir -p "$ANDROID_AVD_HOME"
"$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager" create avd --name cp_qa_289_compose --package 'system-images;android-35;default;x86_64' --device pixel_6 <<< no > "$E/avd-create.txt" 2>&1
"$EMU" -avd cp_qa_289_compose -port 5554 -accel on -gpu swiftshader -no-window -noaudio -no-snapshot -no-boot-anim -no-metrics > "$E/emulator.txt" 2>&1 &
pid=$!
MAIN=com.alwansan.cinemana.composelab
TEST="$MAIN.test"
admitted=0
configured=0
installed=0
old_font=
finish() {
  rc=$?
  trap - EXIT
  set +e
  if [[ "$admitted" == 1 ]]; then
    mkdir -p "$E/live"
    if [[ "$installed" == 1 ]]; then
      for name in 01-header-and-wrap 02-later-row 03-cancel-dialog 04-cancel-return 05-confirm-dialog 06-confirm-return; do
        if timeout 20 "$A" -s emulator-5554 exec-out run-as "$MAIN" cat "files/cp289-$name.png" > "$E/live/$name.png"; then
          test -s "$E/live/$name.png" || rc=1
        else
          rm -f "$E/live/$name.png"
          [[ "$rc" != 0 ]] || rc=1
        fi
      done
      if ! timeout 20 "$A" -s emulator-5554 exec-out run-as "$MAIN" cat files/cp289-receipt.txt > "$E/live/receipt.txt"; then
        rm -f "$E/live/receipt.txt"
        [[ "$rc" != 0 ]] || rc=1
      fi
    fi
    timeout 15 "$A" -s emulator-5554 logcat -d -b crash > "$E/post-crash.txt" || rc=1
    test ! -s "$E/post-crash.txt" || rc=1
    timeout 15 "$A" -s emulator-5554 shell dumpsys -t 8 activity lastanr > "$E/post-anr.txt" || rc=1
    grep -Fq '<no ANR has occurred since boot>' "$E/post-anr.txt" || rc=1
    for pkg in "$TEST" "$MAIN"; do
      current=$(timeout 12 "$A" -s emulator-5554 shell pm list packages "$pkg" | tr -d '\r') || rc=1
      if grep -Fxq "package:$pkg" <<< "$current"; then
        timeout 30 "$A" -s emulator-5554 uninstall "$pkg" > "$E/uninstall-$pkg.txt" || rc=1
        grep -Fxq Success "$E/uninstall-$pkg.txt" || rc=1
      fi
    done
    for pkg in "$TEST" "$MAIN" com.cinemana.pro com.alwansan.cp.syntheticplayerdisplay; do
      current=$(timeout 12 "$A" -s emulator-5554 shell pm list packages "$pkg" | tr -d '\r') || rc=1
      printf '%s=%s\n' "$pkg" "$current" >> "$E/post-packages.txt"
      test -z "$current" || rc=1
    done
    if [[ "$configured" == 1 ]]; then
      timeout 15 "$A" -s emulator-5554 shell wm size reset || rc=1
      timeout 15 "$A" -s emulator-5554 shell wm density reset || rc=1
      if [[ "$old_font" == null ]]; then
        timeout 15 "$A" -s emulator-5554 shell settings delete system font_scale || rc=1
      else
        timeout 15 "$A" -s emulator-5554 shell settings put system font_scale "$old_font" || rc=1
      fi
      timeout 12 "$A" -s emulator-5554 shell wm size > "$E/restored-size.txt" || rc=1
      timeout 12 "$A" -s emulator-5554 shell wm density > "$E/restored-density.txt" || rc=1
      restored_font=$(timeout 12 "$A" -s emulator-5554 shell settings get system font_scale | tr -d '\r') || rc=1
      printf '%s\n' "$restored_font" > "$E/restored-font.txt"
      if grep -q Override "$E/restored-size.txt" "$E/restored-density.txt"; then rc=1; fi
      [[ "$restored_font" == "$old_font" ]] || rc=1
    fi
    if [[ "$rc" == 0 ]]; then
      test "$(find "$E/live" -maxdepth 1 -name '*.png' | wc -l)" -eq 6 || rc=1
      grep -Fxq 'CP_289_COMPACT_DOWNLOAD_ROUTE_PASS synthetic=true real_dialog=true rtl=true actual_viewport=true cancel=1 confirm=1' "$E/live/receipt.txt" || rc=1
      (cd "$E/live"; sha256sum *.png receipt.txt > SHA256SUMS.txt) || rc=1
    fi
  fi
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
  kill -0 "$pid" 2>/dev/null || { echo 'CP_289_COMPOSE_EMULATOR_EXIT_BEFORE_READY' | tee "$E/blocker.txt"; exit 1; }
  timeout 12 "$A" devices -l > "$E/devices.txt" || { sleep 5; continue; }
  mapfile -t rows < <(tr -d '\r' < "$E/devices.txt" | sed '/^List of devices attached$/d; /^[[:space:]]*$/d')
  if (( ${#rows[@]} > 1 )); then echo 'CP_289_COMPOSE_MULTIPLE_DEVICES' | tee "$E/blocker.txt"; exit 1; fi
  if (( ${#rows[@]} == 1 )); then
    [[ ${rows[0]} =~ ^emulator-5554[[:space:]] ]] || { echo 'CP_289_COMPOSE_UNEXPECTED_DEVICE' | tee "$E/blocker.txt"; exit 1; }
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
  echo 'CP_289_COMPOSE_BOOT_TIMEOUT' | tee "$E/blocker.txt"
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
for pkg in com.cinemana.pro com.alwansan.cp.syntheticplayerdisplay "$MAIN" "$TEST"; do
  packages=$(timeout 12 "$A" -s emulator-5554 shell pm list packages "$pkg" | tr -d '\r')
  [[ -z "$packages" ]]
done
printf 'CP_289_COMPOSE_API35_READY local=true abi=x86_64 image=aosp acceleration=HVF production_absent=true\n' | tee "$E/readiness.txt"

# The only display changes are inside the fresh, identified disposable emulator.
# They are not permissions/security changes and are restored in the exit trap.
admitted=1
timeout 12 "$A" -s emulator-5554 shell wm size > "$E/original-size.txt"
timeout 12 "$A" -s emulator-5554 shell wm density > "$E/original-density.txt"
if grep -q Override "$E/original-size.txt" "$E/original-density.txt"; then exit 1; fi
old_font=$(timeout 12 "$A" -s emulator-5554 shell settings get system font_scale | tr -d '\r')
[[ "$old_font" == null || "$old_font" =~ ^[0-9]+([.][0-9]+)?$ ]]
printf '%s\n' "$old_font" > "$E/original-font.txt"
configured=1
timeout 15 "$A" -s emulator-5554 shell wm size 640x1160
timeout 15 "$A" -s emulator-5554 shell wm density 320
timeout 15 "$A" -s emulator-5554 shell settings put system font_scale 1.5
timeout 12 "$A" -s emulator-5554 shell wm size > "$E/compact-size.txt"
timeout 12 "$A" -s emulator-5554 shell wm density > "$E/compact-density.txt"
timeout 12 "$A" -s emulator-5554 shell settings get system font_scale > "$E/compact-font.txt"
grep -Fq 'Override size: 640x1160' "$E/compact-size.txt"
grep -Fq 'Override density: 320' "$E/compact-density.txt"
[[ $(tr -d '\r' < "$E/compact-font.txt") == 1.5 ]]
: "${CP289_LAB_APK:?}" "${CP289_TEST_APK:?}"
timeout 120 "$A" -s emulator-5554 install -t "$CP289_LAB_APK" | tee "$E/install-main.txt"
grep -Fxq Success "$E/install-main.txt"
installed=1
timeout 120 "$A" -s emulator-5554 install -t "$CP289_TEST_APK" | tee "$E/install-test.txt"
grep -Fxq Success "$E/install-test.txt"
timeout --kill-after=10s 240 "$A" -s emulator-5554 shell am instrument -w -r \
  -e class com.alwansan.cinemana.composelab.OwnerCompactRouteTest#shortRtlRouteReachesRowsAndRealReviewDecisions \
  -e cp289Compact true "$TEST/androidx.test.runner.AndroidJUnitRunner" | tee "$E/instrumentation-raw.txt"
tr -d '\r' < "$E/instrumentation-raw.txt" > "$E/instrumentation.txt"
grep -Fxq 'INSTRUMENTATION_CODE: -1' "$E/instrumentation.txt"
grep -Fq 'OK (1 test)' "$E/instrumentation.txt"
if grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED' "$E/instrumentation.txt"; then exit 1; fi
timeout 15 "$A" -s emulator-5554 logcat -d -s CP289Compact:I > "$E/compose-receipt-log.txt"
grep -Fq 'CP_289_COMPACT_DOWNLOAD_ROUTE_PASS synthetic=true real_dialog=true rtl=true actual_viewport=true cancel=1 confirm=1' "$E/compose-receipt-log.txt"
