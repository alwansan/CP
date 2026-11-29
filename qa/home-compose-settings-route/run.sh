#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-home-compose-settings-route"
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
expected="$(python3 -c 'import json; print(json.load(open("qa/home-compose-avatar-lifecycle/candidate-lock.json"))["apk_sha256"])')"
printf '%s  %s\n' "$expected" "$APK" | sha256sum --check
adb install "$APK"
adb install "$OUT/probe.apk"
adb shell getprop ro.product.cpu.abi > evidence/logs/abi.txt
adb shell settings get global airplane_mode_on > evidence/logs/airplane.txt
adb logcat -c
collect(){
    rc=$?
    trap - EXIT
    set +e
    timeout 20 adb logcat -d -v threadtime -s CPNativeGate:I CPOwnerAuto:I CPNativeUi:I CinemanaStartupTrace:I CinemanaLocal:I ActivityManager:I ActivityTaskManager:I AndroidRuntime:E '*:S' > evidence/logs/logcat.txt || rc=1
    timeout 20 adb logcat -d -b crash > evidence/logs/crash.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 activity lastanr > evidence/logs/last-anr.txt || rc=1
    timeout 20 adb shell dumpsys -t 8 window displays > evidence/logs/window.txt || rc=1
    if [[ -f evidence/preflight/instrumentation-start.txt ]]; then
        python3 qa/home-compose-nested-reselect/preflight.py verify > evidence/preflight/witness.txt || rc=1
    else
        rc=1
    fi
    if [[ -f evidence/preflight/instrumentation-start.txt ]]; then
    for label in legacy-profile legacy-list legacy-general legacy-list-return legacy-account-return legacy-home-return mounted compose-profile compose-list compose-general compose-list-return compose-account-return compose-home-return rollback; do
        adb pull "/data/local/tmp/cp-home-settings-$label.png" evidence/screens/ >/dev/null 2>&1 || rc=1
    done
    if [[ "$rc" != 0 ]]; then adb pull /data/local/tmp/cp-home-settings-failure.png evidence/screens/ >/dev/null 2>&1 || true; fi
    python3 qa/home-compose-settings-route/check.py | tee evidence/witness.txt || rc=1
    else
        echo 'CP_HOME_NESTED_PREFLIGHT_BLOCKED: comparison not started' > evidence/witness.txt
    fi
    {
        echo '# Exact signed APK — original SettingsActivity route parity'
        echo "Runtime exit: $rc"
        if [[ -f evidence/preflight/instrumentation-start.txt ]]; then
            echo 'Comparison invoked after observation-only launcher readiness; see preflight raw samples and witness.'
        else
            echo 'Comparison not invoked; readiness blocked before instrumentation. See preflight status and raw samples.'
        fi
        echo 'Fresh offline API35 x86_64, guest only; no seed/permission/authentication, app state injection, production changes, direct navigation call or replay.'
        echo 'Read-only original SettingsActivity list/general/Back from Legacy and mounted Compose; equal measured displayed controls, same Home/profile graph, separate settings instances, atomic rollback; no preference changes.'
        echo 'Not remote content, all nine routes, animation performance, ARM64 or phone parity.'
    } > evidence/REPORT.md
    exit "$rc"
}
trap collect EXIT
python3 qa/home-compose-nested-reselect/preflight.py observe
python3 -c 'import time; print(time.monotonic_ns())' > evidence/preflight/instrumentation-start.txt
timeout --kill-after=10s 240 adb shell am instrument -w -r cp.nativegate.test/.GateInstrumentation | tee evidence/instrumentation.txt
grep -F 'CP_HOME_SETTINGS_ROUTE_PASS legacy=verified compose=verified values=equal taps=8 backs=4 requests=2 rollback=verified' evidence/instrumentation.txt
grep -Fx 'INSTRUMENTATION_CODE: -1' evidence/instrumentation.txt
if grep -Eq 'CP_HOME_SETTINGS_(ROUTE_FAIL|CLEANUP_FAIL)|INSTRUMENTATION_FAILED|Process crashed' evidence/instrumentation.txt; then exit 1; fi
