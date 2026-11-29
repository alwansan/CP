#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-home-compose-lifecycle"
APK=candidate/Cinemana-Pro-Native-Compose-Candidate.apk
mkdir -p evidence/logs evidence/screens
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" = x86_64
if adb shell pm path com.cinemana.pro | grep -q '^package:'; then echo 'Refusing existing app'; exit 1; fi
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
test "$(adb shell settings get global airplane_mode_on | tr -d '\r')" = 1
expected="$(python3 -c 'import json; print(json.load(open("qa/home-compose-lifecycle/candidate-lock.json"))["apk_sha256"])')"
printf '%s  %s\n' "$expected" "$APK" | sha256sum --check
adb install "$APK"
adb install "$OUT/probe.apk"
adb shell getprop ro.product.cpu.abi > evidence/logs/abi.txt
adb shell settings get global airplane_mode_on > evidence/logs/airplane.txt
adb logcat -c
collect() {
    rc=$?
    trap - EXIT
    set +e
    timeout 20 adb logcat -d -v threadtime -s CPNativeGate:I CPOwnerAuto:I CPNativeUi:I CinemanaStartupTrace:I ActivityManager:I ActivityTaskManager:I AndroidRuntime:E '*:S' > evidence/logs/logcat.txt || rc=1
    timeout 20 adb logcat -d -b crash > evidence/logs/crash.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 activity lastanr > evidence/logs/last-anr.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 window displays > evidence/logs/window.txt || rc=1
    for label in mounted search background resumed before-recreate recreated-legacy remounted account closed; do
        adb pull "/data/local/tmp/cp-home-life-$label.png" evidence/screens/ >/dev/null 2>&1 || rc=1
    done
    if [[ "$rc" != 0 ]]; then adb pull /data/local/tmp/cp-home-life-failure.png evidence/screens/ >/dev/null 2>&1 || true; fi
    python3 qa/home-compose-lifecycle/check.py | tee evidence/witness.txt || rc=1
    {
        echo '# Exact signed candidate: actual Home Compose lifecycle'
        echo "Runtime exit: $rc"
        echo 'Fresh offline API35 x86_64, no seeded Room rows, file fixtures or storage overrides.'
        if [[ "$rc" = 0 ]]; then echo 'Actual Home pause/stop/resume, recreation, explicit remount and rollback passed.'; else echo 'Gate open; inspect retained lifecycle frames and failure evidence.'; fi
        echo 'Guest-only and test-opt-in only; not authenticated avatar, complete route content, animation performance or ARM64/phone parity.'
    } > evidence/REPORT.md
    exit "$rc"
}
trap collect EXIT
timeout --kill-after=10s 240 adb shell am instrument -w -r cp.nativegate.test/.GateInstrumentation | tee evidence/instrumentation.txt
grep -F 'CP_HOME_LIFECYCLE_PASS background=stopped resume=sameInstance recreate=newInstance remount=explicit originalRestored=true taps=3 motion=enabled avatar=guest-source' evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_CODE: -1' evidence/instrumentation.txt
if grep -Eq 'CP_HOME_LIFECYCLE_FAIL|INSTRUMENTATION_FAILED|Process crashed' evidence/instrumentation.txt; then exit 1; fi
