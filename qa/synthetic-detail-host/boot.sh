#!/usr/bin/env bash
# Isolated fresh QA emulator; do not inject input during boot.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
OUT="$RUNNER_TEMP/cp-synthetic-detail-host"
mkdir -p "$OUT"
IMAGE='system-images;android-35;default;x86_64'
printf 'image=%s\n' "$IMAGE" > "$OUT/system-image.txt"
export ANDROID_AVD_HOME="$RUNNER_TEMP/cp-detail-host-avd"
mkdir -p "$ANDROID_AVD_HOME"
SDK="$ANDROID_HOME/cmdline-tools/latest/bin"
"$SDK/sdkmanager" --install emulator platform-tools "$IMAGE"
printf 'no\n' | "$SDK/avdmanager" create avd --name cp-detail-host --package "$IMAGE" --device pixel_6
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
adb start-server >/dev/null
# Never target a real or preexisting device.
test -z "$(adb devices | tail -n +2 | sed '/^[[:space:]]*$/d')"
export ANDROID_SERIAL=emulator-5554
"$ANDROID_HOME/emulator/emulator" -avd cp-detail-host -port 5554 -no-window -gpu swiftshader_indirect -no-snapshot -noaudio -no-boot-anim > "$RUNNER_TEMP/cp-detail-host-emulator.log" 2>&1 &
EMU_PID=$!
phase=boot
cleanup(){
    rc=$?
    trap - EXIT
    set +e
    if [[ "$phase" == boot ]]; then
        printf 'phase=boot\nexit=%s\n' "$rc" > "$OUT/boot-result.txt"
        if [[ "$(timeout 10 adb shell getprop ro.kernel.qemu 2>/dev/null | tr -d '\r')" == 1 ]]; then
            timeout 15 adb shell dumpsys -t 8 activity lastanr > "$OUT/boot-last-anr.txt"
            timeout 15 adb logcat -d -b crash > "$OUT/boot-crash.txt"
        fi
    fi
    kill "$EMU_PID" 2>/dev/null
    wait "$EMU_PID" 2>/dev/null
    exit "$rc"
}
trap cleanup EXIT
timeout 900 adb wait-for-device
deadline=$((SECONDS+900))
while [[ "$(timeout 12 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" != 1 ]]; do
    kill -0 "$EMU_PID"
    test "$SECONDS" -lt "$deadline"
    sleep 2
done
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" = x86_64
test "$(adb devices | tail -n +2 | sed '/^[[:space:]]*$/d' | tr -d '\r' | cut -f 1)" = "$ANDROID_SERIAL"
printf 'api=%s\nabi=%s\nqemu=%s\n' "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" > "$OUT/boot-device.txt"
# Do not dismiss or bypass a locked screen. Wait for the ordinary launcher.
python3 "$HERE/focus_gate.py" wait HOME "$OUT/boot-window-focus.txt"
adb shell dumpsys -t 8 activity lastanr > "$OUT/boot-last-anr.txt"
grep -Fq '<no ANR has occurred since boot>' "$OUT/boot-last-anr.txt"
adb logcat -d -b crash > "$OUT/boot-crash.txt"
test ! -s "$OUT/boot-crash.txt"
# Same animation policy as previous tests, only on this disposable emulator.
for key in window_animation_scale transition_animation_scale animator_duration_scale; do
    adb shell settings put global "$key" 0.0
done
python3 "$HERE/focus_gate.py" wait HOME "$OUT/boot-animation-focus.txt"
printf 'CP_QA_BOOT_FOCUS_PASS\n' > "$OUT/boot-focus.txt"
printf 'phase=boot\nexit=0\n' > "$OUT/boot-result.txt"
phase=runtime
bash "$HERE/run.sh"
