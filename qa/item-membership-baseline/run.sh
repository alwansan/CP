#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-item-membership-baseline"
APK=candidate/Cinemana-Pro-Native-Compose-Candidate.apk
mkdir -p evidence/logs evidence/screens evidence/video
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" = x86_64
if adb shell pm path com.cinemana.pro | grep -q '^package:'; then echo 'Refusing existing app'; exit 1; fi
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
test "$(adb shell settings get global airplane_mode_on | tr -d '\r')" = 1
expected="$(python3 -c 'import json; print(json.load(open("qa/group-mutation-parity/candidate-lock.json"))["apk_sha256"])')"
printf '%s  %s\n' "$expected" "$APK" | sha256sum --check
adb install "$APK"
adb install "$OUT/probe.apk"
adb shell getprop ro.product.cpu.abi > evidence/logs/abi.txt
adb shell settings get global airplane_mode_on > evidence/logs/airplane.txt
adb logcat -c
record_pid=""
collect() {
    rc=$?
    trap - EXIT
    set +e
    if [[ -n "$record_pid" ]]; then
        adb shell pkill -INT -x screenrecord >/dev/null 2>&1
        wait "$record_pid"
    fi
    timeout 20 adb logcat -d -v threadtime -s CPNativeGate:I ActivityTaskManager:I AndroidRuntime:E '*:S' > evidence/logs/logcat.txt || rc=1
    timeout 20 adb logcat -d -b crash > evidence/logs/crash.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 activity lastanr > evidence/logs/last-anr.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 window displays > evidence/logs/window.txt || rc=1
    for f in $(adb shell 'ls /data/local/tmp/cp-parity-*.png' 2>/dev/null | tr -d '\r'); do adb pull "$f" "evidence/screens/$(basename "$f")" >/dev/null || rc=1; done
    for f in $(adb shell 'ls /data/local/tmp/cp-legacy-item-video-*.mp4' 2>/dev/null | tr -d '\r'); do adb pull "$f" "evidence/video/$(basename "$f")" >/dev/null || rc=1; done
    if [[ "$rc" = 0 ]]; then python3 qa/item-membership-baseline/check.py | tee evidence/witness.txt || rc=1; fi
    {
        echo '# Exact APK legacy item membership UI baseline (test-only)'
        echo "Runtime exit: $rc"
        echo 'Fresh offline API35 x86_64; original completed-button, remove, cancel picker, assign to existing destination.'
        echo 'No new app code, file deletion, playback, engine action or final release. Synthetic file and rows retained on disposable emulator.'
    } > evidence/REPORT.md
    exit "$rc"
}
trap collect EXIT
adb shell screenrecord --time-limit 170 /data/local/tmp/cp-legacy-item-video-1.mp4 > evidence/logs/recorder.txt 2>&1 &
record_pid=$!
timeout --kill-after=10s 240 adb shell am instrument -w -r cp.nativegate.test/.GateInstrumentation | tee evidence/instrumentation.txt
grep -F 'CP_LEGACY_ITEM_BASELINE_MODE_PASS retained=verified' evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_CODE: -1' evidence/instrumentation.txt
if grep -Eq 'CP_LEGACY_ITEM_BASELINE_MODE_FAIL|INSTRUMENTATION_FAILED|Process crashed' evidence/instrumentation.txt; then exit 1; fi
