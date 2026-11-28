#!/usr/bin/env bash
set -euo pipefail
OUT="$RUNNER_TEMP/cp-group-create-contract"
APK=candidate/Cinemana-Pro-Native-Compose-Candidate.apk
mkdir -p evidence/logs
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
test "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 35
test "$(adb shell getprop ro.product.cpu.abi | tr -d '\r')" = x86_64
if adb shell pm path com.cinemana.pro | grep -q '^package:'; then echo "Refusing existing installation"; exit 1; fi
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
test "$(adb shell settings get global airplane_mode_on | tr -d '\r')" = 1
expected="$(python3 -c 'import json; print(json.load(open("qa/groups-parity/candidate-lock.json"))["apk_sha256"])')"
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
    timeout 20 adb logcat -d -v threadtime -s CPNativeGate:I CPNativeUi:I ActivityTaskManager:I AndroidRuntime:E '*:S' > evidence/logs/logcat.txt
    timeout 20 adb logcat -d -b crash > evidence/logs/crash.txt
    timeout 20 adb shell dumpsys -t 8 activity lastanr > evidence/logs/last-anr.txt
    if [[ "$rc" = 0 ]]; then
        for gate in CP_GROUP_CREATE_CALLABLE_ORIGINAL_STARTUP_PASS CP_GROUP_CREATE_CALLABLE_ROLLBACK_PASS CP_GROUP_CREATE_CALLABLE_OVERFLOW_ROLLBACK_PASS CP_GROUP_CREATE_CALLABLE_COMMIT_PASS CP_GROUP_CREATE_CALLABLE_CLEANUP_PASS; do
            if ! grep -Fq "$gate" evidence/logs/logcat.txt; then rc=1; fi
        done
        if grep -q 'com.cinemana.pro' evidence/logs/crash.txt; then rc=1; fi
    fi
    {
        echo '# Original generated DAO callable transaction contract (test-only)'
        echo "Runtime exit: $rc"
        echo 'Exact signed APK, fresh offline API35 x86_64 emulator. Original kw0$f callable; nested rollback, overflow, committed generated IDs, read-back and scoped cleanup.'
        echo 'No production action or UI enabled.'
    } > evidence/REPORT.md
    exit "$rc"
}
trap collect EXIT
timeout --kill-after=10s 120 adb shell am instrument -w -r cp.nativegate.test/.GateInstrumentation | tee evidence/instrumentation.txt
grep -F 'CP_GROUP_CREATE_CALLABLE_PASS nestedRollback=verified overflowRollback=verified generatedIds=verified readBack=verified same_data=verified cleanup=verified' evidence/instrumentation.txt
grep -F 'INSTRUMENTATION_CODE: -1' evidence/instrumentation.txt
if grep -Eq 'CP_GROUP_CREATE_CALLABLE_FAIL|INSTRUMENTATION_FAILED|Process crashed' evidence/instrumentation.txt; then exit 1; fi
